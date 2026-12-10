package p

interface Sink {
    val label: String
    fun put(a: Int, b: String)
    fun close()
}

abstract class Base {
    abstract fun exec(n: Int)
    open fun stop() {}
}

class Box(val a: Int, val b: String = "x")

class Hold {
    val fixed: Int = 1
    var free: Int = 2
    var guarded: Int = 3
        private set
}

fun mk(a: Int): Int = a
fun mk(a: Int, b: Int): Int = a + b
fun run2(a: Int, f: () -> Unit = {}) { f() }

class Good : Sink {
    override val label: String = "g"
    override fun put(a: Int, b: String) {}
    override fun close() {}
}
