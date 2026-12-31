package br.com.mdnbras.deckcontrol

import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Platform
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.platform.win32.WinUser.MSG
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import java.awt.Window
import java.util.concurrent.atomic.AtomicBoolean

/** Only receives input; never uses hooks, suppression flags, SendInput or keyboard injection. */
internal interface RawUser32 : StdCallLibrary {
    fun CreateWindowExW(exStyle: Int, className: WString, title: WString, style: Int,
        x: Int, y: Int, width: Int, height: Int, parent: Pointer?, menu: Pointer?,
        instance: Pointer?, param: Pointer?): Pointer?
    fun DestroyWindow(hwnd: Pointer): Boolean
    fun RegisterRawInputDevices(devices: Pointer, count: Int, size: Int): Boolean
    fun GetRawInputData(input: Pointer, command: Int, data: Pointer?, size: IntByReference, headerSize: Int): Int
    fun GetRawInputDeviceInfoW(device: Pointer, command: Int, data: Pointer?, size: IntByReference): Int
    fun GetMessageW(msg: MSG, hwnd: Pointer?, min: Int, max: Int): Int
    fun DispatchMessageW(msg: MSG): Pointer?
    fun PostMessageW(hwnd: Pointer, msg: Int, wParam: Pointer?, lParam: Pointer?): Boolean
    fun GetWindowLongW(hwnd: Pointer, index: Int): Int
    fun SetWindowLongW(hwnd: Pointer, index: Int, value: Int): Int
    fun SetWindowPos(hwnd: Pointer, after: Pointer?, x: Int, y: Int, cx: Int, cy: Int, flags: Int): Boolean
}

private fun user32(): RawUser32 = Native.load("user32", RawUser32::class.java)

class WindowsRawInput(
    private val onPulse: (InputPulse) -> Unit,
    private val onStatus: (String) -> Unit,
) : AutoCloseable {
    private val running = AtomicBoolean(false)
    @Volatile private var hwnd: Pointer? = null
    private val state = KeyboardState()
    private val names = mutableMapOf<Long, String?>()
    private var worker: Thread? = null

    fun start() {
        if (!Platform.isWindows()) {
            onStatus("Raw Input disponível somente no Windows")
            return
        }
        if (!running.compareAndSet(false, true)) return
        worker = Thread({ runLoop() }, "deck-raw-input").apply { isDaemon = true; start() }
    }

    private fun runLoop() {
        var api: RawUser32? = null
        var target: Pointer? = null
        var registered = false
        try {
            val u = user32()
            api = u
            // A built-in message-only window, separate from Compose/AWT.
            target = u.CreateWindowExW(0, WString("Message"), WString("Deck Control Input"), 0,
                0, 0, 0, 0, Pointer.createConstant(-3L), null, null, null)
                ?: error("CreateWindowExW: ${Native.getLastError()}")
            hwnd = target
            register(u, target, 0x100 or 0x2000) // INPUTSINK | DEVNOTIFY; no NOLEGACY.
            registered = true
            onStatus("Monitoramento passivo ativo")
            val msg = MSG()
            while (running.get()) {
                val result = u.GetMessageW(msg, null, 0, 0)
                if (result == 0) break
                check(result > 0) { "GetMessageW: ${Native.getLastError()}" }
                if (msg.message == 0x8001) break
                if (msg.message == 0x00FF) {
                    read(u, Pointer.createConstant(msg.lParam.toLong()))
                } else if (msg.message == 0x00FE) {
                    // arrival/removal: handles can be reused; discard cached modifier state.
                    names.clear()
                    state.clear()
                }
                // The built-in window processes WM_INPUT cleanup normally.
                u.DispatchMessageW(msg)
            }
        } catch (e: Throwable) {
            onStatus("Raw Input indisponível: ${e.message ?: e.javaClass.simpleName}")
        } finally {
            if (api != null && target != null) {
                if (registered) runCatching { register(api, null, 1) } // RIDEV_REMOVE
                runCatching { api.DestroyWindow(target) }
            }
            hwnd = null
            names.clear()
            state.clear()
            running.set(false)
        }
    }

    private fun register(u: RawUser32, target: Pointer?, flags: Int) {
        val size = 8 + Native.POINTER_SIZE
        Memory((size * 2).toLong()).use { data ->
            data.clear()
            listOf(2, 6).forEachIndexed { i, usage ->
                val pos = (i * size).toLong()
                data.setShort(pos, 1)
                data.setShort(pos + 2, usage.toShort())
                data.setInt(pos + 4, flags)
                data.setPointer(pos + 8, target)
            }
            check(u.RegisterRawInputDevices(data, 2, size)) { "RegisterRawInputDevices: ${Native.getLastError()}" }
        }
    }

    private fun deviceName(u: RawUser32, ptr: Pointer?): String? {
        if (ptr == null || Pointer.nativeValue(ptr) == 0L) return null
        return names.getOrPut(Pointer.nativeValue(ptr)) {
            val size = IntByReference()
            if (u.GetRawInputDeviceInfoW(ptr, 0x20000007, null, size) == -1 || size.value !in 1..32768) null
            else Memory((size.value.toLong() + 1) * 2).use { data ->
                data.clear()
                if (u.GetRawInputDeviceInfoW(ptr, 0x20000007, data, size) == -1) null
                else data.getWideString(0).ifBlank { null }
            }
        }
    }

    private fun read(u: RawUser32, raw: Pointer) {
        val header = 8 + Native.POINTER_SIZE * 2
        val size = IntByReference()
        val command = 0x10000003 // RID_INPUT
        if (u.GetRawInputData(raw, command, null, size, header) == -1 ||
            size.value !in header..65536) return
        Memory(size.value.toLong()).use { data ->
            val count = u.GetRawInputData(raw, command, data, size, header)
            if (count < header) return
            val pos = header.toLong()
            val device = deviceName(u, data.getPointer(8))
            fun ushort(offset: Long) = data.getShort(pos + offset).toInt() and 0xffff
            when (data.getInt(0)) {
                1 -> if (count >= header + 16) { // RAWKEYBOARD
                    val flags = ushort(2)
                    var vk = ushort(6)
                    // Resolve generic virtual modifiers to their physical side.
                    if (vk == 0x10) vk = if (ushort(0) == 0x36) 0xA1 else 0xA0
                    if (vk == 0x11) vk = if (flags and 2 != 0) 0xA3 else 0xA2
                    if (vk == 0x12) vk = if (flags and 2 != 0) 0xA5 else 0xA4
                    state.keyboard(device, vk, flags and 1 != 0)?.let(onPulse)
                }
                0 -> if (count >= header + 24) { // RAWMOUSE
                    val flags = ushort(4)
                    val delta = data.getShort(pos + 6).toInt()
                    listOf(1 to "MouseLeft", 4 to "MouseRight", 16 to "MouseMiddle",
                        64 to "MouseX1", 256 to "MouseX2").forEach { (flag, name) ->
                        if (flags and flag != 0) onPulse(state.mouse(device, name))
                    }
                    if (delta != 0 && flags and 0x400 != 0)
                        onPulse(state.mouse(device, if (delta > 0) "WheelUp" else "WheelDown"))
                    if (delta != 0 && flags and 0x800 != 0)
                        onPulse(state.mouse(device, if (delta > 0) "WheelRight" else "WheelLeft"))
                    // Ignore mouse movement, releases and all non-keyboard/mouse HID reports.
                }
            }
        }
    }

    override fun close() {
        running.set(false)
        hwnd?.let { runCatching { user32().PostMessageW(it, 0x8001, null, null) } }
        worker?.let { if (it != Thread.currentThread()) it.join(1500) }
    }
}

/** Changes only the HUD window; no hooks or input forwarding. */
fun setHudClickThrough(window: Window, enabled: Boolean): Boolean {
    if (!Platform.isWindows()) return false
    val u = user32()
    val handle = Native.getWindowPointer(window)
    val current = u.GetWindowLongW(handle, -20) // GWL_EXSTYLE
    val flags = 0x20 or 0x08000000 // WS_EX_TRANSPARENT | WS_EX_NOACTIVATE
    // Compose transparent windows already use per-pixel alpha. Preserve layered style.
    val next = if (enabled) current or flags or 0x80000 else current and flags.inv()
    Native.setLastError(0)
    val old = u.SetWindowLongW(handle, -20, next)
    if (old == 0 && Native.getLastError() != 0) return false
    return u.SetWindowPos(handle, null, 0, 0, 0, 0, 0x0001 or 0x0002 or 0x0004 or 0x0010 or 0x0020)
        && (u.GetWindowLongW(handle, -20) and flags) == (next and flags)
}
