package com.ytfocus.app.vpn

import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** An answer later than this is useless: the client has retried or given up. */
internal const val DNS_MAX_AGE_MS = 5_000L

/** [threads] workers and a queue of [queue]: a full queue makes execute() throw RejectedExecutionException (the tun loop already ignores it: the client retries). */
internal fun boundedDnsPool(threads: Int, queue: Int): ThreadPoolExecutor =
    ThreadPoolExecutor(threads, threads, 0L, TimeUnit.MILLISECONDS, ArrayBlockingQueue(queue)) { r -> Thread(r, "ytf-dns").apply { isDaemon = true } }

/** True while a query queued at [enqueuedMs] is still worth answering. A clock that went back counts as stale. */
internal fun dnsFresh(enqueuedMs: Long, nowMs: Long, maxAgeMs: Long = DNS_MAX_AGE_MS): Boolean = nowMs - enqueuedMs in 0..maxAgeMs

/** The answer to send for [query] and whether the upstream stayed silent. A silent upstream is reported so "the browser has no DNS" is visible in logcat instead of looking like a query that never arrived. */
internal class DnsAnswer(val reply: ByteArray?, val upstreamSilent: Boolean)

/** What the relay sends the client for [query] when the upstream returned [raw], or null when it returned nothing in time. Either way the client gets an answer now (SERVFAIL), never silence. */
internal fun dnsAnswerFor(query: ByteArray, raw: ByteArray?): DnsAnswer =
    if (raw != null) DnsAnswer(DnsUtil.fitReply(query, raw), false) else DnsAnswer(DnsUtil.servfail(query), true)
