package p

import p.Gone
import org.junit.Test

class SvcTest {
    private fun File.sizeOf() = length()

    @Test fun ok() {
        val a = Svc.read("c", true, 1)
        Svc.keep(1)
        Svc.each(2) { println(it) }
        println(Svc.LIMIT + Svc.Mode.On.ordinal + Svc.Mode.values().size)
        val l = listOf<(Int) -> Unit>({ })
    }

    @Test fun stale() {
        Svc.read("c", true)
        Svc.renamed(1)
        helperThatIsGone(2)
    }
}
