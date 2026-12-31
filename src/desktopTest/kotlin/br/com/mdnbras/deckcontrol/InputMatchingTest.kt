package br.com.mdnbras.deckcontrol

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InputMatchingTest {
    @Test fun capturesChordAndRepeatWithoutRelease() {
        val state = KeyboardState()
        assertNull(state.keyboard("deck", 0xA0, false))
        assertEquals(InputPulse("SHIFT+RIGHT", "deck"), state.keyboard("deck", 0x27, false))
        assertEquals(InputPulse("SHIFT+RIGHT", "deck"), state.keyboard("deck", 0x27, false))
        assertNull(state.keyboard("deck", 0x27, true))
        assertNull(state.keyboard("deck", 0xA0, true))
        assertEquals(InputPulse("RIGHT", "deck"), state.keyboard("deck", 0x27, false))
    }

    @Test fun modifiersDoNotLeakBetweenKeyboards() {
        val state = KeyboardState()
        state.keyboard("deck", 0xA2, false)
        assertEquals("A", state.keyboard("other", 0x41, false)?.shortcut)
        assertEquals("CTRL+A", state.keyboard("deck", 0x41, false)?.shortcut)
        assertEquals("CTRL+WHEELUP", state.mouse("mouse", "WheelUp").shortcut)
    }

    @Test fun matchesAllThreeEncoderActionsAndPrefersDevice() {
        val encoder = DeckControl("enc", ControlKind.ENCODER, 0f, 0f,
            press = Binding("Play", "Space", "deck"),
            clockwise = Binding("Passo", "Shift+Right", "deck"),
            counterClockwise = Binding("Voltar", "Shift+Left", "deck"))
        val wild = DeckControl("wild", ControlKind.KEY, 0f, 0f, press = Binding("Other", "Space"))
        val profile = DeckProfile(controls = listOf(encoder, wild))
        assertEquals(Target("enc", Action.PRESS), match(profile, InputPulse("SPACE", "deck")).single().target)
        assertEquals(Target("enc", Action.CLOCKWISE), match(profile, InputPulse("SHIFT+RIGHT", "deck")).single().target)
        assertEquals(Target("enc", Action.COUNTER_CLOCKWISE), match(profile, InputPulse("SHIFT+LEFT", "deck")).single().target)
        assertEquals(Target("wild", Action.PRESS), match(profile, InputPulse("SPACE", "other")).single().target)
        assertTrue(match(profile, InputPulse("SHIFT+LEFT", "other")).isEmpty())
    }

    @Test fun identicalMatchesAreNotInvented() {
        val first = DeckControl("1", ControlKind.KEY, 0f, 0f, press = Binding("A", "Ctrl+B", "deck"))
        val profile = DeckProfile(controls = listOf(first, first.copy(id = "2")))
        assertEquals(2, match(profile, InputPulse("CTRL+B", "deck")).size)
    }

    @Test fun standaloneModifierAndCaptureBinding() {
        val state = KeyboardState()
        assertNull(state.keyboard("deck", 0xA2, false))
        assertEquals(InputPulse("CTRL", "deck"), state.keyboard("deck", 0xA2, true))
        val p = DeckProfile(controls = listOf(DeckControl("e", ControlKind.ENCODER, 0f, 0f)))
        val next = p.withBinding(Target("e", Action.CLOCKWISE), Binding("Zoom", "WheelUp", "mouse"))
        assertEquals("WheelUp", next.controls.single().clockwise.shortcut)
        assertEquals("", next.controls.single().press.shortcut)
    }
}
