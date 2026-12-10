package p

fun sumAll(xs: List<Int>): Int = xs.sum()
fun countKeys(m: Map<String, Int>): Int = m.size

enum class Mode { Off, Auto, On }
sealed class Ev { object Tick : Ev(); class Key(val k: Int) : Ev() }
