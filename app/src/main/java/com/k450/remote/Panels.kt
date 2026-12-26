package com.k450.remote

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private const val WOOFER_OFF = -12

private fun signed(v: Int) = if (v > 0) "+$v" else if (v < 0) "−${-v}" else "0"

/** Nom affiché : traduit pour un preset fourni, tel quel pour un preset personnel. */
@Composable
fun Preset.title() = label?.let { stringResource(it) } ?: name

/** Réglage à crans annoncé et modifiable par TalkBack. */
fun Modifier.adjustable(name: String, value: Int, range: IntRange, onSet: (Int) -> Unit) = semantics {
    contentDescription = name
    stateDescription = "$value"
    progressBarRangeInfo = ProgressBarRangeInfo(
        value.toFloat(), range.first.toFloat()..range.last.toFloat(), range.last - range.first - 1,
    )
    setProgress { target ->
        onSet(target.roundToInt().coerceIn(range))
        true
    }
}

/** Grille de cases séparées par des filets ; une dernière case seule prend toute la largeur. */
@Composable
private fun <T> TileGrid(items: List<T>, columns: Int, minHeight: Dp, style: TextStyle, tile: @Composable (T) -> Tile) {
    // Textes très agrandis : une colonne de moins, pour ne pas couper les mots.
    val cols = if (LocalDensity.current.fontScale > 1.3f) maxOf(1, columns - 1) else columns
    Column(Modifier.fillMaxWidth().background(Rule), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        items.chunked(cols).forEach { line ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                line.forEachIndexed { i, item ->
                    val t = tile(item)
                    Box(
                        Modifier.weight(1f).fillMaxHeight().heightIn(min = minHeight)
                            .background(if (t.selected) Cream else Night)
                            .selectable(t.selected, enabled = t.enabled, role = Role.Button, onClick = t.onClick)
                            .padding(start = if (i == 0) 20.dp else 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(t.label, style = style, color = if (t.selected) Wine else if (t.enabled) Cream else Rose.copy(alpha = .55f))
                    }
                }
            }
        }
    }
}

private class Tile(val label: String, val selected: Boolean = false, val enabled: Boolean = true, val onClick: () -> Unit)

@Composable
private fun Heading(text: String) = Text(
    text, Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 10.dp).semantics { heading() },
    style = MaterialTheme.typography.titleSmall,
)

@Composable
private fun Note(text: String) = Text(
    text, Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun TextRow(label: String, onClick: () -> Unit) = Box(
    Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 20.dp, vertical = 12.dp),
    contentAlignment = Alignment.CenterStart,
) { Text(label, style = MaterialTheme.typography.labelLarge) }

@Composable
fun ColumnScope.SourcePanel(state: UiState, a: Actions, onDone: () -> Unit) {
    val connected = state.link == Link.CONNECTED
    Column(Modifier.verticalScroll(rememberScrollState())) {
        if (state.canControl) {
            TileGrid(Source.entries, 2, 68.dp, MaterialTheme.typography.titleLarge) { s ->
                Tile(stringResource(s.label), state.source == s, connected || s.ir != null) { a.source(s); onDone() }
            }
        }
        Heading(stringResource(R.string.bluetooth_connection))
        when {
            state.needsPermission -> {
                Note(stringResource(R.string.permission_needed))
                TextRow(stringResource(R.string.allow), a.askPermission)
            }
            connected -> TextRow(stringResource(R.string.disconnect)) { a.disconnect(); onDone() }
            state.link == Link.CONNECTING -> Note(stringResource(R.string.connecting))
            else -> {
                Note(
                    if (state.devices.isEmpty()) stringResource(R.string.pair_first)
                    else stringResource(R.string.pick_device)
                )
                if (state.devices.isNotEmpty()) TileGrid(state.devices, 1, 60.dp, MaterialTheme.typography.bodyLarge) { d ->
                    Tile(d.name) { a.connect(d.address); onDone() }
                }
                TextRow(stringResource(R.string.open_bluetooth), a.openBluetooth)
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
fun ColumnScope.SoundPanel(state: UiState, a: Actions) {
    if (state.link != Link.CONNECTED) return InfraredSound(state, a)
    var naming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    val mine = state.customPresets.firstOrNull { it.name == state.preset }

    Equalizer(state.eq, a.eq)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        val name = MaterialTheme.typography.titleMedium
        @Composable fun tile(p: Preset) = Tile(p.title(), state.preset == p.name && p.matches(state)) { a.applyPreset(p) }
        TileGrid(Presets.builtIn, 2, 58.dp, name) { tile(it) }
        Heading(stringResource(R.string.my_presets))
        if (state.customPresets.isNotEmpty()) TileGrid(state.customPresets, 2, 58.dp, name) { tile(it) }
        if (mine != null && !mine.matches(state)) TextRow(stringResource(R.string.preset_update, mine.name)) { a.savePreset(mine.name) }
        when {
            naming -> NamePreset(state.customPresets, onSave = { naming = false; a.savePreset(it) }, onClose = { naming = false })
            state.mode == null -> Note(stringResource(R.string.save_needs_mode))
            else -> TextRow(stringResource(R.string.save_sound)) { naming = true }
        }
        if (mine != null && !naming) {
            if (deleting == mine.name) Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), Arrangement.spacedBy(12.dp)) {
                Block(stringResource(R.string.delete)) { deleting = null; a.deletePreset(mine.name) }
                Block(stringResource(R.string.keep), quiet = true) { deleting = null }
            } else TextRow(stringResource(R.string.preset_delete, mine.name)) { deleting = mine.name }
        }

        Heading(stringResource(R.string.subwoofer))
        val off = state.woofer == WOOFER_OFF
        WooferSlab(state.woofer, off, a.woofer)
        SwitchRow(stringResource(R.string.sub_enabled), !off) { a.woofer(if (it) 0 else WOOFER_OFF) }

        Heading(stringResource(R.string.sound_mode))
        TileGrid(SoundMode.entries, 3, 58.dp, name) { m -> Tile(stringResource(m.label), state.mode == m) { a.mode(m) } }
        TextRow(stringResource(R.string.toggle_surround), a.surround)
        TextRow(stringResource(R.string.reset_eq), a.eqReset)
        Note(stringResource(R.string.settings_note))
        Spacer(Modifier.height(12.dp))
    }
}

/** En infrarouge, la barre n'offre que les touches cycliques de la télécommande. */
@Composable
private fun InfraredSound(state: UiState, a: Actions) = Column(Modifier.verticalScroll(rememberScrollState())) {
    Note(stringResource(R.string.sound_needs_bluetooth))
    if (state.ir != IrSource.NONE) TileGrid(
        listOf(stringResource(R.string.next_mode) to a.cycleMode, stringResource(R.string.surround) to a.surround, stringResource(R.string.sub_softer) to { a.wooferStep(false) }, stringResource(R.string.sub_louder) to { a.wooferStep(true) }),
        2, 68.dp, MaterialTheme.typography.titleMedium,
    ) { (label, action) -> Tile(label, onClick = action) }
}

/** Le doigt dessine la courbe ; l'envoi part quand il se lève. */
@Composable
private fun Equalizer(values: List<Int>, onSet: (List<Int>) -> Unit) {
    var draft by remember { mutableStateOf<List<Int>?>(null) }
    val current by rememberUpdatedState(values)
    val shown = draft ?: values
    val bands = stringArrayResource(R.array.bands)
    val bandNames = stringArrayResource(R.array.band_names)
    val top = 30.dp
    val bottom = 34.dp
    Row(
        Modifier.fillMaxWidth().height(168.dp).background(Wine).pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                var next = current
                fun paint(x: Float, y: Float) {
                    val band = (x / size.width * 7).toInt().coerceIn(0, 6)
                    val usable = size.height - top.toPx() - bottom.toPx()
                    val gain = ((size.height - bottom.toPx() - y) / usable * 12 - 6).roundToInt().coerceIn(-6, 6)
                    next = next.toMutableList().also { it[band] = gain }
                    draft = next
                }
                paint(down.position.x, down.position.y)
                down.consume()
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    paint(change.position.x, change.position.y)
                    change.consume()
                }
                onSet(next)
                draft = null
            }
        },
    ) {
        shown.forEachIndexed { i, v ->
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .adjustable(bandNames[i], v, -6..6) { g -> onSet(values.toMutableList().also { it[i] = g }) },
            ) {
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(bottom + (104.dp * ((v + 6) / 12f)))) {
                    Box(Modifier.fillMaxWidth().height(4.dp).background(Cream))
                    Box(Modifier.fillMaxSize().background(Raspberry))
                }
                val label = MaterialTheme.typography.labelMedium
                Text(signed(v), Modifier.align(Alignment.TopCenter).padding(top = 6.dp).clearAndSetSemantics {}, style = label, maxLines = 1)
                Text(bands[i], Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp).clearAndSetSemantics {}, style = label, maxLines = 1, softWrap = false, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun WooferSlab(level: Int, off: Boolean, onSet: (Int) -> Unit) {
    var draft by remember { mutableStateOf<Int?>(null) }
    val shown = draft ?: if (off) 0 else level
    Box(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 60.dp).background(Wine)
            .adjustable(stringResource(R.string.sub_level), shown, -6..6, onSet)
            .pointerInput(Unit) {
                fun at(x: Float) = (x / size.width * 12 - 6).roundToInt().coerceIn(-6, 6)
                detectHorizontalDragGestures(
                    onDragStart = { draft = at(it.x) },
                    onDragEnd = { draft?.let(onSet); draft = null },
                    onDragCancel = { draft = null },
                ) { change, _ -> change.consume(); draft = at(change.position.x) }
            }
            .pointerInput(Unit) { detectTapGestures { onSet((it.x / size.width * 12 - 6).roundToInt().coerceIn(-6, 6)) } },
    ) {
        if (!off || draft != null) Row(Modifier.fillMaxHeight().fillMaxWidth(((shown + 6) / 12f).coerceAtLeast(.02f))) {
            Box(Modifier.weight(1f).fillMaxHeight().background(Raspberry))
            Box(Modifier.width(4.dp).fillMaxHeight().background(Cream))
        }
        Row(Modifier.fillMaxWidth().align(Alignment.Center).padding(horizontal = 20.dp, vertical = 16.dp).clearAndSetSemantics {}) {
            Text(stringResource(R.string.level), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text(if (off && draft == null) stringResource(R.string.off) else signed(shown), style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 60.dp).selectable(checked, role = Role.Switch) { onChange(!checked) }.padding(horizontal = 20.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(label, Modifier.weight(1f))
    Switch(
        checked, onCheckedChange = null,
        colors = SwitchDefaults.colors(
            checkedTrackColor = Cream, checkedThumbColor = Wine, uncheckedTrackColor = Night,
            uncheckedThumbColor = Rose, uncheckedBorderColor = Rose,
        ),
    )
}

@Composable
private fun Block(label: String, enabled: Boolean = true, quiet: Boolean = false, onClick: () -> Unit) = Button(
    onClick, Modifier.heightIn(min = 52.dp), enabled, RectangleShape,
    ButtonDefaults.buttonColors(
        containerColor = if (quiet) Wine else Cream, contentColor = if (quiet) Cream else Wine,
        disabledContainerColor = Wine, disabledContentColor = Rose,
    ),
) { Text(label, style = MaterialTheme.typography.labelLarge) }

@Composable
private fun NamePreset(existing: List<Preset>, onSave: (String) -> Unit, onClose: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val taken = existing.map { it.name } + Presets.builtIn.map { it.title() }
    val error = Presets.nameError(name, taken)
    val save = { if (error == null) onSave(name.trim()) }
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        OutlinedTextField(
            value = name, onValueChange = { name = it.take(Presets.MAX_NAME) }, modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.preset_name)) }, singleLine = true, shape = RectangleShape,
            isError = name.isNotBlank() && error != null,
            supportingText = { Text(stringResource(error?.takeIf { name.isNotBlank() } ?: R.string.preset_name_hint)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }),
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Block(stringResource(R.string.save), enabled = error == null, onClick = save)
            Block(stringResource(R.string.cancel), quiet = true, onClick = onClose)
        }
    }
}
