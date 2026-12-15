package com.ytfocus.app.ui

import com.ytfocus.app.proxy.CaNote
import com.ytfocus.app.vpn.PrivateDnsMode
import org.junit.Assert.assertEquals
import org.junit.Test

/** H6: Home shows at most one note under the main button; the rest live on the Status page. */
class HomeNoticeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun n(
        running: Boolean = true, warn: Boolean = false, pages: Int = 0, canary: Boolean = false,
        dns: PrivateDnsMode = PrivateDnsMode.OFF, ca: CaNote = CaNote.NONE, notifOff: Boolean = false
    ) = homeNotices(running, warn, pages, canary, dns, ca, notifOff)

    @Test fun nothingWhenAllIsWell() = assertEquals(emptyList<HomeNotice>(), n())

    @Test fun nothingWhileStopped() =
        assertEquals(listOf(HomeNotice.CA), n(running = false, warn = true, canary = true, dns = PrivateDnsMode.STRICT, ca = CaNote.MISSING))

    @Test fun priorityIsCaThenNoPagesThenCanaryThenDnsThenPagesFiltered() {
        assertEquals(
            listOf(HomeNotice.CA, HomeNotice.NO_PAGES, HomeNotice.CANARY, HomeNotice.PRIVATE_DNS),
            n(warn = true, pages = 5, canary = true, dns = PrivateDnsMode.STRICT, ca = CaNote.EXPIRING)
        )
    }

    @Test fun notificationsOffComesAfterPrivateDnsAndBeforePagesFiltered() {
        assertEquals(
            listOf(HomeNotice.CA, HomeNotice.NO_PAGES, HomeNotice.CANARY, HomeNotice.PRIVATE_DNS, HomeNotice.NOTIF_OFF),
            n(warn = true, pages = 5, canary = true, dns = PrivateDnsMode.STRICT, ca = CaNote.EXPIRING, notifOff = true)
        )
        assertEquals(listOf(HomeNotice.NOTIF_OFF), n(notifOff = true))
        assertEquals(listOf(HomeNotice.NOTIF_OFF, HomeNotice.PAGES_FILTERED), n(notifOff = true, pages = 2))
    }

    @Test fun notificationsOffIsNotShownWhileStopped() =
        assertEquals(emptyList<HomeNotice>(), n(running = false, notifOff = true))

    @Test fun pagesFilteredOnlyWhenNoWarning() {
        assertEquals(listOf(HomeNotice.PAGES_FILTERED), n(pages = 4))
        assertEquals(listOf(HomeNotice.NO_PAGES), n(warn = true, pages = 4))
    }

    @Test fun onlyStrictPrivateDnsCounts() {
        assertEquals(emptyList<HomeNotice>(), n(dns = PrivateDnsMode.OPPORTUNISTIC))
        assertEquals(listOf(HomeNotice.PRIVATE_DNS), n(dns = PrivateDnsMode.STRICT))
    }

    /** Every on/off combination of the five conditions comes out in the one fixed priority order, with no duplicates. */
    @Test fun everyCombinationKeepsPriorityOrder() {
        val order = listOf(HomeNotice.CA, HomeNotice.NO_PAGES, HomeNotice.CANARY, HomeNotice.PRIVATE_DNS, HomeNotice.PAGES_FILTERED)
        for (mask in 0 until 64) {
            val ca = mask and 1 != 0; val warn = mask and 2 != 0; val canary = mask and 4 != 0
            val dns = mask and 8 != 0; val pages = mask and 32 != 0
            val got = n(warn = warn, pages = if (pages) 3 else 0, canary = canary,
                dns = if (dns) PrivateDnsMode.STRICT else PrivateDnsMode.OFF, ca = if (ca) CaNote.PAUSED else CaNote.NONE)
            val want = order.filter {
                when (it) {
                    HomeNotice.CA -> ca; HomeNotice.NO_PAGES -> warn; HomeNotice.CANARY -> canary
                    HomeNotice.PRIVATE_DNS -> dns; HomeNotice.PAGES_FILTERED -> pages && !warn
                    HomeNotice.NOTIF_OFF, HomeNotice.PAGE_SKIPPED, HomeNotice.JSON_SKIPPED, HomeNotice.DOH_BLOCKED, HomeNotice.SEL_STALE -> false
                }
            }
            assertEquals("mask $mask", want, got)
            assertEquals("mask $mask line", want.firstOrNull { it.onHome }, homeLineNotice(got))
        }
    }

    @Test fun homeShowsOneLineAndCaStaysInItsCard() {
        assertEquals(null, homeLineNotice(emptyList()))
        assertEquals(null, homeLineNotice(listOf(HomeNotice.CA)))
        assertEquals(HomeNotice.NO_PAGES, homeLineNotice(listOf(HomeNotice.NO_PAGES)))
        assertEquals(null, homeLineNotice(listOf(HomeNotice.JSON_SKIPPED, HomeNotice.PAGE_SKIPPED)))
    }

    /** Rule since critique 5 (M2): the line under the button is the first notice that is not CA; CA shows in the certificate card. */
    @Test fun lineNoticeSkipsCaAndShowsTheEvidenceLine() {
        assertEquals(null, homeLineNotice(emptyList()))
        assertEquals(null, homeLineNotice(listOf(HomeNotice.CA)))
        assertEquals(HomeNotice.NO_PAGES, homeLineNotice(listOf(HomeNotice.CA, HomeNotice.NO_PAGES)))
        assertEquals(HomeNotice.CANARY, homeLineNotice(listOf(HomeNotice.CANARY, HomeNotice.PAGES_FILTERED)))
        assertEquals(HomeNotice.PRIVATE_DNS, homeLineNotice(n(dns = PrivateDnsMode.STRICT, ca = CaNote.PAUSED)))
    }

    /** For all 128 combinations: the line is never CA, it is the highest-priority non-CA notice, and null only when there is none. */
    @Test fun lineNoticeIsTheTopNonCaForEveryCombination() {
        for (mask in 0 until 128) {
            val all = n(warn = mask and 1 != 0, pages = if (mask and 2 != 0) 3 else 0, canary = mask and 4 != 0,
                dns = if (mask and 16 != 0) PrivateDnsMode.STRICT else PrivateDnsMode.OFF, ca = if (mask and 32 != 0) CaNote.MISSING else CaNote.NONE,
                notifOff = mask and 64 != 0)
            val line = homeLineNotice(all)
            assertEquals("mask $mask", all.firstOrNull { it.onHome }, line)
            if (line != null) assertEquals("mask $mask", false, line == HomeNotice.CA)
        }
    }

    /** Criterion: Home only carries what the user can act on; the rest is the Status page. */
    @Test fun onlyActionableNoticesAreOnHome() {
        assertEquals(setOf(HomeNotice.NO_PAGES, HomeNotice.CANARY, HomeNotice.PRIVATE_DNS, HomeNotice.NOTIF_OFF), HomeNotice.values().filter { it.onHome }.toSet())
        assertEquals(setOf(HomeNotice.NO_PAGES, HomeNotice.CANARY, HomeNotice.PRIVATE_DNS, HomeNotice.NOTIF_OFF), HomeNotice.values().filter { it.countsForStatusRow }.toSet())
        assertEquals(null, homeLineNotice(n(pages = 4)))
        assertEquals(HomeNotice.CANARY, homeLineNotice(n(pages = 4, canary = true)))
    }

    /** A certificate problem is listed even while the filter is off (it is why the filter cannot work). */
    @Test fun certProblemIsListedWhileStopped() {
        assertEquals(listOf(HomeNotice.CA), n(running = false, ca = CaNote.PAUSED))
    }
}
