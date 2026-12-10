package p

data class Snapshot(val name: String, val count: Int)

enum class Mode { On, Off, Auto }

sealed class Ev
object Start : Ev()
class Stop(val why: String) : Ev()
class Tick : Ev()

class Cfg(val host: String, val port: Int = 1, private val secret: String = "")

object Reads {
    fun read(ctx: String, g: Int): Snapshot? = if (g > 0) Snapshot(ctx, g) else null
    fun safe(ctx: String): Snapshot = Snapshot(ctx, 0)
    private fun hidden(): Int = 1
    internal fun inner(): Int = 2
    private val token = "t"
    fun opened(a: Int, mode: Mode = Mode.On): Int = a
}

fun label(m: Mode): String = when (m) {
    Mode.On -> "on"
    Mode.Off -> "off"
    Mode.Auto -> "auto"
}
