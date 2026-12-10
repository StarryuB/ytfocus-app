package p

class Conf(val name: String)

fun needConf(c: Conf): Int = 1
fun takesInt(v: Int, w: String) {}

suspend fun fetchAll(n: Int): Int = n

object Net {
    suspend fun load(): String = "x"
}

fun okReturn(x: Int): Conf = Conf("a")
fun nullableReturn(x: Int): Conf? { return null }
