package com.k450.remote

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

enum class Screen { HOME, SOURCE, SOUND, IDSET }

class Actions(
    val power: () -> Unit = {}, val mute: () -> Unit = {},
    val volumeUp: () -> Unit = {}, val volumeDown: () -> Unit = {}, val volumeTo: (Int) -> Unit = {},
    val nextSource: () -> Unit = {}, val source: (Source) -> Unit = {},
    val playPause: () -> Unit = {}, val next: () -> Unit = {}, val previous: () -> Unit = {},
    val surround: () -> Unit = {}, val mode: (SoundMode) -> Unit = {}, val cycleMode: () -> Unit = {},
    val woofer: (Int) -> Unit = {}, val wooferStep: (Boolean) -> Unit = {},
    val eq: (List<Int>) -> Unit = {}, val eqReset: () -> Unit = {},
    val applyPreset: (Preset) -> Unit = {}, val savePreset: (String) -> Unit = {}, val deletePreset: (String) -> Unit = {},
    val startIdSet: () -> Unit = {}, val cancelIdSet: () -> Unit = {}, val idSetNext: () -> Unit = {},
    val idSetResult: (Boolean) -> Unit = {}, val idSetReset: () -> Unit = {},
    val useAudioAdapter: () -> Unit = {},
    val connect: (String) -> Unit = {}, val disconnect: () -> Unit = {},
    val askPermission: () -> Unit = {}, val openBluetooth: () -> Unit = {},
    val messageShown: () -> Unit = {},
)

@Composable
fun RemoteApp(state: UiState, screen: Screen, go: (Screen) -> Unit, actions: Actions) {
    val snackbar = remember { SnackbarHostState() }
    val message = state.message?.let { stringResource(it) }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            actions.messageShown()
        }
    }
    val leaveIdSet = {
        if (state.idSet.isRunning) actions.cancelIdSet() else {
            actions.idSetReset()
            go(Screen.HOME)
        }
    }
    BackHandler(screen != Screen.HOME) { if (screen == Screen.IDSET) leaveIdSet() else go(Screen.HOME) }

    Box(Modifier.fillMaxSize().background(Wine)) {
        CompositionLocalProvider(LocalContentColor provides Cream, LocalTextStyle provides MaterialTheme.typography.bodyLarge) {
            if (screen == Screen.IDSET) {
                IdSetScreen(state, actions, onClose = leaveIdSet)
            } else {
                Home(
                    state, actions, onSource = { go(Screen.SOURCE) }, onSound = { go(Screen.SOUND) },
                    onIdSet = {
                        go(Screen.IDSET)
                        // Avec infrarouge, un seul geste suffit ; sinon l'écran explique la suite d'abord.
                        if (state.ir != IrSource.NONE) actions.startIdSet()
                    },
                )
                Panel(screen == Screen.SOURCE, if (state.canControl) stringResource(R.string.source) else stringResource(R.string.connection), full = false, onClose = { go(Screen.HOME) }) {
                    SourcePanel(state, actions, onDone = { go(Screen.HOME) })
                }
                Panel(screen == Screen.SOUND, state.soundName(), full = true, onClose = { go(Screen.HOME) }, note = if (state.soundModified()) stringResource(R.string.modified) else null) {
                    SoundPanel(state, actions)
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}

private fun UiState.activePreset() = (Presets.builtIn + customPresets).firstOrNull { it.name == preset }
@Composable
private fun UiState.soundName() = activePreset()?.title() ?: mode?.let { stringResource(it.label) } ?: stringResource(R.string.tune_sound)

/** Un curseur a bougé depuis le choix du preset. */
private fun UiState.soundModified() = activePreset()?.matches(this) == false

@Composable
private fun UiState.linkLabel() = when {
    link == Link.CONNECTED -> stringResource(R.string.link_bluetooth)
    link == Link.CONNECTING -> stringResource(R.string.link_connecting)
    ir != IrSource.NONE -> stringResource(R.string.link_infrared)
    else -> stringResource(R.string.link_offline)
}

/** Taille fixe pour l'affichage géant, qui ne doit pas déborder quand les textes sont agrandis. */
@Composable
private fun Dp.fixedSp(): TextUnit = with(LocalDensity.current) { toSp() }

/** Libellés sous icônes : suivent l'agrandissement jusqu'à 120 % pour rester entiers. */
@Composable
private fun keyLabelSize(): TextUnit = (14 * minOf(LocalDensity.current.fontScale, 1.2f)).dp.fixedSp()

@Composable
private fun Home(state: UiState, a: Actions, onSource: () -> Unit, onSound: () -> Unit, onIdSet: () -> Unit) {
    val on = state.canControl
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).heightIn(min = 60.dp).clickable(onClickLabel = stringResource(R.string.source_and_connection), onClick = onSource)
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f, fill = false)) {
                    Text(
                        when {
                            state.link == Link.CONNECTED -> state.source?.let { stringResource(it.label) } ?: stringResource(R.string.connected)
                            on -> stringResource(R.string.source)
                            else -> stringResource(R.string.not_connected)
                        },
                        style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(state.linkLabel(), style = MaterialTheme.typography.bodySmall, maxLines = 2)
                }
                Spacer(Modifier.width(10.dp))
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null)
            }
            Box(
                Modifier.size(64.dp).clickable(enabled = on, role = Role.Button, onClick = a.power),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.PowerSettingsNew, stringResource(R.string.power), tint = if (on) Cream else Rule) }
        }
        VolumeField(state, a, on, Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().background(if (on) Raspberry else Wine)) {
            Key(stringResource(R.string.mute), Icons.AutoMirrored.Rounded.VolumeOff, on, state.muted, a.mute)
            Key(stringResource(R.string.previous), Icons.Rounded.SkipPrevious, on, false, a.previous)
            Key(stringResource(R.string.play), Icons.Rounded.PlayArrow, on, false, a.playPause)
            Key(stringResource(R.string.next), Icons.Rounded.SkipNext, on, false, a.next)
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 92.dp).background(Sky)
                .clickable(role = Role.Button, onClick = onIdSet).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(LocalContentColor provides SkyInk) {
                Text(stringResource(R.string.id_set), style = MaterialTheme.typography.headlineMedium, maxLines = 1, softWrap = false)
                Spacer(Modifier.width(18.dp))
                Text(stringResource(R.string.sub_blinking), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Led(12.dp)
            }
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 68.dp).background(Night)
                .clickable(role = Role.Button, onClick = onSound).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(stringResource(R.string.sound))
                if (state.soundModified()) Text(stringResource(R.string.modified), style = MaterialTheme.typography.bodySmall, color = Rose)
            }
            Text(
                state.soundName(), Modifier.weight(1f).padding(horizontal = 16.dp),
                style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = null)
        }
    }
}

@Composable
private fun Led(size: Dp) = Box(Modifier.size(size).background(LedBlue, androidx.compose.foundation.shape.CircleShape))

@Composable
private fun RowScope.Key(label: String, icon: ImageVector, enabled: Boolean, active: Boolean, onClick: () -> Unit) {
    val ink = if (!enabled) Rose else if (active) Wine else Cream
    Column(
        Modifier.weight(1f).heightIn(min = 68.dp).background(if (active) Cream else Color.Transparent)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = ink)
        Spacer(Modifier.height(3.dp))
        Text(label, color = ink, fontSize = keyLabelSize(), style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
    }
}

/** Le haut monte, le bas baisse, la ligne se glisse. Maintenir répète. */
@Composable
private fun VolumeField(state: UiState, a: Actions, on: Boolean, modifier: Modifier) {
    var drag by remember { mutableStateOf<Float?>(null) }
    val current by rememberUpdatedState(state.volume)
    val glide = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val start = current ?: return@awaitEachGesture
            val line = size.height * (1f - start / MAX_VOLUME.toFloat())
            if (abs(down.position.y - line) > 32.dp.toPx()) return@awaitEachGesture
            var level = start.toFloat()
            fun move(dy: Float) {
                level = (level - dy / size.height * MAX_VOLUME).coerceIn(0f, MAX_VOLUME.toFloat())
                drag = level
            }
            val first = awaitVerticalTouchSlopOrCancellation(down.id) { change, over -> change.consume(); move(over) }
                ?: return@awaitEachGesture
            val done = verticalDrag(first.id) { move(it.positionChange().y); it.consume() }
            if (done) a.volumeTo(level.roundToInt())
            drag = null
        }
    }
    BoxWithConstraints(modifier.fillMaxWidth().then(glide)) {
        val h = maxHeight
        val volume = state.volume
        val shown = drag?.roundToInt() ?: volume ?: 0
        val lineY = h * ((drag ?: (volume ?: 0).toFloat()) / MAX_VOLUME)

        if (volume != null) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(lineY).background(Raspberry))

        val word = when {
            !on -> null
            state.muted -> stringResource(R.string.mute)
            volume == null -> stringResource(R.string.volume_short)
            else -> "$shown"
        }
        if (word != null) {
            val digits = volume != null && !state.muted
            // Hauteur des chiffres d'Anybody : environ 0,72 fois la taille du texte.
            val size = if (digits) minOf(210.dp, h * 0.5f, maxWidth * 0.52f) else minOf(96.dp, h * 0.4f)
            val capHeight = size * 0.74f
            val above = h - lineY >= capHeight + 28.dp
            // Large au volume fort, étroite au volume faible, par paliers de 10 %.
            val width = if (digits) (60 + shown * 14 / 100 * 10).coerceAtMost(130) else 100
            val spoken = if (digits) stringResource(R.string.volume_value, shown) else word
            Box(
                Modifier.align(Alignment.BottomStart).padding(start = 16.dp)
                    .offset(y = -(if (above) lineY + 6.dp else (lineY - capHeight - 26.dp).coerceAtLeast(0.dp)))
                    .height(capHeight),
            ) {
                Text(
                    word, softWrap = false, maxLines = 1,
                    modifier = Modifier.wrapContentHeight(Alignment.CenterVertically, unbounded = true)
                        .semantics { contentDescription = spoken },
                    style = TextStyle(
                        fontFamily = display(width), fontSize = size.fixedSp(), lineHeight = size.fixedSp(), color = Cream,
                    ),
                )
            }
        }

        Column(Modifier.fillMaxSize()) {
            VolumeHalf(stringResource(R.string.volume_up), Icons.Rounded.Add, on, Alignment.TopEnd, a.volumeUp)
            VolumeHalf(stringResource(R.string.volume_down), Icons.Rounded.Remove, on, Alignment.BottomEnd, a.volumeDown)
        }

        if (volume != null) {
            // Sans détection de geste ici : cette zone ne doit pas voler les appuis sur « − » et « + ».
            Box(
                Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .offset(y = -(lineY - 28.dp).coerceIn(0.dp, (h - 56.dp).coerceAtLeast(0.dp))).height(56.dp)
                    .adjustable(stringResource(R.string.volume), volume, 0..MAX_VOLUME, a.volumeTo),
            )
            Box(
                Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .offset(y = -(lineY - 2.dp).coerceAtLeast(0.dp)).height(4.dp).background(Cream),
            )
        }
    }
}

@Composable
private fun ColumnScope.VolumeHalf(label: String, icon: ImageVector, enabled: Boolean, align: Alignment, action: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val current by rememberUpdatedState(action)
    var repeated by remember { mutableStateOf(false) }
    LaunchedEffect(pressed) {
        if (pressed) {
            repeated = false
            delay(450)
            repeated = true
            while (true) {
                current()
                delay(150)
            }
        }
    }
    Box(
        Modifier.weight(1f).fillMaxWidth()
            .clickable(interaction, LocalIndication, enabled, role = Role.Button) { if (repeated) repeated = false else action() }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = align,
    ) { Icon(icon, label, Modifier.size(48.dp), tint = if (enabled) Cream else Rule) }
}

private val LocalIndication @Composable get() = androidx.compose.foundation.LocalIndication.current

/** Panneau tiré du bas. L'en-tête se tire vers le bas pour fermer, en plus du bouton et du retour. */
@Composable
private fun BoxScope.Panel(visible: Boolean, title: String, full: Boolean, onClose: () -> Unit, note: String? = null, content: @Composable ColumnScope.() -> Unit) {
    AnimatedVisibility(visible, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
        Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClickLabel = stringResource(R.string.close), onClick = onClose))
    }
    AnimatedVisibility(
        visible, Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically(tween(300)) { it }, exit = slideOutVertically(tween(220)) { it },
    ) {
        Column(
            Modifier.fillMaxWidth().statusBarsPadding().padding(top = if (full) 60.dp else 120.dp)
                .then(if (full) Modifier.fillMaxHeight() else Modifier)
                .background(Night).pointerInput(Unit) {}.semantics { paneTitle = title }
                .navigationBarsPadding().imePadding(),
        ) {
            var pulled by remember { mutableFloatStateOf(0f) }
            Row(
                Modifier.fillMaxWidth().pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { pulled = 0f },
                        onDragEnd = { if (pulled > 48.dp.toPx()) onClose() },
                    ) { change, dy -> change.consume(); pulled += dy }
                }.padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = Rose)
                }
                Box(Modifier.size(52.dp).clickable(role = Role.Button, onClick = onClose), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.close), Modifier.size(30.dp))
                }
            }
            content()
        }
    }
}
