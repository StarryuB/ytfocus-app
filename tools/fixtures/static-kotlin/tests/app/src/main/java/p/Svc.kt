package p

object Svc {
    fun read(ctx: String, running: Boolean, g: Int): Int? = if (running) g else null
    fun keep(a: Int, b: Int = 2): Int = a + b
    fun each(n: Int, f: (Int) -> Unit) { f(n) }
    const val LIMIT = 3
    enum class Mode { On, Off }
}
