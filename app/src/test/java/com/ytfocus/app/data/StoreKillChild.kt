package com.ytfocus.app.data

import com.ytfocus.app.inject.Topic
import kotlinx.coroutines.runBlocking
import java.io.File

/** Child process for SettingsStoreHostileTest.killingTheWritingProcessNeverLeavesATornFile: adds one topic, prints "ready", then rewrites a ~25 KB keywords value until killed. */
object StoreKillChild {
    @JvmStatic fun main(args: Array<String>) {
        val ds = SettingsStore.open(File(args[0]))
        runBlocking {
            SettingsStore.addTopic(ds, Topic("t" + System.nanoTime()))
            SettingsStore.setKeywords(ds, "v0\nline0-0")
            println("ready"); System.out.flush()
            var i = 1
            while (true) {
                val sb = StringBuilder("v$i")
                for (k in 0 until 1900) sb.append("\nline").append(i).append('-').append(k)
                SettingsStore.setKeywords(ds, sb.toString())
                SettingsStore.setToggle(ds, "hideHome", i % 2 == 0)
                i++
            }
        }
    }
}
