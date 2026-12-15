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
        val line = SelectorHealth.line(r, 1_000L)
        assertTrue(line, line.startsWith("1970-01-01T00:00:01Z"))
        assertTrue(line, line.contains("containers"))
        assertTrue(line, line.contains("RECOVERED"))
        assertTrue(line, line.contains("primary=0"))
        assertTrue(line, line.contains("recovered=31"))
        assertTrue(line, line.contains("hidden=12"))
        assertTrue(line, line.contains("page=search"))
        assertTrue(line, line.contains("sample=containers-deadbeef.html"))
        val dead = SelectorHealth.parse("/__ytf_health?v=1&g=title&p=0&c=0&pg=watch&hid=0")!!
        assertTrue(SelectorHealth.line(dead, 2_000L).contains("DEAD"))
        /* comments load lazily: a comments report at 0 is not evidence of a change */
        val comments = SelectorHealth.parse("/__ytf_health?v=1&g=comments&p=0&c=0&pg=watch&hid=0")!!
        assertTrue(SelectorHealth.line(comments, 3_000L).contains("UNVERIFIED"))
        /* the same line travels inside the sample, as an HTML comment, so the file explains itself */
        val f = SelectorHealth.record(r, "<div>x</div>".toByteArray(), 1_000L)!!
        val head = File(dir, f.name).readText()
        assertTrue(head, head.startsWith("<!-- ytf selector health: "))
        assertTrue(head, head.contains("RECOVERED") && head.contains("<div>x</div>"))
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

    @Test fun storesOneFilePerPage() {
        val dir = store()
        val r = SelectorHealth.parse("/__ytf_health?v=1&g=containers&p=0&c=0&dp=-3&pg=home&h=deadbeef&n=11")!!
        val f1 = SelectorHealth.record(r, "<div>x</div>".toByteArray(), 1_000L)
        val f2 = SelectorHealth.record(r, "<div>x</div>".toByteArray(), 2_000L)
        assertNotNull(f1); assertNotNull(f2)
        assertEquals(f1, f2)                  /* the same hash is the same page: one file */
        assertEquals("containers-deadbeef.html", f1!!.name)
        assertTrue(f1.readText().endsWith("<div>x</div>"))
        assertEquals(1, dir.listFiles { f -> f.name.endsWith(".html") }!!.size)
        assertNull(dir.listFiles { f -> !f.name.endsWith(".html") }?.firstOrNull())   /* no log, no ledger, nothing else */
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
        assertFalse("the four oldest are gone", files.any { it.name == "containers-h1.html" || it.name == "containers-h4.html" })
        assertTrue("the fifth oldest survives", files.any { it.name == "containers-h5.html" })
        assertTrue("the newest survives", files.any { it.name == "containers-h12.html" })
    }

    private fun mask(n: Int, f: (Int) -> Boolean): ByteArray {
        val b = ByteArray((n + 7) / 8)
        for (i in 0 until n) if (f(i)) b[i / 8] = (b[i / 8].toInt() or (1 shl (i % 8))).toByte()
        return b
    }

    @Test fun filterListAuditLearnsAPageTypeThenNoticesWhatStoppedMatching() {
        SelectorHealth.FilterListAudit.reset()
        /* the first page of a kind only teaches the baseline: nothing is stale yet */
        SelectorHealth.FilterListAudit.report("search", 20, mask(20) { true }, 1_000L)
        assertEquals(20, SelectorHealth.FilterListAudit.baseline("search"))
        assertEquals(0, SelectorHealth.FilterListAudit.stale("search"))
        /* a third of the known-good selectors stop matching: under the 30% line, still quiet */
        SelectorHealth.FilterListAudit.report("search", 20, mask(20) { it >= 6 }, 2_000L)
        assertEquals(0, SelectorHealth.FilterListAudit.stale("search"))
        /* half of them: over the line, and the count is what stopped matching */
        SelectorHealth.FilterListAudit.report("search", 20, mask(20) { it % 2 == 0 }, 3_000L)
        assertEquals(10, SelectorHealth.FilterListAudit.stale("search"))
        /* another kind of page has its own baseline and is unaffected */
        assertEquals(0, SelectorHealth.FilterListAudit.stale("watch"))
        SelectorHealth.FilterListAudit.report("watch", 20, mask(20) { false }, 4_000L)
        assertEquals(0, SelectorHealth.FilterListAudit.stale("watch"))   /* under MIN_BASELINE: not judged */
        SelectorHealth.FilterListAudit.reset()
        assertEquals(0, SelectorHealth.FilterListAudit.stale("search"))
    }

    @Test fun withoutADirectoryNothingIsWritten() {
        SelectorHealth.init(File(tmp.root, "no-such-dir/not-a-dir.txt").also { it.parentFile.mkdirs(); it.writeText("x") })
        assertNull(SelectorHealth.dir())
        val r = SelectorHealth.parse("/__ytf_health?v=1&g=containers&p=0&c=0&pg=home&h=aa&n=3")!!
        assertNull(SelectorHealth.record(r, "x".toByteArray(), 1L))
    }
}
