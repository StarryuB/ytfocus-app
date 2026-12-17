package com.ytfocus.app

import org.junit.rules.TestRule
import org.junit.rules.Timeout
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Every test gets a deadline (120 s), so one stuck test fails with its stack instead of hanging the Gradle test executor, which lost every XML result of the run.
 *  Plain JVM tests run under org.junit.rules.Timeout (own thread, looks for the stuck thread). Robolectric/Compose tests must stay on their own thread (the main looper
 *  belongs to it), so they get a watchdog instead: after the deadline it prints every thread's stack and interrupts the test thread (a sleep or wait loop then fails). 
 *  Nested use (ProcessStateRule and ProxyStateRule both apply this) runs the test once, under the outer deadline. */
class TestTimeoutRule(baseSeconds: Long = DEFAULT_SECONDS) : TestRule {
    /** test-reliability11: the deadline scales with YTF_SLOW_FACTOR like every other wall-clock bound */
    private val seconds = (baseSeconds * Slow.factor).toLong()
    override fun apply(base: Statement, d: Description): Statement {
        /* the thread the body runs on, so a deadline can interrupt it: JUnit's Timeout reports the failure but leaves a body
           blocked in a read (or a sleep) running, and that thread keeps the sockets, the locks and the Gradle worker alive
           after every test has reported. Recording the thread costs nothing and only the timeout path uses it. */
        val running = ThreadLocal<Thread?>()
        val body = object : Statement() { override fun evaluate() { running.set(Thread.currentThread()); base.evaluate() } }
        val inner = if (isRobolectric(d)) watchdog(body, d) else Timeout.builder().withTimeout(seconds, TimeUnit.SECONDS).withLookingForStuckThread(true).build().apply(body, d)
        return object : Statement() {
            override fun evaluate() {
                if (active) { base.evaluate(); return }
                active = true
                try {
                    inner.evaluate()
                } catch (e: org.junit.runners.model.TestTimedOutException) {
                    /* FAIL, and stop the body: print where it is stuck, then interrupt it so the suite can finish */
                    System.err.println("TEST TIMEOUT after $seconds s: ${d.displayName}")
                    running.get()?.let { t -> System.err.println(t.stackTrace.joinToString("\n  at ", "  at ")); t.interrupt() }
                    throw e
                } finally { active = false; running.remove() }
            }
        }
    }

    private fun isRobolectric(d: Description): Boolean {
        val n = d.testClass?.getAnnotation(RunWith::class.java)?.value?.java?.name ?: return false
        return n.contains("Robolectric") || n.contains("AndroidJUnit4")
    }

    private fun watchdog(base: Statement, d: Description) = object : Statement() {
        override fun evaluate() {
            val done = CountDownLatch(1); val t = Thread.currentThread()
            val dog = Thread {
                try {
                    if (!done.await(seconds, TimeUnit.SECONDS)) {
                        System.err.println("TEST TIMEOUT after $seconds s: ${d.displayName}")
                        dump(t); t.interrupt()
                        if (!done.await(30, TimeUnit.SECONDS)) { System.err.println("TEST STILL STUCK 30 s after the interrupt: ${d.displayName}"); dump(t) }
                    }
                } catch (_: InterruptedException) { }
            }.apply { isDaemon = true; name = "test-watchdog" }
            dog.start()
            try { base.evaluate() } finally { done.countDown(); dog.interrupt(); Thread.interrupted() }
        }
        private fun dump(t: Thread) { System.err.println(t.stackTrace.joinToString("\n  at ", "  at ")) }
    }

    companion object {
        const val DEFAULT_SECONDS = 120L
        @Volatile private var active = false
    }
}
