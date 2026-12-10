package com.ytfocus.app.vpn

import java.util.concurrent.atomic.AtomicInteger

/** Numbers one run of the service. A thread that crashes in an old run must not tear down a newer one (fast Stop then Start). */
internal class RunEpoch {
    private val n = AtomicInteger(0)
    fun current(): Int = n.get()
    fun bump() { n.incrementAndGet() }
    fun isCurrent(e: Int): Boolean = n.get() == e
}
