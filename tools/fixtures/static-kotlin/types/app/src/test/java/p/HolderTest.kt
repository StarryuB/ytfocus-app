package p

class HolderTest {
    var cur: Snapshot? = null
    private val fixed: Snapshot? = null

    fun ok(m: Mode) {
        val c = cur
        if (c != null) println(c.name)
        println(cur?.name)
        if (cur != null) println(cur!!.name)
        if (fixed != null) println(fixed.name)
        val s: Snapshot? = Reads.read("c", 1)
        val t: Snapshot = Reads.safe("c")
        when (m) { Mode.On -> 1; Mode.Off -> 2; Mode.Auto -> 3 }
        when (m) { Mode.On -> 1; else -> 0 }
    }

    fun bad(m: Mode) {
        if (cur != null) println(cur.name)
        if (cur != null && cur.count > 1) println("x")
        if (cur == null) return
        println(cur.count)
        val u: Snapshot = Reads.read("c", 1)
        when (m) { Mode.On -> 1; Mode.Off -> 2 }
    }
}
