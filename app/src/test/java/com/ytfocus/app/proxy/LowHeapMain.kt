package com.ytfocus.app.proxy

import org.junit.runner.JUnitCore
import org.junit.runner.Request
import org.junit.runner.manipulation.Filter
import org.junit.runner.Description

/** Runs one test method alone: one arg = a RelayLimitsTest method, two args = a test class name + a method of it. The heap size comes from the JVM flags of whoever starts this. Exit code 0 = passed. */
object LowHeapMain {
    @JvmStatic fun main(a: Array<String>) {
        val cls = if (a.size == 1) RelayLimitsTest::class.java else Class.forName(a[0])
        val name = a[a.size - 1]
        val f = object : Filter() {
            override fun shouldRun(d: Description) = d.methodName == null || d.methodName == name
            override fun describe() = name
        }
        val r = JUnitCore().run(Request.aClass(cls).filterWith(f))
        for (x in r.failures) println("FAIL " + x.testHeader + ": " + x.message + " " + (x.exception?.javaClass?.simpleName ?: ""))
        println("ran=" + r.runCount + " failed=" + r.failureCount)
        System.exit(if (r.wasSuccessful() && r.runCount == 1) 0 else 1)
    }
}
