package br.com.mdnbras.deckcontrol

import com.sun.jna.Platform
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WindowsRawInputTest {
    @Test fun registersAndClosesMessageWindowOnWindows() {
        if (!Platform.isWindows()) return
        val status = AtomicReference("")
        val latch = CountDownLatch(1)
        val reader = WindowsRawInput(onPulse = {}, onStatus = {
            status.set(it)
            latch.countDown()
        })
        try {
            reader.start()
            assertTrue(latch.await(10, TimeUnit.SECONDS), "Raw Input startup timed out")
            assertEquals("Monitoramento passivo ativo", status.get())
        } finally {
            reader.close()
        }
    }
}
