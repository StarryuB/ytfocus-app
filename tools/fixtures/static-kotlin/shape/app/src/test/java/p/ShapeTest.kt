package p

class FakeSink : Sink {
    override val label: String = "f"
    override fun put(a: Int, b: String) {}
}

class BadOverride : Base() {
    override fun exec(n: Int, m: Int) {}
    override fun gone() {}
}

class WrongType : Base() {
    override fun exec(n: String) {}
}

class ShapeTest {
    fun t() {
        mk()
        mk(1, 2, 3)
        mk(1)
        mk(1, 2)
        val bx = Box()
        val b2 = Box(1, "y", 3)
        val b3 = Box(1)
        run2(1) { }
        run2(1)
        val h = Hold()
        h.fixed = 5
        h.guarded = 6
        h.free = 7
        Hold().free++
        val s = object : Base() {
            override fun stop() {}
        }
    }
}
