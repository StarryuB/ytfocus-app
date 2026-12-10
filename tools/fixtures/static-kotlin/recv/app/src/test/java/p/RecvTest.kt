package p

class RecvTest {
    fun a(): Int = Lim(1).activeCount
    fun b(l: Lim): Boolean = l.tryAcquireX()
    fun c(): Int {
        val l = Lim(2)
        return l.nope
    }
    fun d(): Boolean = Lim(1).tryAcquire()
    fun e(l: Lim): Int = l.active
    fun f(l: Lim?): Boolean = l?.tryAcquire() == true
    fun g(): Int {
        val chained = Lim(1).active
        val s = Stream2(System.`in`)
        return s.read(ByteArray(2)) + chained
    }
    fun h(vararg l: Lim): Int = l.size
    fun i(x: Any): Int {
        val l = Lim(3)
        return l.active
    }
    fun j(): Int {
        val k = Lim(1).tryAcquire()
        return k.hashCode()
    }
}
