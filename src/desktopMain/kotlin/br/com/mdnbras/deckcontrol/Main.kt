package br.com.mdnbras.deckcontrol

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.sun.jna.Platform
import kotlinx.coroutines.delay
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import javax.swing.SwingUtilities

private val base = Color(0xFF0B0D14)
private val panel = Color(0xFF171A25)
private val purple = Color(0xFFA783FF)
private val mint = Color(0xFF6DFFC5)
private val pale = Color(0xFFEEF0FA)
private val muted = Color(0xFF969CB4)
private data class Capture(val target: Target, val ready: Long)

fun main() = application {
    val store = remember { ProfileStore() }
    var profile by remember { mutableStateOf(store.load()) }
    val snapshot = remember { AtomicReference(profile) }
    val capture = remember { AtomicReference<Capture?>(null) }
    var pending by remember { mutableStateOf<Target?>(null) }
    var selected by remember { mutableStateOf<String?>(profile.controls.firstOrNull()?.id) }
    var hudVisible by remember { mutableStateOf(true) }
    var monitor by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf("Iniciando monitoramento…") }
    var hudStatus by remember { mutableStateOf("") }
    var last by remember { mutableStateOf("Aguardando atalho configurado") }
    val pulses = remember { mutableStateMapOf<Target, Long>() }
    var now by remember { mutableStateOf(System.nanoTime()) }
    SideEffect { snapshot.set(profile) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(40)
            now = System.nanoTime()
            pulses.keys.toList().forEach { key ->
                if (now - (pulses[key] ?: 0L) > 500_000_000L) pulses.remove(key)
            }
        }
    }
    LaunchedEffect(pending) {
        if (pending != null) {
            val request = capture.get()
            delay(15_000)
            if (request != null && capture.compareAndSet(request, null)) {
                pending = null
                last = "Tempo de captura expirado"
            }
        }
    }
    DisposableEffect(monitor) {
        val listener = WindowsRawInput(onPulse = { event ->
            val request = capture.get()
            if (request != null) {
                if (System.nanoTime() >= request.ready && capture.compareAndSet(request, null)) {
                    SwingUtilities.invokeLater {
                        if (pending == request.target) {
                            val binding = profile.controls.firstOrNull { it.id == request.target.id }
                                ?.actions()?.firstOrNull { it.first == request.target.action }?.second
                            if (binding != null) {
                                profile = profile.withBinding(request.target,
                                    binding.copy(shortcut = event.shortcut, device = event.device))
                                last = "Capturado: ${event.shortcut} · ${deviceLabel(event.device)}"
                                pulses[request.target] = System.nanoTime()
                            }
                            pending = null
                        }
                    }
                }
            } else {
                val matches = match(snapshot.get(), event)
                if (matches.isNotEmpty()) SwingUtilities.invokeLater {
                    val time = System.nanoTime()
                    matches.forEach { pulses[it.target] = time }
                    last = matches.joinToString(" / ") { "${it.target.id}: ${it.binding.label}" } +
                        if (matches.size > 1) " (ambíguo)" else ""
                }
            }
        }, onStatus = { message -> SwingUtilities.invokeLater { status = message } })
        if (monitor) listener.start() else status = "Monitoramento pausado"
        onDispose { listener.close(); capture.set(null) }
    }
    MaterialTheme(colors = darkColors(primary = purple, secondary = mint, background = base, surface = panel)) {
        Window(onCloseRequest = ::exitApplication, title = "Deck Control · Editor",
            state = rememberWindowState(width = 1150.dp, height = 760.dp)) {
            Column(Modifier.fillMaxSize().background(base).padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("DECK CONTROL", color = pale, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Button(onClick = {
                        monitor = !monitor
                        pending = null
                        capture.set(null)
                    }) { Text(if (monitor) "Pausar leitura" else "Retomar leitura") }
                    Button(onClick = { hudVisible = !hudVisible }) { Text(if (hudVisible) "Ocultar HUD" else "Mostrar HUD") }
                    Button(onClick = {
                        runCatching { store.save(profile) }.onSuccess { last = "Configuração salva" }
                            .onFailure { last = "Erro ao salvar: ${it.message}" }
                    }) { Text("Salvar") }
                }
                Text(status, color = mint, fontSize = 12.sp)
                if (hudStatus.isNotBlank()) Text(hudStatus, color = muted, fontSize = 12.sp)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Layout", color = pale, modifier = Modifier.weight(1f))
                            listOf(ControlKind.KEY, ControlKind.ENCODER).forEach { kind ->
                                OutlinedButton(onClick = {
                                    val id = (if (kind == ControlKind.KEY) "K" else "E") + UUID.randomUUID().toString().take(5)
                                    profile = profile.copy(controls = profile.controls + DeckControl(id, kind, 20f, 340f))
                                    selected = id
                                }) { Text(if (kind == ControlKind.KEY) "+ Tecla" else "+ Encoder") }
                            }
                        }
                        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(panel)
                            .horizontalScroll(rememberScrollState()).verticalScroll(rememberScrollState())) {
                            DeckLayout(profile, 1f, selected, pulses, now, true,
                                select = { selected = it },
                                drag = { id, dx, dy ->
                                    profile = profile.copy(controls = profile.controls.map {
                                        if (it.id == id) it.copy(x = (it.x + dx).coerceIn(0f, 3000f),
                                            y = (it.y + dy).coerceIn(0f, 3000f)) else it
                                    })
                                })
                        }
                        Text(last, color = mint, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
                    }
                    Column(Modifier.width(325.dp).fillMaxHeight().clip(RoundedCornerShape(12.dp))
                        .background(panel).padding(14.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("HUD", color = purple, fontWeight = FontWeight.Bold)
                        Field("Perfil", profile.name) { profile = profile.copy(name = it) }
                        Text("Escala: ${(profile.overlayScale * 100).toInt()}%", color = pale)
                        Slider(value = profile.overlayScale.coerceIn(.4f, 1.5f), onValueChange = { profile = profile.copy(overlayScale = it) }, valueRange = .4f..1.5f)
                        Text("Opacidade do fundo: ${(profile.overlayOpacity * 100).toInt()}%", color = pale)
                        Slider(value = profile.overlayOpacity.coerceIn(.15f, 1f), onValueChange = { profile = profile.copy(overlayOpacity = it) }, valueRange = .15f..1f)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(profile.clickThrough, onCheckedChange = { profile = profile.copy(clickThrough = it) }, enabled = Platform.isWindows())
                            Text("Click-through (Windows)", color = pale)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.weight(1f)) {
                                NumberField("HUD X (dp)", profile.overlayX ?: 0) { profile = profile.copy(overlayX = it, overlayY = profile.overlayY ?: 0) }
                            }
                            Box(Modifier.weight(1f)) {
                                NumberField("HUD Y (dp)", profile.overlayY ?: 0) { profile = profile.copy(overlayY = it, overlayX = profile.overlayX ?: 0) }
                            }
                        }
                        OutlinedButton(onClick = { profile = profile.copy(overlayX = null, overlayY = null) }) { Text("Posicionar no canto inferior direito") }
                        Divider()
                        val focusManager = LocalFocusManager.current
                        val control = profile.controls.firstOrNull { it.id == selected }
                        if (control != null) {
                            Text("${control.id} · ${control.kind}", color = pale, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.weight(1f)) { NumberField("X", control.x.toInt()) { v -> profile = profile.replace(control.copy(x = v.coerceIn(0,3000).toFloat())) } }
                                Box(Modifier.weight(1f)) { NumberField("Y", control.y.toInt()) { v -> profile = profile.replace(control.copy(y = v.coerceIn(0,3000).toFloat())) } }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.weight(1f)) { NumberField("Largura", control.width.toInt()) { v -> profile = profile.replace(control.copy(width = v.coerceIn(60,300).toFloat())) } }
                                Box(Modifier.weight(1f)) { NumberField("Altura", control.height.toInt()) { v -> profile = profile.replace(control.copy(height = v.coerceIn(60,300).toFloat())) } }
                            }
                            control.actions().forEach { (action, binding) ->
                                val target = Target(control.id, action)
                                Text(when(action) { Action.PRESS -> "Pressionar"; Action.CLOCKWISE -> "Girar ↻"; Action.COUNTER_CLOCKWISE -> "Girar ↺" }, color = mint)
                                Field("Descrição", binding.label) { profile = profile.withBinding(target, binding.copy(label = it)) }
                                Field("Atalho", binding.shortcut) { profile = profile.withBinding(target, binding.copy(shortcut = it)) }
                                Text(deviceLabel(binding.device), color = muted, fontSize = 11.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Button(enabled = monitor && Platform.isWindows(), onClick = {
                                        if (pending == target) {
                                            capture.set(null); pending = null
                                        } else {
                                            pending = target
                                            focusManager.clearFocus(force = true)
                                            capture.set(Capture(target, System.nanoTime() + 700_000_000L))
                                            last = "Aguarde 0,7 s e acione o controle físico (15 s)"
                                        }
                                    }) { Text(if (pending == target) "Cancelar" else "Capturar") }
                                    if (binding.device != null) OutlinedButton(onClick = {
                                        profile = profile.withBinding(target, binding.copy(device = null))
                                    }) { Text("Qualquer") }
                                }
                            }
                            OutlinedButton(onClick = {
                                if (pending?.id == control.id) { capture.set(null); pending = null }
                                profile = profile.copy(controls = profile.controls.filterNot { it.id == control.id })
                                selected = null
                            }) { Text("Remover componente") }
                        }
                        Text("Apenas leitura. Configure as ações reais no aplicativo do fabricante.", color = muted, fontSize = 11.sp)
                    }
                }
            }
        }
        if (hudVisible) {
            val scale = profile.overlayScale.coerceIn(.4f,1.5f)
            val width = (layoutWidth(profile) * scale + 20).dp
            val height = (layoutHeight(profile) * scale + 40).dp
            val position = if (profile.overlayX != null && profile.overlayY != null)
                WindowPosition.Absolute(profile.overlayX!!.dp, profile.overlayY!!.dp)
            else WindowPosition.Aligned(Alignment.BottomEnd)
            val hudState = rememberWindowState(position = position, width = width, height = height)
            LaunchedEffect(width, height, position) {
                hudState.size = DpSize(width, height)
                hudState.position = position
            }
            Window(onCloseRequest = { hudVisible = false }, title = "Deck Control · HUD",
                state = hudState, transparent = true, undecorated = true, resizable = false,
                alwaysOnTop = true, focusable = !profile.clickThrough || !Platform.isWindows()) {
                LaunchedEffect(window, profile.clickThrough) {
                    if (Platform.isWindows()) {
                        while (!window.isShowing) delay(50)
                        val ok = runCatching { setHudClickThrough(window, profile.clickThrough) }.getOrDefault(false)
                        hudStatus = if (ok) "" else "Não foi possível aplicar o click-through ao HUD."
                    }
                }
                Column(Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp))
                    .background(base.copy(alpha = profile.overlayOpacity.coerceIn(.15f, 1f)))
                    .border(1.dp, purple.copy(alpha = .45f), RoundedCornerShape(14.dp)).padding(10.dp)) {
                    Text("DECK CONTROL · ${profile.name}", color = muted, fontSize = 11.sp)
                    DeckLayout(profile, scale, null, pulses, now, false)
                }
            }
        }
    }
}

private fun DeckProfile.replace(control: DeckControl) = copy(controls = controls.map { if (it.id == control.id) control else it })
private fun layoutWidth(profile: DeckProfile) = maxOf(180f, (profile.controls.maxOfOrNull { it.x + it.width } ?: 0f) + 12f)
private fun layoutHeight(profile: DeckProfile) = maxOf(90f, (profile.controls.maxOfOrNull { it.y + it.height } ?: 0f) + 12f)

@Composable
private fun Field(label: String, value: String, change: (String) -> Unit) {
    OutlinedTextField(value, change, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp, color = pale))
}
@Composable
private fun NumberField(label: String, value: Int, change: (Int) -> Unit) {
    var input by remember(value) { mutableStateOf(value.toString()) }
    Field(label, input) { text -> input = text; text.toIntOrNull()?.let(change) }
}
@Composable
private fun DeckLayout(profile: DeckProfile, scale: Float, selected: String?, pulses: Map<Target, Long>,
    now: Long, editing: Boolean, select: (String) -> Unit = {}, drag: (String, Float, Float) -> Unit = { _, _, _ -> }) {
    Box(Modifier.requiredSize((layoutWidth(profile) * scale).dp, (layoutHeight(profile) * scale).dp)) {
        val density = LocalDensity.current
        profile.controls.forEach { c ->
            key(c.id) {
                val dragNow by rememberUpdatedState(drag)
                val selectNow by rememberUpdatedState(select)
                val modifier = Modifier.offset((c.x * scale).dp, (c.y * scale).dp)
                    .size((c.width * scale).dp, (c.height * scale).dp)
                    .then(if (editing) Modifier.pointerInput(c.id, scale, density) {
                        detectDragGestures(onDragStart = { selectNow(c.id) }) { change, delta ->
                            change.consume()
                            dragNow(c.id, with(density) { delta.x.toDp().value } / scale,
                                with(density) { delta.y.toDp().value } / scale)
                        }
                    }.clickable { select(c.id) } else Modifier)
                fun lit(action: Action): Boolean = pulses[Target(c.id, action)]?.let {
                    now - it < 350_000_000L
                } ?: false
                DeviceTile(c, modifier, scale, selected == c.id, lit(Action.PRESS),
                    lit(Action.CLOCKWISE) && (pulses[Target(c.id, Action.CLOCKWISE)] ?: 0L) >= (pulses[Target(c.id, Action.COUNTER_CLOCKWISE)] ?: 0L),
                    lit(Action.COUNTER_CLOCKWISE) && (pulses[Target(c.id, Action.COUNTER_CLOCKWISE)] ?: 0L) >= (pulses[Target(c.id, Action.CLOCKWISE)] ?: 0L))
            }
        }
    }
}

@Composable
private fun DeviceTile(c: DeckControl, modifier: Modifier, scale: Float, selected: Boolean,
    pressed: Boolean, clockwise: Boolean, counter: Boolean) {
    val glow by animateFloatAsState(if (pressed) 1f else 0f)
    val angle by animateFloatAsState(if (clockwise) 42f else if (counter) -42f else 0f)
    val shape = RoundedCornerShape((10 * scale).dp)
    Box(modifier.clip(shape).background(Brush.verticalGradient(listOf(Color(0xFF424957), Color(0xFF202530))))
        .border((if (selected || pressed || clockwise || counter) 2f else 1f).dp,
            if (pressed || clockwise || counter) mint else if (selected) purple else Color(0xFF50596A), shape)) {
        if (c.kind == ControlKind.KEY) {
            Column(Modifier.fillMaxSize().background(mint.copy(alpha = glow * .25f)).padding((5 * scale).dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Mini(c.id, scale, muted)
                Mini(c.press.label, scale, pale, true)
                Mini(c.press.shortcut.ifBlank { "—" }, scale, if (pressed) mint else purple)
            }
        } else {
            Column(Modifier.fillMaxSize().padding((3 * scale).dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Mini("↺", scale, if (counter) mint else muted, true)
                    Mini(c.id, scale, pale)
                    Mini("↻", scale, if (clockwise) mint else muted, true)
                }
                Canvas(Modifier.fillMaxWidth().weight(1f)) {
                    val r = size.minDimension * .44f
                    drawCircle(Brush.radialGradient(listOf(Color(0xFF697384), Color(0xFF1B1E29)), center, r.coerceAtLeast(1f)), r)
                    drawCircle(mint.copy(alpha = .7f + glow * .3f), r, style = Stroke(2.dp.toPx()))
                    drawCircle(mint.copy(alpha = glow * .35f), r * .80f)
                    rotate(angle, pivot = center) {
                        drawLine(if (clockwise || counter) mint else purple,
                            Offset(center.x, center.y - r * .85f), Offset(center.x, center.y - r * .45f), 3.dp.toPx())
                    }
                }
                Mini("● ${c.press.label}: ${c.press.shortcut.ifBlank { "—" }}", scale, if (pressed) mint else pale)
                Mini("↺ ${c.counterClockwise.label}: ${c.counterClockwise.shortcut.ifBlank { "—" }}", scale, if (counter) mint else muted)
                Mini("↻ ${c.clockwise.label}: ${c.clockwise.shortcut.ifBlank { "—" }}", scale, if (clockwise) mint else muted)
            }
        }
    }
}
@Composable
private fun Mini(text: String, scale: Float, color: Color, bold: Boolean = false) {
    Text(text, color = color, fontSize = (10 * scale).sp, lineHeight = (12 * scale).sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, maxLines = 1,
        overflow = TextOverflow.Ellipsis)
}
