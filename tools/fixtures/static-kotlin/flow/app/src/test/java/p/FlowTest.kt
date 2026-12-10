package p

class FlowTest {
    fun noReturn(x: Int): Int {
        val y = x + 1
        println(y)
    }
    fun okReturn(x: Int): Int {
        if (x > 1) return 1
        return 2
    }
    fun okThrow(x: Int): Int {
        throw IllegalStateException("no")
    }
    fun okUnit(x: Int): Unit {
        println(x)
    }
    fun okLoop(): Int {
        while (true) { }
    }
    fun generic(names: List<String>): Int {
        return sumAll(names)
    }
    fun genericOk(nums: List<Int>): Int {
        return sumAll(nums)
    }
    fun mapKey(m: Map<String, Int>): Int {
        val a = m[1]
        val b = m["k"]
        return countKeys(m) + (a ?: 0) + (b ?: 0)
    }
    fun mapKey2(m: Map<Int, String>): String? {
        return m["k"]
    }
    fun uninit(): Int {
        val v: Int
        println(v)
        return 0
    }
    fun uninitOk(c: Boolean): Int {
        val v: Int
        if (c) v = 1 else v = 2
        return v
    }
    fun jumps(xs: List<Int>): Int {
        for (x in xs) { if (x > 1) break }
        outer@ for (a in xs) { for (b in xs) { if (a == b) continue@outer } }
        xs.forEach lit@{ if (it > 1) return@lit }
        while (true) break
        do { if (xs.isEmpty()) break } while (false)
        for (x in xs)
            if (x > 2) continue
        return 0
    }
    fun badJump(c: Boolean): Int {
        if (c) break
        return 0
    }
    fun badLabel(xs: List<Int>): Int {
        for (x in xs) { if (x > 1) continue@zzz }
        xs.forEach { return@nowhere }
        return 1
    }
    fun exprKey(m: Map<String, Int>): Int? = m[3]
    fun exprKeyOk(m: Map<String, Int>): Int? = m["a"]
    fun exprKeyShadow(m: Map<String, Int>): Int? = listOf(mapOf(1 to 2)).map { m -> m[1] }.firstOrNull()
    fun exprGeneric(names: List<String>): Int = sumAll(names)
    fun exprGenericOk(nums: List<Int>): Int = sumAll(nums)
    fun whenExpr(m: Mode): Int = when (m) {
        Mode.Off -> 0
        Mode.On -> 1
    }
    fun whenStmt(m: Mode) {
        when (m) {
            Mode.Off -> println(0)
            Mode.Auto -> println(1)
        }
    }
    fun whenSealed(e: Ev): Int {
        return when (e) {
            is Ev.Key -> 1
        }
    }
    fun whenOk(m: Mode, e: Ev): Int {
        val a = when (m) { Mode.Off -> 0; Mode.Auto -> 1; Mode.On -> 2 }
        val b = when (e) { is Ev.Key -> 1; Ev.Tick -> 2 }
        val c = when (m) { Mode.Off -> 0; else -> 1 }
        return a + b + c
    }
    fun callArity(xs: List<Int>): Int {
        return sumAll(xs, xs) + sumAll() + countKeys(mapOf("a" to 1))
    }
}
