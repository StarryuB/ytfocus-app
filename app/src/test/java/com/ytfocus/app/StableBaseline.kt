package com.ytfocus.app

/** test-reliability2 (finding 3): a thread-count baseline taken while the previous test class is still shutting its threads down moves under the assert. Wait until the count has not changed for [quietMs] (at most [maxMs]), then read it. */
internal object StableBaseline {
    fun threads(quietMs: Long = 500, maxMs: Long = 5_000): Int {
        val end = System.currentTimeMillis() + maxMs
        var last = Thread.activeCount(); var since = System.currentTimeMillis()
        while (System.currentTimeMillis() < end) {
            Thread.sleep(50)
            val n = Thread.activeCount()
            if (n != last) { last = n; since = System.currentTimeMillis() } else if (System.currentTimeMillis() - since >= quietMs) break
        }
        return Thread.activeCount()
    }
}
