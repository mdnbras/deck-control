package br.com.mdnbras.deckcontrol

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.util.UUID

private val background = Color(0xFF0B0D14)
private val panel = Color(0xFF171A25)
private val purple = Color(0xFFA783FF)
private val mint = Color(0xFF6DFFC5)
private val pale = Color(0xFFEEF0FA)
private val muted = Color(0xFF969CB4)

fun main() = application {
    val store = remember { ProfileStore() }
    var profile by remember { mutableStateOf(store.load()) }
    var selected by remember { mutableStateOf<String?>("E4") }
    var compact by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf("Arraste as teclas, edite os atalhos e salve") }
    var lastAction by remember { mutableStateOf("Nenhum evento simulado") }

    Window(
        onCloseRequest = ::exitApplication,
        title = "Deck Control",
        alwaysOnTop = true,
        transparent = true,
        undecorated = true,
        resizable = true,
        state = rememberWindowState(width = 1130.dp, height = 690.dp),
    ) {
        val shape = RoundedCornerShape(22.dp)
        Column(
            Modifier.fillMaxSize().clip(shape)
                .background(if (compact) Color(0xED11131F) else background)
                .border(1.dp, purple.copy(alpha = .55f), shape)
                .padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(mint))
                TextLabel("DECK CONTROL", 20, pale, true)
                TextLabel("v0.1 • ${profile.name}", 12, muted)
                Spacer(Modifier.weight(1f))
                ControlButton(if (editing) "✓ Fim da edição" else "✎ Editar") { editing = !editing }
                ControlButton(if (compact) "Completo" else "Compacto") { compact = !compact }
                ControlButton("Salvar", true) {
                    runCatching { store.save(profile) }
                        .onSuccess { status = "Salvo em ~/.deck-control/profile.json" }
                        .onFailure { status = "Erro: ${it.message}" }
                }
                ControlButton("✕") { exitApplication() }
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextLabel("LAYOUT DO DISPOSITIVO", 12, muted, true)
                        Spacer(Modifier.weight(1f))
                        if (editing) {
                            ControlButton("+ Tecla") {
                                val id = "K${UUID.randomUUID().toString().take(5)}"
                                profile = profile.copy(controls = profile.controls + DeckControl(id, ControlKind.KEY, 30f, 340f))
                                selected = id
                            }
                            Spacer(Modifier.width(6.dp))
                            ControlButton("+ Encoder") {
                                val id = "E${UUID.randomUUID().toString().take(5)}"
                                profile = profile.copy(controls = profile.controls + DeckControl(id, ControlKind.ENCODER, 430f, 340f))
                                selected = id
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    val stageShape = RoundedCornerShape(18.dp)
                    Box(
                        Modifier.fillMaxWidth().weight(1f)
                            .clip(stageShape).background(Color(0xFF20232C))
                            .border(1.dp, Color(0xFF4B5165), stageShape)
                    ) {
                        Canvas(Modifier.fillMaxSize()) {
                            val step = 24.dp.toPx()
                            var x = step
                            while (x < size.width) {
                                var y = step
                                while (y < size.height) {
                                    drawCircle(Color.White.copy(alpha = .035f), 1.dp.toPx(), Offset(x, y))
                                    y += step
                                }
                                x += step
                            }
                        }
                        val density = LocalDensity.current
                        profile.controls.forEach { control ->
                            key(control.id) {
                                Box(
                                    Modifier.offset {
                                        IntOffset(
                                            with(density) { control.x.dp.roundToPx() },
                                            with(density) { control.y.dp.roundToPx() }
                                        )
                                    }
                                ) {
                                    DeviceControl(
                                        control = control,
                                        active = selected == control.id,
                                        editing = editing,
                                        onSelect = { selected = control.id },
                                        onDrag = { dx, dy ->
                                            profile = profile.copy(controls = profile.controls.map {
                                                if (it.id == control.id) it.copy(
                                                    x = (it.x + dx).coerceAtLeast(0f),
                                                    y = (it.y + dy).coerceAtLeast(0f)
                                                ) else it
                                            })
                                        },
                                        onSimulate = { event ->
                                            lastAction = "${control.id}: $event (simulado)"
                                        }
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    TextLabel("● $status", 11, muted)
                    TextLabel("Último evento: $lastAction", 11, mint)
                }
                if (!compact) {
                    Column(
                        Modifier.width(295.dp).fillMaxHeight()
                            .clip(RoundedCornerShape(18.dp))
                            .background(panel).padding(18.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        TextLabel("PROPRIEDADES", 12, purple, true)
                        Spacer(Modifier.height(15.dp))
                        Field("Nome do perfil", profile.name) { profile = profile.copy(name = it) }
                        Spacer(Modifier.height(8.dp))
                        Field("Executável (informativo)", profile.executable) {
                            profile = profile.copy(executable = it)
                        }
                        Spacer(Modifier.height(18.dp))
                        val control = profile.controls.firstOrNull { it.id == selected }
                        if (control == null) {
                            TextLabel("Selecione uma tecla ou encoder.", 12, muted)
                        } else {
                            TextLabel("${control.id} · ${control.kind}", 14, pale, true)
                            Spacer(Modifier.height(12.dp))
                            BindingEditor("Pressionar", control.press) {
                                profile = profile.replace(control.copy(press = it))
                            }
                            if (control.kind == ControlKind.ENCODER) {
                                Spacer(Modifier.height(12.dp))
                                BindingEditor("Giro horário ↻", control.clockwise) {
                                    profile = profile.replace(control.copy(clockwise = it))
                                }
                                Spacer(Modifier.height(12.dp))
                                BindingEditor("Giro anti-horário ↺", control.counterClockwise) {
                                    profile = profile.replace(control.copy(counterClockwise = it))
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Field("Posição X", control.x.toInt().toString()) {
                                it.toFloatOrNull()?.let { value ->
                                    profile = profile.replace(control.copy(x = value))
                                }
                            }
                            Field("Posição Y", control.y.toInt().toString()) {
                                it.toFloatOrNull()?.let { value ->
                                    profile = profile.replace(control.copy(y = value))
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            ControlButton("Remover componente") {
                                profile = profile.copy(controls = profile.controls.filterNot { it.id == control.id })
                                selected = null
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                        TextLabel("Este MVP edita e exibe atalhos. Ainda não captura globalmente eventos USB/HID.", 11, muted)
                    }
                }
            }
        }
    }
}

private fun DeckProfile.replace(control: DeckControl) =
    copy(controls = controls.map { if (it.id == control.id) control else it })

@Composable
private fun TextLabel(text: String, size: Int, color: Color, strong: Boolean = false) {
    androidx.compose.material.Text(
        text, color = color, fontSize = size.sp,
        fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal
    )
}

@Composable
private fun ControlButton(text: String, highlighted: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(9.dp))
            .background(if (highlighted) purple else Color(0xFF2C3040))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 9.dp)
    ) { TextLabel(text, 11, if (highlighted) background else pale) }
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TextLabel(label, 11, muted)
        BasicTextField(
            value = value, onValueChange = onChange, singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(color = pale, fontSize = 12.sp),
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF2C3040)).padding(10.dp),
        )
    }
}

@Composable
private fun BindingEditor(title: String, binding: Binding, onChange: (Binding) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TextLabel(title, 12, mint, true)
        Field("Descrição", binding.label) { onChange(binding.copy(label = it)) }
        Field("Atalho (ex.: Shift+Right)", binding.shortcut) {
            onChange(binding.copy(shortcut = it))
        }
    }
}

@Composable
private fun DeviceControl(
    control: DeckControl, active: Boolean, editing: Boolean,
    onSelect: () -> Unit, onDrag: (Float, Float) -> Unit,
    onSimulate: (String) -> Unit,
) {
    val density = LocalDensity.current
    val modifier = Modifier
        .size(control.width.dp, control.height.dp)
        .then(if (editing) Modifier.pointerInput(control.id, density) {
            detectDragGestures(onDragStart = { onSelect() }) { change, delta ->
                change.consume()
                onDrag(with(density) { delta.x.toDp().value }, with(density) { delta.y.toDp().value })
            }
        } else Modifier)
        .clickable {
            onSelect()
            if (!editing) onSimulate(control.press.label)
        }

    if (control.kind == ControlKind.KEY) {
        Box(
            modifier.shadow(7.dp, RoundedCornerShape(13.dp))
                .clip(RoundedCornerShape(13.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF444A58), Color(0xFF252A38))))
                .border(2.dp, if (active) purple else Color(0xFF626B79), RoundedCornerShape(13.dp))
        ) {
            Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.SpaceBetween) {
                TextLabel(control.id, 13, mint, true)
                TextLabel(control.press.label, 10, pale)
                TextLabel(control.press.shortcut.ifBlank { "—" }, 9, purple)
            }
        }
    } else {
        Box(modifier, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension * .42f
                drawCircle(Color(0xFF080A10), r * 1.08f, center + Offset(2.dp.toPx(), 4.dp.toPx()))
                drawCircle(Brush.radialGradient(listOf(Color(0xFF646B7B), Color(0xFF222631))), r)
                drawCircle(if (active) purple else mint.copy(alpha = .7f), r, style = Stroke(2.5.dp.toPx()))
                drawLine(purple, Offset(center.x, center.y - r * .77f),
                    Offset(center.x, center.y - r * .46f), 3.dp.toPx())
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TextLabel(control.id, 13, pale, true)
                TextLabel(control.press.label, 9, pale)
            }
            if (editing) {
                androidx.compose.material.Text("↺", Modifier.align(Alignment.CenterStart), color = mint)
                androidx.compose.material.Text("↻", Modifier.align(Alignment.CenterEnd), color = mint)
            } else {
                Row(Modifier.align(Alignment.BottomCenter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material.Text("↺", Modifier.clickable {
                        onSimulate(control.counterClockwise.label)
                    }, color = mint)
                    androidx.compose.material.Text("↻", Modifier.clickable {
                        onSimulate(control.clockwise.label)
                    }, color = mint)
                }
            }
        }
    }
}
