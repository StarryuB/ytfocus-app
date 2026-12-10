package p

class CoreTest {
    fun fine(m: Mode, e: Ev) {
        val a = Reads.read("c", 1)?.name
        val b = Reads.read("c", 1)!!.count
        val c = Reads.read("c", 1)
        println(c?.name)
        println(Reads.safe("c").name + Reads.inner())
        println(Reads.read("c", 2).let { it?.count })
        val l = when (m) { Mode.On -> 1; Mode.Off -> 2; Mode.Auto -> 3 }
        val k = when (e) {
            is Start -> 1
            is Stop -> 2
            is Tick -> 3
        }
        val z = when (m) { Mode.On -> 1; else -> 0 }
        Cfg(host = "h", port = 2)
        Reads.opened(1, mode = Mode.Off)
    }

    fun broken(m: Mode, e: Ev) {
        println(Reads.read("c", 1).name)
        val s = Reads.read("c", 1)
        println(s.count)
        println(Reads.hidden())
        println(Reads.token)
        Cfg(hostname = "h")
        Reads.opened(1, modee = Mode.Off)
        val l = when (m) { Mode.On -> 1; Mode.Off -> 2 }
        val k = when (e) {
            is Start -> 1
            is Stop -> 2
        }
    }
}
