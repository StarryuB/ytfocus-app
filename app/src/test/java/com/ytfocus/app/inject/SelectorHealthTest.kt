package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The proxy-side half of selector health: the beacon the page script sends is parsed strictly, and the sample it carries is stored
 *  in a bounded directory with a bounded ledger. The page-script half is tools/selector-health-test.js. */
class SelectorHealthTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val tmp = TemporaryFolder()

    private fun store(): File {
        val d = tmp.newFolder("selector-health-${System.nanoTime()}")
        SelectorHealth.init(d)
        return File(d, "selector-health")
    }

    @Test fun parsesAZeroReport() {
        val r = SelectorHealth.parse("/__ytf_health?v=1&g=containers&p=0&c=31&dp=-4&pg=search&h=1a2b3c4d&n=9000")
        assertNotNull(r)
        assertEquals("containers", r!!.group)
        assertEquals(0, r.primary)
        assertEquals(31, r.chosen)
        assertEquals(-4, r.delta)
        assertEquals("search", r.page)
        assertEquals("1a2b3c4d", r.hash)
        assertEquals(9000, r.sampleBytes)
        assertEquals(0, r.hidden)
    }

    @Test fun parsesTheRecoveredCounts() {
        val r = SelectorHealth.parse("/__ytf_health?v=1&g=containers&p=0&c=31&dp=-2&pg=search&hid=12")!!
        assertEquals(0, r.primary)
        assertEquals(31, r.chosen)
        assertEquals(12, r.hidden)
    }

    @Test fun writesALineAHumanCanRead() {
        val dir = store()
        val r = SelectorHealth.parse("/__ytf_health?v=1&g=containers&p=0&c=31&dp=-2&pg=search&h=deadbeef&n=11&hid=12")!!
        SelectorHealth.record(r, "<div>x</div>".toByteArray(), 1_000L)
        val log = File(dir, "events.log").readText()
        assertTrue(log, log.contains("containers"))
        assertTrue(log, log.contains("RECOVERED"))
        assertTrue(log, log.contains("primary=0"))
        assertTrue(log, log.contains("recovered=31"))
        assertTrue(log, log.contains("hidden=12"))
        assertTrue(log, log.contains("page=search"))
        assertTrue(log, log.contains("sample=containers-deadbeef.html"))
        assertTrue(log.startsWith("1970-01-01T00:00:01Z"))
        val dead = SelectorHealth.parse("/__ytf_health?v=1&g=title&p=0&c=0&pg=watch&hid=0")!!
        SelectorHealth.record(dead, ByteArray(0), 2_000L)
        assertTrue(File(dir, "events.log").readText().contains("DEAD"))
    }

    @Test fun parsesARecoveryReport() {
        val r = SelectorHealth.parse("/__ytf_health?v=1&g=title&p=44&c=0&dp=12&pg=home")
        assertNotNull(r)
        assertEquals("title", r!!.group)
        assertEquals(44, r.primary)
        assertEquals(0, r.chosen)
        assertEquals("", r.hash)
    }

    @Test fun rejectsWhatIsNotAReport() {
        assertNull(SelectorHealth.parse("/__ytf_health"))
        assertNull(SelectorHealth.parse("/__ytf_health?v=1"))
        assertNull(SelectorHealth.parse("/__ytf_health?v=2&g=containers&p=0"))          /* other schema */
        assertNull(SelectorHealth.parse("/__ytf_health?v=1&g=notAGroup&p=0"))           /* group the app does not track */
        assertNull(SelectorHealth.parse("/__ytf_health?v=1&g=containers&p=0&pg=elsewhere")) /* page it does not know */
        assertNull(SelectorHealth.parse("/__ytf_health?v=1&g=containers&p=0&pg=home%3Cscript%3E")) /* encoded junk */
        assertNull(SelectorHealth.parse("/__ytf_canary?z=5"))
    }

    @Test fun clampsCounts() {
        val r = SelectorHealth.parse("/__ytf_health?v=1&g=containers&p=999999999999&c=-3&dp=-99999999999&pg=home")
        assertNotNull(r)
        assertEquals(1_000_000, r!!.primary)
        assertEquals(0, r.chosen)             /* a negative count is not a count: the default stands */
        assertEquals(-1_000_000, r.delta)
    }

    @Test fun storesTheSampleOnceAndWritesTheLedger() {
        val dir = store()
        val r = SelectorHealth.parse("/__ytf_health?v=1&g=containers&p=0&c=0&dp=-3&pg=home&h=deadbeef&n=11")!!
        val body = "<div>x</div>".toByteArray()
        val f1 = SelectorHealth.record(r, body, 1_000L)
        val f2 = SelectorHealth.record(r, body, 2_000L)
        assertNotNull(f1)
        assertNotNull(f2)
        assertEquals(f1, f2)                  /* the same hash is the same page: one file */
        assertEquals("<div>x</div>", f1!!.readText())
        assertEquals("containers-deadbeef.html", f1.name)   /* the name is the identity: one file per page, whatever the time */
        val ledger = File(dir, "events.jsonl")
        assertTrue(ledger.isFile)
        val lines = ledger.readLines().filter { it.isNotBlank() }
        assertEquals(2, lines.size)           /* both reports are kept, only the sample is deduped */
        assertTrue(lines[0].contains("\"g\":\"containers\""))
        assertTrue(lines[0].contains("\"p\":0"))
        assertTrue(lines[0].contains("\"dp\":-3"))
    }

    @Test fun ignoresAnOversizedOrEmptySample() {
        store()
        val r = SelectorHealth.parse("/__ytf_health?v=1&g=containers&p=0&c=0&pg=home&h=aa&n=0")!!
        assertNull(SelectorHealth.record(r, ByteArray(0), 1L))
        assertNull(SelectorHealth.record(r, ByteArray(SelectorHealth.SAMPLE_MAX + 1), 2L))
        assertNotNull(SelectorHealth.record(r, ByteArray(SelectorHealth.SAMPLE_MAX), 3L))
    }

    @Test fun keepsOnlyTheNewestSamples() {
        val dir = store()
        for (i in 1..SelectorHealth.SAMPLES_MAX + 4) {
            val r = SelectorHealth.parse("/__ytf_health?v=1&g=containers&p=0&c=0&pg=home&h=h$i&n=3")!!
            val f = SelectorHealth.record(r, "s$i".toByteArray(), i.toLong())!!
            f.setLastModified(i * 1_000L)          /* explicit: the trim keeps the newest by write time */
        }
        val files = dir.listFiles { f -> f.name.endsWith(".html") }!!
        assertEquals(SelectorHealth.SAMPLES_MAX, files.size)
        assertFalse("the oldest are gone", files.any { it.name == "containers-h1.html" || it.name == "containers-h5.html" })
        assertTrue("the newest survive", files.any { it.name == "containers-h12.html" })
    }

    @Test fun keepsTheLedgerBounded() {
        val dir = store()
        val r = SelectorHealth.parse("/__ytf_health?v=1&g=title&p=0&c=0&pg=home&h=aa&n=3")!!
        for (i in 1..4_000) SelectorHealth.record(r, ByteArray(0), i.toLong())
        val ledger = File(dir, "events.jsonl")
        assertTrue("ledger " + ledger.length(), ledger.length() <= SelectorHealth.LEDGER_MAX_BYTES)
        assertTrue(ledger.readLines().isNotEmpty())
    }

    @Test fun withoutADirectoryNothingIsWritten() {
        SelectorHealth.init(File(tmp.root, "no-such-dir/not-a-dir.txt").also { it.parentFile.mkdirs(); it.writeText("x") })
        assertNull(SelectorHealth.dir())
        val r = SelectorHealth.parse("/__ytf_health?v=1&g=containers&p=0&c=0&pg=home&h=aa&n=3")!!
        assertNull(SelectorHealth.record(r, "x".toByteArray(), 1L))
    }
}
