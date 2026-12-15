package com.ytfocus.app.ui

import com.ytfocus.app.inject.InjectEvidence
import com.ytfocus.app.proxy.CaNote
import com.ytfocus.app.vpn.PrivateDnsMode

/** Notes Home can show under the main button, listed in priority order (CA/safety first). */
enum class HomeNotice { CA, NO_PAGES, CANARY, PRIVATE_DNS, NOTIF_OFF, PAGES_FILTERED, PAGE_SKIPPED, JSON_SKIPPED, DOH_BLOCKED, SEL_STALE }

/** All notices that apply now, highest priority first. Home shows one; the Status page lists them all. */
internal fun homeNotices(
    running: Boolean, warn: Boolean, pages: Int, canary: Boolean, dns: PrivateDnsMode, ca: CaNote, notifOff: Boolean = false, skipped: Int = 0, pageSkipped: Int = 0, dohBlocked: Int = 0, selDead: Int = 0
): List<HomeNotice> = buildList {
    if (ca != CaNote.NONE) add(HomeNotice.CA)
    if (!running) return@buildList
    if (warn) add(HomeNotice.NO_PAGES)
    if (canary) add(HomeNotice.CANARY)
    if (dns == PrivateDnsMode.STRICT) add(HomeNotice.PRIVATE_DNS)
    if (notifOff) add(HomeNotice.NOTIF_OFF)
    if (!warn && pages > 0) add(HomeNotice.PAGES_FILTERED)
    if (pageSkipped > 0) add(HomeNotice.PAGE_SKIPPED)
    if (dohBlocked > 0) add(HomeNotice.DOH_BLOCKED)   /* Status page only: the block works, the line says so */
    if (skipped > 0) add(HomeNotice.JSON_SKIPPED)   /* Status page only, see homeLineNotice */
    if (selDead > 0) add(HomeNotice.SEL_STALE)   /* Status page only: the downloaded filter list no longer fits the page */
}

/** Home shows a note only for what needs attention: NO_PAGES (check the certificate), CANARY (filtering may be degraded), PRIVATE_DNS (set Automatic), NOTIF_OFF (turn notifications on). CA has its own row. PAGES_FILTERED is a plain success fact: Status page only. */
internal val HomeNotice.onHome: Boolean get() = this == HomeNotice.NO_PAGES || this == HomeNotice.CANARY || this == HomeNotice.PRIVATE_DNS || this == HomeNotice.NOTIF_OFF

/** Counts toward the "Status" row on Home: everything except CA (own row), the plain "Filtered N pages" success fact and the info lines no Home action can fix - "skipped", "DoH blocked" and "selectors stale" (all Status page only, no attention item: a stale downloaded selector is fixed upstream, not on this phone). */
internal val HomeNotice.countsForStatusRow: Boolean get() = this != HomeNotice.CA && this != HomeNotice.PAGES_FILTERED && this != HomeNotice.PAGE_SKIPPED && this != HomeNotice.JSON_SKIPPED && this != HomeNotice.DOH_BLOCKED && this != HomeNotice.SEL_STALE

/** The single note drawn under the button: the first actionable one. */
internal fun homeLineNotice(all: List<HomeNotice>): HomeNotice? = all.firstOrNull { it.onHome }

/** Same list from the evidence snapshot: InjectEvidence.notes decides which evidence lines exist, homeNotices only orders them. */
internal fun homeEvidenceNotices(running: Boolean, ev: InjectEvidence.Snapshot, dns: PrivateDnsMode, ca: CaNote, notifOff: Boolean = false): List<HomeNotice> {
    val n = InjectEvidence.notes(running, ev)
    return homeNotices(
        running, InjectEvidence.Note.NO_PAGES in n, if (InjectEvidence.Note.PAGES in n) ev.pages else 0,
        InjectEvidence.Note.CANARY in n, dns, ca, notifOff,
        if (InjectEvidence.Note.SKIPPED in n) ev.skipped else 0,
        if (InjectEvidence.Note.PAGE_SKIPPED in n) ev.pageSkipped else 0,
        if (InjectEvidence.Note.DOH_BLOCKED in n) ev.dohBlocked else 0,
        if (InjectEvidence.Note.SEL_STALE in n) ev.selDead else 0
    )
}
