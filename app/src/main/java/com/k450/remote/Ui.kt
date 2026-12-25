package com.k450.remote

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Input
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

enum class Tab(val label: String, val icon: ImageVector) {
    REMOTE("Contrôle", Icons.Rounded.SettingsRemote),
    SOUND("Son", Icons.Rounded.Tune),
    IDSET("ID SET", Icons.Rounded.Speaker),
}

class Actions(
    val power: () -> Unit = {}, val mute: () -> Unit = {},
    val volumeUp: () -> Unit = {}, val volumeDown: () -> Unit = {},
    val nextSource: () -> Unit = {}, val source: (Source) -> Unit = {},
    val playPause: () -> Unit = {}, val next: () -> Unit = {}, val previous: () -> Unit = {},
    val surround: () -> Unit = {}, val mode: (SoundMode) -> Unit = {}, val cycleMode: () -> Unit = {},
    val woofer: (Int) -> Unit = {}, val wooferStep: (Boolean) -> Unit = {},
    val eq: (Int, Int) -> Unit = { _, _ -> }, val eqReset: () -> Unit = {},
    val applyPreset: (Preset) -> Unit = {}, val savePreset: (String) -> Unit = {}, val deletePreset: (String) -> Unit = {},
    val startIdSet: () -> Unit = {}, val cancelIdSet: () -> Unit = {},
    val idSetResult: (Boolean) -> Unit = {}, val idSetReset: () -> Unit = {},
    val useAudioAdapter: () -> Unit = {},
    val connect: (String) -> Unit = {}, val disconnect: () -> Unit = {},
    val askPermission: () -> Unit = {}, val openBluetooth: () -> Unit = {},
    val messageShown: () -> Unit = {},
)

@Composable
fun RemoteApp(state: UiState, tab: Tab, onTab: (Tab) -> Unit, actions: Actions) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            actions.messageShown()
        }
    }
    var picking by remember { mutableStateOf(false) }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = { BarDisplay(state, onConnect = { picking = true }) },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach {
                    NavigationBarItem(
                        selected = tab == it,
                        onClick = { onTab(it) },
                        icon = { Icon(it.icon, contentDescription = null) },
                        label = { Text(it.label, maxLines = 1, softWrap = false) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding(), contentAlignment = Alignment.TopCenter) {
            key(tab) {
                Column(
                    Modifier
                        .widthIn(max = 560.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                ) {
                    when (tab) {
                        Tab.REMOTE -> RemoteTab(state, actions, onIdSet = { onTab(Tab.IDSET) })
                        Tab.SOUND -> SoundTab(state, actions)
                        Tab.IDSET -> IdSetTab(state, actions)
                    }
                }
            }
        }
    }
    if (picking) DevicePicker(state, actions) { picking = false }
}

/** Bandeau noir : reprend la façade de la barre et son afficheur. */
@Composable
private fun BarDisplay(state: UiState, onConnect: () -> Unit) {
    val connected = state.link == Link.CONNECTED
    Surface(color = BarBlack, contentColor = BarText) {
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        connected && state.muted -> "Muet"
                        connected -> listOfNotNull(
                            state.source?.label ?: "Connectée",
                            state.volume?.let { "Vol. $it" },
                        ).joinToString("  ·  ")
                        else -> "Soundbar K450"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    when {
                        connected -> "Commandée en Bluetooth"
                        state.link == Link.CONNECTING -> "Connexion Bluetooth…"
                        state.ir != IrSource.NONE -> "Commandée en infrarouge : visez la barre"
                        else -> "Non connectée"
                    },
                    style = MaterialTheme.typography.bodyMedium, color = BarDim,
                )
            }
            if (state.link == Link.CONNECTING) {
                CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), color = LinkBlue, strokeWidth = 2.dp)
            } else {
                IconButton(onClick = onConnect) {
                    Icon(
                        if (connected) Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth,
                        contentDescription = "Connexion Bluetooth",
                        tint = if (connected) LinkBlue else BarText,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Spacer(Modifier.height(28.dp))
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun RemoteTab(state: UiState, a: Actions, onIdSet: () -> Unit) {
    val on = state.canControl
    if (!on && state.link == Link.OFFLINE) {
        Text(
            "Touchez l'icône Bluetooth en haut pour connecter la barre. Elle doit être allumée.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 16.dp),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        KeyButton("Marche", Icons.Rounded.PowerSettingsNew, on, Modifier.weight(1f), onClick = a.power)
        KeyButton("Source", Icons.AutoMirrored.Rounded.Input, on, Modifier.weight(1f), onClick = a.nextSource)
        KeyButton("Muet", Icons.AutoMirrored.Rounded.VolumeOff, on, Modifier.weight(1f), active = state.muted, onClick = a.mute)
    }
    Spacer(Modifier.height(16.dp))
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            HoldButton("Baisser le volume", Icons.Rounded.Remove, on, a.volumeDown)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                state.volume?.let { Text("$it", style = MaterialTheme.typography.headlineMedium) }
                Text("Volume", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HoldButton("Monter le volume", Icons.Rounded.Add, on, a.volumeUp)
        }
    }

    Spacer(Modifier.height(16.dp))
    Button(onClick = onIdSet, modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)) {
        Icon(Icons.Rounded.Speaker, contentDescription = null)
        Spacer(Modifier.width(12.dp))
        Text("Jumeler le caisson (ID SET)", style = MaterialTheme.typography.titleMedium)
    }

    SectionTitle("Source")
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Source.entries.forEach { s ->
            FilterChip(
                selected = state.source == s,
                onClick = { a.source(s) },
                enabled = state.link == Link.CONNECTED || (on && s.ir != null),
                label = { Text(s.label) },
            )
        }
    }

    SectionTitle("Lecture")
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        KeyButton("Précédent", Icons.Rounded.SkipPrevious, on, Modifier.weight(1f), onClick = a.previous)
        KeyButton("Lecture", Icons.Rounded.PlayArrow, on, Modifier.weight(1f), onClick = a.playPause)
        KeyButton("Suivant", Icons.Rounded.SkipNext, on, Modifier.weight(1f), onClick = a.next)
    }
}

@Composable
private fun KeyButton(
    label: String, icon: ImageVector, enabled: Boolean, modifier: Modifier = Modifier,
    active: Boolean = false, onClick: () -> Unit,
) {
    FilledTonalButton(
        onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 76.dp),
        shape = MaterialTheme.shapes.large,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 12.dp),
        colors = if (active) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null)
            Spacer(Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

/** Un appui = un cran ; maintenir répète. */
@Composable
private fun HoldButton(label: String, icon: ImageVector, enabled: Boolean, action: () -> Unit) {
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
    FilledIconButton(
        onClick = { if (repeated) repeated = false else action() },
        enabled = enabled, interactionSource = interaction, modifier = Modifier.size(72.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) { Icon(icon, contentDescription = label, Modifier.size(32.dp)) }
}

private fun signed(v: Int) = if (v > 0) "+$v" else "$v"

private val EqBands = listOf("150 Hz", "300 Hz", "600 Hz", "1,2 kHz", "2,5 kHz", "5 kHz", "10 kHz")

@Composable
private fun SoundTab(state: UiState, a: Actions) {
    val bt = state.link == Link.CONNECTED
    if (bt) {
        PresetSection(state, a)
        SectionTitle("Mode sonore")
    } else {
        Text("Mode sonore", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(10.dp))
    }
    if (!bt) {
        // En infrarouge, la barre n'offre que les touches cycliques de la télécommande.
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KeyButton("Mode suivant", Icons.Rounded.GraphicEq, state.canControl, Modifier.weight(1f), onClick = a.cycleMode)
            KeyButton("Surround", Icons.Rounded.SurroundSound, state.canControl, Modifier.weight(1f), onClick = a.surround)
        }
        SectionTitle("Caisson de basses")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KeyButton("Moins", Icons.Rounded.Remove, state.canControl, Modifier.weight(1f)) { a.wooferStep(false) }
            KeyButton("Plus", Icons.Rounded.Add, state.canControl, Modifier.weight(1f)) { a.wooferStep(true) }
        }
        Spacer(Modifier.height(24.dp))
        Text(
            "Connectez la barre en Bluetooth pour utiliser les presets, choisir un mode directement et régler l'égaliseur 7 bandes.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SoundMode.entries.forEach { m ->
            FilterChip(selected = state.mode == m, onClick = { a.mode(m) }, label = { Text(m.label) })
        }
    }
    Spacer(Modifier.height(8.dp))
    FilledTonalButton(onClick = a.surround, modifier = Modifier.heightIn(min = 48.dp)) {
        Icon(Icons.Rounded.SurroundSound, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Activer ou couper le surround")
    }

    SectionTitle("Caisson de basses")
    val off = state.woofer == -12
    Row(verticalAlignment = Alignment.CenterVertically) {
        LevelSlider("Niveau du caisson", if (off) 0 else state.woofer, !off, Modifier.weight(1f), a.woofer)
        Text(
            if (off) "Coupé" else signed(state.woofer),
            Modifier.widthIn(min = 56.dp).padding(start = 12.dp), style = MaterialTheme.typography.titleMedium,
        )
        Switch(
            checked = !off, onCheckedChange = { a.woofer(if (it) 0 else -12) },
            modifier = Modifier.semantics { contentDescription = "Caisson actif" },
        )
    }

    SectionTitle("Égaliseur")
    EqBands.forEachIndexed { i, name ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.width(68.dp), style = MaterialTheme.typography.bodyMedium)
            LevelSlider(name, state.eq[i], true, Modifier.weight(1f)) { a.eq(i, it) }
            Text(signed(state.eq[i]), Modifier.width(36.dp).padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }
    Spacer(Modifier.height(8.dp))
    Text(
        "La barre ne renvoie pas ces réglages : l'app affiche les derniers qu'elle a envoyés.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    TextButton(onClick = a.eqReset) { Text("Remettre l'égaliseur à zéro") }
}

@Composable
private fun PresetSection(state: UiState, a: Actions) {
    var naming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    val mine = state.customPresets.firstOrNull { it.name == state.preset }

    Text("Presets", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
    Spacer(Modifier.height(10.dp))
    PresetChips(Presets.builtIn, state, a)
    if (state.customPresets.isNotEmpty()) {
        SectionTitle("Mes presets")
        PresetChips(state.customPresets, state, a)
    }
    Spacer(Modifier.height(8.dp))
    if (mine != null && !mine.matches(state)) {
        Button(onClick = { a.savePreset(mine.name) }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Mettre à jour « ${mine.name} »")
        }
        Spacer(Modifier.height(4.dp))
    }
    if (naming) {
        NamePreset(state.customPresets, onSave = { naming = false; a.savePreset(it) }, onClose = { naming = false })
    } else {
        FilledTonalButton(onClick = { naming = true }, enabled = state.mode != null, modifier = Modifier.heightIn(min = 48.dp)) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Enregistrer mes réglages")
        }
    }
    if (state.mode == null) {
        Spacer(Modifier.height(4.dp))
        Note("Choisissez d'abord un preset ou un mode sonore : la barre ne dit pas lequel est actif.")
    }
    if (mine != null && !naming) {
        TextButton(onClick = { deleting = mine.name }) { Text("Supprimer « ${mine.name} »") }
    }

    deleting?.let { name ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Supprimer « $name » ?") },
            text = { Text("Le son actuel de la barre ne change pas.") },
            confirmButton = { TextButton(onClick = { deleting = null; a.deletePreset(name) }) { Text("Supprimer") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Garder") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PresetChips(presets: List<Preset>, state: UiState, a: Actions) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        presets.forEach { p ->
            FilterChip(
                selected = state.preset == p.name && p.matches(state),
                onClick = { a.applyPreset(p) }, label = { Text(p.name) },
            )
        }
    }
}

@Composable
private fun NamePreset(existing: List<Preset>, onSave: (String) -> Unit, onClose: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val error = Presets.nameError(name, existing)
    val save = { if (error == null) onSave(name.trim()) }
    OutlinedTextField(
        value = name, onValueChange = { name = it.take(Presets.MAX_NAME) }, modifier = Modifier.fillMaxWidth(),
        label = { Text("Nom du preset") }, singleLine = true,
        isError = name.isNotBlank() && error != null,
        supportingText = { Text(error?.takeIf { name.isNotBlank() } ?: "Enregistre le mode sonore, le caisson et l'égaliseur.") },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { save() }),
    )
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = save, enabled = error == null, modifier = Modifier.heightIn(min = 48.dp)) { Text("Enregistrer") }
        TextButton(onClick = onClose, modifier = Modifier.heightIn(min = 48.dp)) { Text("Annuler") }
    }
}

@Composable
private fun LevelSlider(name: String, value: Int, enabled: Boolean, modifier: Modifier, onSet: (Int) -> Unit) {
    var drag by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Slider(
        value = drag, onValueChange = { drag = it }, onValueChangeFinished = { onSet(drag.roundToInt()) },
        valueRange = -6f..6f, steps = 11, enabled = enabled,
        colors = SliderDefaults.colors(activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
        modifier = modifier.semantics { contentDescription = name },
    )
}

/** Réplique de la LED LINK du caisson : clignote pendant l'appairage, fixe une fois lié. */
@Composable
private fun LinkLed(blinking: Boolean, lit: Boolean) {
    val alpha = if (blinking) {
        rememberInfiniteTransition(label = "led").animateFloat(
            1f, 0.15f, infiniteRepeatable(tween(350), RepeatMode.Reverse), label = "led",
        ).value
    } else if (lit) 1f else 0.25f
    Box(Modifier.size(16.dp).alpha(alpha).background(LinkBlue, CircleShape))
}

@Composable
private fun IdSetTab(state: UiState, a: Actions) {
    val s = state.idSet
    Row(verticalAlignment = Alignment.CenterVertically) {
        LinkLed(blinking = s is IdSet.TurningOff || s is IdSet.Holding || s is IdSet.PoweringOn || s is IdSet.Confirm, lit = s is IdSet.Linked)
        Spacer(Modifier.width(12.dp))
        Text(
            when (s) {
                IdSet.Ready -> "Jumeler le caisson"
                IdSet.TurningOff -> "Extinction de la barre…"
                is IdSet.Holding -> "Envoi de l'ID SET…"
                IdSet.PoweringOn -> "Rallumage de la barre…"
                IdSet.Confirm -> "La LED bleue est-elle fixe ?"
                IdSet.Linked -> "Caisson jumelé"
                IdSet.Failed -> "Liaison non établie"
            },
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite },
        )
    }
    Spacer(Modifier.height(16.dp))
    when (s) {
        IdSet.Ready -> if (state.ir == IrSource.NONE) NoIr(a) else {
            Step("La LED du caisson clignote déjà vite en bleu ? Passez à la suite. Sinon, maintenez 5 secondes le bouton ID SET au dos du caisson avec un objet pointu.")
            Step(
                if (state.link == Link.CONNECTED) "Pointez le téléphone vers la barre. L'app l'éteindra elle-même."
                else "Vérifiez que la barre est éteinte (en veille), puis pointez le téléphone vers elle."
            )
            Spacer(Modifier.height(12.dp))
            Button(onClick = a.startIdSet, modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp)) {
                Text("Lancer ID SET", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.height(12.dp))
            Note("L'app maintient Mute environ 6 secondes, puis rallume la barre. Vous n'avez rien d'autre à toucher.")
        }
        IdSet.TurningOff, is IdSet.Holding, IdSet.PoweringOn -> {
            Text(
                when (s) {
                    is IdSet.Holding -> "Gardez le téléphone pointé vers la barre. « ID SET » doit apparaître sur son afficheur."
                    IdSet.PoweringOn -> "Continuez de viser la barre : elle va se rallumer et chercher le caisson."
                    else -> "L'ID SET ne fonctionne que barre en veille."
                },
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.height(24.dp))
            if (s is IdSet.Holding) LinearProgressIndicator(progress = { s.progress }, Modifier.fillMaxWidth())
            else LinearProgressIndicator(Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
            OutlinedButton(onClick = a.cancelIdSet, modifier = Modifier.heightIn(min = 48.dp)) { Text("Annuler") }
        }
        IdSet.Confirm -> {
            Text("Regardez la LED LINK du caisson. Elle doit rester allumée sans clignoter.", style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { a.idSetResult(true) }, Modifier.weight(1f).heightIn(min = 56.dp)) { Text("Oui, fixe") }
                OutlinedButton(onClick = { a.idSetResult(false) }, Modifier.weight(1f).heightIn(min = 56.dp)) { Text("Non") }
            }
        }
        IdSet.Linked -> {
            Text("Le caisson se reconnectera seul à chaque allumage de la barre.", style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(20.dp))
            OutlinedButton(onClick = a.idSetReset, modifier = Modifier.heightIn(min = 48.dp)) { Text("Terminer") }
        }
        IdSet.Failed -> {
            Step("Si la barre a affiché MUTE au lieu d'ID SET, elle était allumée : éteignez-la avant de recommencer.")
            Step("Si rien ne s'est affiché, approchez-vous à 1 ou 2 mètres et visez l'afficheur.")
            Step("Si ID SET s'est affiché, refaites les 5 secondes sur le bouton du caisson : sa LED doit clignoter pendant l'envoi.")
            Spacer(Modifier.height(12.dp))
            Button(onClick = a.idSetReset, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Recommencer") }
        }
    }
}

@Composable
private fun NoIr(a: Actions) {
    Text(
        "Ce téléphone n'a pas d'émetteur infrarouge. La K450 n'accepte l'ID SET que par infrarouge : le Bluetooth ne suffit pas.",
        style = MaterialTheme.typography.bodyLarge,
    )
    SectionTitle("Avec la télécommande Samsung")
    Step("Si la LED bleue du caisson ne clignote pas vite, maintenez son bouton ID SET 5 secondes.")
    Step("Barre éteinte, maintenez Muet sur la télécommande 5 secondes, jusqu'à voir ID SET.")
    Step("Allumez la barre. La LED du caisson devient fixe.")
    SectionTitle("Avec un adaptateur infrarouge")
    Note("Compatible avec les petits adaptateurs passifs pour prise casque. Fonction expérimentale : l'app monte le volume au maximum pendant l'envoi, ne branchez pas d'écouteurs.")
    Spacer(Modifier.height(12.dp))
    FilledTonalButton(onClick = a.useAudioAdapter, modifier = Modifier.heightIn(min = 48.dp)) { Text("Utiliser l'adaptateur branché") }
}

@Composable
private fun Step(text: String) {
    Row(Modifier.padding(vertical = 8.dp)) {
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Note(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DevicePicker(state: UiState, a: Actions, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            Text("Connexion Bluetooth", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            when {
                state.needsPermission -> {
                    Note("L'app a besoin de l'autorisation « Appareils à proximité » pour parler à la barre.")
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { onClose(); a.askPermission() }) { Text("Autoriser") }
                }
                state.link == Link.CONNECTED -> {
                    Note("La barre est connectée.")
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(onClick = { onClose(); a.disconnect() }) { Text("Déconnecter") }
                }
                else -> {
                    Note(
                        if (state.devices.isEmpty()) "Aucun appareil associé. Mettez la barre sur la source BT, puis associez-la dans les réglages Bluetooth."
                        else "Choisissez la barre. Son nom commence par « [AV] Samsung Soundbar »."
                    )
                    state.devices.forEach { d ->
                        ListItem(
                            headlineContent = { Text(d.name) },
                            leadingContent = {
                                Icon(if (d.looksLikeSoundbar()) Icons.Rounded.Speaker else Icons.Rounded.Bluetooth, contentDescription = null)
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable { onClose(); a.connect(d.address) },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { onClose(); a.openBluetooth() }) { Text("Ouvrir les réglages Bluetooth") }
                }
            }
        }
    }
}
