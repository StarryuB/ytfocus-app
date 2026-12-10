package p.q

import java.io.File
import kotlin.math.max

object Util { fun fit(want: Int, win: Int, inFlight: Int): Int = max(0, minOf(want, win - inFlight)) }

class Clean(private val limit: Int) {
    @Volatile private var count = 0
    var shown: Boolean = false
        set(v) { field = v; count++ }

    fun send(len: Int, mss: Int, win: Int, inFlight: Int, f: File?) {
        var o = 0
        val want = len - o
        while (o < len) {
            var seg = minOf(mss, len - o)
            val fit = Util.fit(want, win, inFlight)
            if (fit > 0) { seg = fit }
            o += seg
            count += seg and 0xFF shl 2
        }
        for (h in listOf("a", "b")) if (h.isEmpty())
            return
        val g = { x: Int, y: Int -> x + y }
        println("n=$count ${g(1, limit)}")
        f?.let { it.name }
    }
}
