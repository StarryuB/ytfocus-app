package p

import java.io.IOException
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger
import androidx.compose.runtime.getValue
import org.junit.Assert.*

class ImportsTest {
    fun a(): Boolean {
        val f = File("x")
        val n = AtomicInteger(1)
        val k = KeyManagerFactory.getInstance("SunX509")
        thread { }
        return f.exists()
    }
    fun okFull(): Boolean = java.io.File("y").exists()
    fun b(): Int {
        Title("t")
        return 1
    }
    @Composable
    fun c() {
        Title("u")
        Body(1)
    }
    fun d(content: () -> Unit) {
        content()
        plain(1)
    }
    fun e() {
        setContent { Title("ok") }
        assertTrue(true)
    }
}
