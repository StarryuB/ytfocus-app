package com.ytfocus.app

import java.io.File

/** Shared guard for tests that rely on file permissions. NOT COMPILED, NOT RUN (gradle is paused).
 *  Root ignores read-only folders, and File.createNewFile THROWS IOException("Permission denied") on a normal user when the folder is read-only, so a raw probe inside assumeTrue errors instead of skipping. */
internal object Perms {
    /** True when the effective uid is 0 (Uid line of /proc/self/status: real, effective, saved, fs). Falls back to user.name. */
    fun isRoot(): Boolean = try {
        File("/proc/self/status").readLines().first { it.startsWith("Uid:") }.split(Regex("\\s+"))[2] == "0"
    } catch (_: Throwable) { System.getProperty("user.name") == "root" }

    /** True when creating a file in [dir] is refused (the caller made it read-only). False as root or when the create worked; never throws. */
    fun createBlocked(dir: File): Boolean {
        if (isRoot()) return false
        val probe = File(dir, "probe")
        val made = try { probe.createNewFile() } catch (_: java.io.IOException) { false }
        if (made) probe.delete()
        return !made
    }
}
