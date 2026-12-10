package p

class NullsTest {
    fun badReturn(x: Int): Conf {
        if (x > 1) return null
        return Conf("a")
    }
    fun badExpr(): Int = null
    fun okNested(): Conf {
        val f = fun(): Conf? { return null }
        val g = object : Runnable { override fun run() {} }
        return Conf("b")
    }
    fun okNullable(): Conf? {
        return null
    }
    fun passes(c: Conf?): Int {
        return needConf(c)
    }
    fun guarded(c: Conf?): Int {
        if (c == null) return 0
        return needConf(c)
    }
    fun safe(c: Conf?): Int {
        return needConf(c ?: Conf("d"))
    }
    fun badSuspend(): Int {
        return fetchAll(1)
    }
    fun badSuspend2() {
        Net.load()
        if (true) { fetchAll(2) }
    }
    suspend fun okSuspend(): Int = fetchAll(3)
    suspend fun okSuspendBlock(): Int {
        return fetchAll(4)
    }
    fun okBuilder() {
        runBlocking { fetchAll(5) }
    }
    fun okLambda(xs: List<Int>) {
        xs.forEach { fetchAll(it) }
    }
}
