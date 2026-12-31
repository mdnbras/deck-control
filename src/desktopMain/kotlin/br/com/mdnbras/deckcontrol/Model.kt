package br.com.mdnbras.deckcontrol

import kotlinx.serialization.Serializable

@Serializable
enum class ControlKind { KEY, ENCODER }

@Serializable
data class Binding(
    val label: String = "Sem ação",
    val shortcut: String = "",
    val device: String? = null,
)

@Serializable
data class DeckControl(
    val id: String,
    val kind: ControlKind,
    val x: Float,
    val y: Float,
    val width: Float = if (kind == ControlKind.KEY) 82f else 116f,
    val height: Float = if (kind == ControlKind.KEY) 82f else 94f,
    val press: Binding = Binding(),
    val clockwise: Binding = Binding(),
    val counterClockwise: Binding = Binding(),
)

@Serializable
data class DeckProfile(
    val name: String = "CapCut",
    val executable: String = "CapCut.exe",
    val controls: List<DeckControl> = defaultControls(),
    val overlayScale: Float = 0.85f,
    val overlayOpacity: Float = 0.88f,
    val clickThrough: Boolean = true,
    val overlayX: Int? = null,
    val overlayY: Int? = null,
)

fun defaultControls(): List<DeckControl> {
    val bindings = listOf(
        Binding("Desfazer", "Ctrl+Z"), Binding("Refazer", "Ctrl+Y"),
        Binding("Copiar", "Ctrl+C"), Binding("Colar", "Ctrl+V"),
        Binding("Cortar", "Ctrl+B"), Binding("Excluir", "Delete"),
        Binding("Anterior", "Up"), Binding("Próximo", "Down"),
        Binding("Reproduzir", "Space"), Binding("Marcador", "M"),
        Binding("Salvar", "Ctrl+S"), Binding("Exportar", "Ctrl+E"),
    )
    val keys = (0 until 12).map { i ->
        DeckControl(
            id = "K${i + 1}", kind = ControlKind.KEY,
            x = 22f + (i % 4) * 92f, y = 46f + (i / 4) * 92f,
            press = bindings[i],
        )
    }
    val encoders = listOf(
        DeckControl("E1", ControlKind.ENCODER, 425f, 45f,
            press = Binding("Play/Pause", "Space"),
            clockwise = Binding("Avançar", "Right"),
            counterClockwise = Binding("Voltar", "Left")),
        DeckControl("E2", ControlKind.ENCODER, 548f, 45f,
            press = Binding("Zoom ajuste", ""),
            clockwise = Binding("Zoom +", "Ctrl+Plus"),
            counterClockwise = Binding("Zoom -", "Ctrl+Minus")),
        DeckControl("E3", ControlKind.ENCODER, 425f, 168f,
            press = Binding("Cortar", "Ctrl+B"),
            clockwise = Binding("Próximo corte", "Down"),
            counterClockwise = Binding("Corte anterior", "Up")),
        DeckControl("E4", ControlKind.ENCODER, 548f, 168f,
            press = Binding("Navegar", ""),
            clockwise = Binding("Avançar timeline", "Shift+Right"),
            counterClockwise = Binding("Voltar timeline", "Shift+Left")),
    )
    return keys + encoders
}
