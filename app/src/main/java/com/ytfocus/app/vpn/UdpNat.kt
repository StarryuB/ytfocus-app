package com.ytfocus.app.vpn

/* Table of UDP flows keyed by (client port, server ip, server port). Pure bookkeeping: the caller supplies
   how a flow is created and closed. Idle flows expire; when full the least recently used flow is dropped. */
class UdpNat<F : Any>(
    private val maxFlows: Int,
    private val idleMs: Long,
    private val create: (Key) -> F?,
    private val close: (F) -> Unit,
    /** One source port (one local app) may hold at most this many flows; its own oldest go first, never another port's. */
    private val maxPerSrc: Int = maxOf(8, maxFlows / 4),
    /** A tuple whose open failed is not retried for this long. */
    private val failBackoffMs: Long = 1_000,
    private val maxFailMemo: Int = 256,
) {
    data class Key(val srcPort: Int, val dstIp: Int, val dstPort: Int)
    private class Entry<F>(val flow: F, var last: Long)

    private val table = LinkedHashMap<Key, Entry<F>>(64, 0.75f, true) // access order = LRU

    private val failed = object : LinkedHashMap<Key, Long>(64, 0.75f, false) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, Long>?) = size > maxFailMemo
    }

    val size: Int @Synchronized get() = table.size

    /** A reply arrived for [key]: the flow is alive even when the client is silent. Unknown keys are ignored. */
    @Synchronized fun touch(key: Key, nowMs: Long) { table[key]?.last = nowMs }

    @Synchronized fun get(key: Key, nowMs: Long): F? {
        val e = table[key]
        if (e != null) { e.last = nowMs; return e.flow }
        failed[key]?.let { at -> if (nowMs >= at && nowMs - at < failBackoffMs) return null }
        /* open first, evict after: a failed open must not cost a live flow */
        val f = create(key) ?: run { failed[key] = nowMs; return null }
        failed.remove(key)
        table[key] = Entry(f, nowMs)
        while (table.count { it.key.srcPort == key.srcPort } > maxPerSrc) evict(table.entries.first { it.key.srcPort == key.srcPort && it.key != key }.key)
        while (table.size > maxFlows) evict(table.entries.first { it.key != key }.key)
        return f
    }

    private fun evict(k: Key) { table.remove(k)?.let { runCatching { close(it.flow) } } }

    /* Close flows idle for at least idleMs; returns how many. */
    @Synchronized fun sweep(nowMs: Long): Int {
        var n = 0
        val it = table.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            if (nowMs - e.value.last >= idleMs) { it.remove(); runCatching { close(e.value.flow) }; n++ }
        }
        return n
    }

    @Synchronized fun remove(key: Key) { table.remove(key)?.let { runCatching { close(it.flow) } } }

    @Synchronized fun closeAll() {
        table.values.forEach { runCatching { close(it.flow) } }
        table.clear()
    }
}

/** Opens a flow resource, prepares it and starts its reader; any failure after the open closes the resource first:
 *  a failed protect/connect or a refused reader task must not keep the fd. */
internal object FlowOpen {
    fun <S : Any, F : Any> open(open: () -> S, prepare: (S) -> F, start: (F) -> Unit, close: (S) -> Unit, onError: (String) -> Unit = {}): F? {
        val s = try { open() } catch (e: Exception) { onError(e.javaClass.simpleName); return null }
        val f = try { prepare(s) } catch (e: Exception) { runCatching { close(s) }; onError(e.javaClass.simpleName); return null }
        try { start(f) } catch (e: Exception) { runCatching { close(s) }; onError(e.javaClass.simpleName); return null }
        return f
    }
}
