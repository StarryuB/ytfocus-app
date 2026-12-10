package p

class Lim(private val max: Int) {
    val active: Int get() = max
    fun tryAcquire(): Boolean = true
}

class Stream2(val src: java.io.InputStream) : java.io.InputStream() {
    override fun read(): Int = 0
}
