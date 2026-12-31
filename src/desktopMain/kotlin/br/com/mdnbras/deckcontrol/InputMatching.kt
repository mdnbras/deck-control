package br.com.mdnbras.deckcontrol

enum class Action { PRESS, CLOCKWISE, COUNTER_CLOCKWISE }
data class Target(val id: String, val action: Action)
data class InputPulse(val shortcut: String, val device: String?)
data class Match(val target: Target, val binding: Binding)

fun DeckControl.actions(): List<Pair<Action, Binding>> =
    if (kind == ControlKind.KEY) listOf(Action.PRESS to press)
    else listOf(Action.PRESS to press, Action.CLOCKWISE to clockwise, Action.COUNTER_CLOCKWISE to counterClockwise)

fun DeckProfile.withBinding(target: Target, binding: Binding): DeckProfile =
    copy(controls = controls.map {
        if (it.id != target.id) it else when (target.action) {
            Action.PRESS -> it.copy(press = binding)
            Action.CLOCKWISE -> it.copy(clockwise = binding)
            Action.COUNTER_CLOCKWISE -> it.copy(counterClockwise = binding)
        }
    })

private val modifierOrder = listOf("CTRL", "SHIFT", "ALT", "WIN")
fun normalizeShortcut(value: String): String {
    val tokens = value.trim().uppercase().split("+").map { it.trim() }.filter { it.isNotEmpty() }
        .map { when (it) {
            "CONTROL" -> "CTRL"; "META" -> "WIN"; "ESC" -> "ESCAPE"; "DEL" -> "DELETE"
            else -> it
        } }
    val main = tokens.filterNot { it in modifierOrder }
    // A standalone modifier is supported on release.
    if (main.isEmpty()) return modifierOrder.filter { it in tokens }.joinToString("+")
    return (modifierOrder.filter { it in tokens } + main).joinToString("+")
}

fun match(profile: DeckProfile, event: InputPulse): List<Match> {
    val key = normalizeShortcut(event.shortcut)
    if (key.isEmpty()) return emptyList()
    val candidates = profile.controls.flatMap { control ->
        control.actions().mapNotNull { (action, binding) ->
            if (normalizeShortcut(binding.shortcut) == key &&
                (binding.device == null || binding.device == event.device))
                Match(Target(control.id, action), binding) else null
        }
    }
    // A device-specific binding takes priority over a wildcard for the same shortcut.
    return candidates.filter { it.binding.device != null }.ifEmpty { candidates }
}

fun deviceLabel(device: String?): String {
    if (device == null) return "Qualquer dispositivo"
    val usb = Regex("VID_[0-9A-F]{4}.*?PID_[0-9A-F]{4}", RegexOption.IGNORE_CASE).find(device)?.value
    return usb ?: device.takeLast(42)
}

/** Tracks state per raw-input device. Never stores typed text or event history. */
class KeyboardState {
    private data class Held(val modifiers: MutableSet<Int> = mutableSetOf(), var used: Boolean = false)
    private val held = mutableMapOf<String, Held>()
    fun clear() = held.clear()
    fun remove(device: String) { held.remove(device) }

    fun keyboard(device: String?, vk: Int, released: Boolean): InputPulse? {
        val state = held.getOrPut(device.orEmpty()) { Held() }
        val modifier = modifierName(vk)
        if (modifier != null) {
            if (!released) {
                if (state.modifiers.isEmpty()) state.used = false
                state.modifiers.add(vk)
            } else {
                if (vk !in state.modifiers) return null
                val chord = state.modifiers.mapNotNull(::modifierName).distinct().joinToString("+")
                state.modifiers.remove(vk)
                if (!state.used) {
                    state.used = true
                    return InputPulse(normalizeShortcut(chord), device)
                }
            }
            return null
        }
        if (released || vk == 0 || vk == 255) return null
        state.used = true
        return pulse(device, state.modifiers.mapNotNull(::modifierName), keyName(vk))
    }

    fun mouse(device: String?, action: String): InputPulse {
        val modifiers = held.values.flatMap { it.modifiers.mapNotNull(::modifierName) }.distinct()
        held.values.forEach { if (it.modifiers.isNotEmpty()) it.used = true }
        return pulse(device, modifiers, action)
    }

    private fun pulse(device: String?, mods: Collection<String>, key: String) =
        InputPulse(normalizeShortcut((mods + key).joinToString("+")), device)

    private fun modifierName(vk: Int): String? = when (vk) {
        0x10, 0xA0, 0xA1 -> "Shift"
        0x11, 0xA2, 0xA3 -> "Ctrl"
        0x12, 0xA4, 0xA5 -> "Alt"
        0x5B, 0x5C -> "Win"
        else -> null
    }

    private fun keyName(vk: Int): String = when (vk) {
        in 0x30..0x39, in 0x41..0x5A -> vk.toChar().toString()
        in 0x70..0x87 -> "F${vk - 0x6F}"
        in 0x60..0x69 -> "Num${vk - 0x60}"
        0x08 -> "Backspace"; 0x09 -> "Tab"; 0x0D -> "Enter"; 0x1B -> "Escape"; 0x20 -> "Space"
        0x21 -> "PageUp"; 0x22 -> "PageDown"; 0x23 -> "End"; 0x24 -> "Home"
        0x25 -> "Left"; 0x26 -> "Up"; 0x27 -> "Right"; 0x28 -> "Down"
        0x2D -> "Insert"; 0x2E -> "Delete"
        0x6A -> "NumMultiply"; 0x6B -> "NumPlus"; 0x6D -> "NumMinus"; 0x6F -> "NumDivide"
        0xBB -> "Plus"; 0xBD -> "Minus"
        0xAD -> "VolumeMute"; 0xAE -> "VolumeDown"; 0xAF -> "VolumeUp"
        0xB0 -> "MediaNext"; 0xB1 -> "MediaPrevious"; 0xB2 -> "MediaStop"; 0xB3 -> "MediaPlayPause"
        else -> "VK_${vk.toString(16).uppercase().padStart(2, '0')}"
    }
}
