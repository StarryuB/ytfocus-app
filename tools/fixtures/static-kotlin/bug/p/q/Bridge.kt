package p.q

object TcpUtil { fun fitLen(want: Int, win: Int, inFlight: Int): Int = minOf(want, win - inFlight) }

class Bridge {
    fun sendData(len: Int, mss: Int, win: Int, inFlight: Int) {
        var o = 0
        while (o < len) {
            val seg = minOf(mss, len - o)
            val fit = TcpUtil.fitLen(want, win, inFlight)
            if (fit > 0) { seg = fit; break }
            o += seg
        }
    }
}
