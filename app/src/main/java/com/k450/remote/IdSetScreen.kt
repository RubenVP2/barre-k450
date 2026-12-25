package com.k450.remote

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun title(s: IdSet) = when (s) {
    IdSet.Ready -> "Jumeler le caisson"
    is IdSet.Arming -> "ID SET dans ${s.seconds} s"
    IdSet.TurningOff -> "Extinction de la barre…"
    is IdSet.Holding -> "Envoi de l'ID SET…"
    IdSet.PoweringOn -> "Rallumage de la barre…"
    IdSet.ManualHold -> "Maintenez Muet 5 secondes"
    IdSet.ManualPower -> "Allumez la barre"
    IdSet.Confirm -> "La LED bleue est-elle fixe ?"
    IdSet.Linked -> "Caisson jumelé"
    IdSet.Failed -> "Liaison non établie"
}

private fun body(s: IdSet, state: UiState): List<String> {
    val ir = state.ir != IrSource.NONE
    val led = "La LED du caisson doit clignoter vite en bleu. Sinon, maintenez 5 secondes le bouton ID SET au dos du caisson."
    return when (s) {
        IdSet.Ready -> listOf(
            led,
            when {
                ir -> "Pointez le téléphone vers la barre. L'app s'occupe du reste en 20 secondes environ."
                state.link == Link.CONNECTED -> "Ce téléphone n'a pas d'infrarouge : prenez la télécommande Samsung. L'app éteint la barre, puis vous guide."
                else -> "Ce téléphone n'a pas d'infrarouge : prenez la télécommande Samsung et éteignez la barre."
            },
        )
        is IdSet.Arming -> listOf("Pointez le téléphone vers la barre. Elle va s'éteindre, puis se rallumer.")
        IdSet.TurningOff -> listOf("L'ID SET ne fonctionne que barre en veille.")
        is IdSet.Holding -> listOf("Gardez le téléphone pointé vers la barre. « ID SET » doit apparaître sur son afficheur.")
        IdSet.PoweringOn -> listOf("Continuez de viser la barre : elle va chercher le caisson.")
        IdSet.ManualHold -> listOf("Sur la télécommande Samsung, barre éteinte, jusqu'à voir « ID SET » sur son afficheur.")
        IdSet.ManualPower -> listOf("Avec le bouton marche, pendant que la LED du caisson clignote.")
        IdSet.Confirm -> listOf("Regardez le caisson. Elle doit rester allumée sans clignoter.")
        IdSet.Linked -> listOf("Il devrait maintenant se reconnecter seul quand vous allumez la barre.")
        IdSet.Failed -> listOfNotNull(
            "Si la barre a affiché MUTE, elle était allumée : éteignez-la d'abord.",
            if (ir) "Si rien ne s'est affiché, approchez-vous à 1 ou 2 mètres et visez l'afficheur." else null,
            led,
        )
    }
}

/** Le bleu monte avec l'avancement, comme un niveau. */
@Composable
fun IdSetScreen(state: UiState, a: Actions, onClose: () -> Unit) {
    val s = state.idSet
    val target = when (s) {
        IdSet.TurningOff -> .12f
        is IdSet.Holding -> .12f + s.progress * .63f
        IdSet.PoweringOn, IdSet.Linked -> 1f
        else -> 0f
    }
    val length = when (s) {
        IdSet.TurningOff -> 6000
        is IdSet.Holding -> 1000
        IdSet.PoweringOn -> 9000
        else -> 300
    }
    val fill by animateFloatAsState(target, tween(length, easing = LinearEasing), label = "avancement")

    Box(Modifier.fillMaxSize().background(Wine)) {
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(fill).background(Progress))
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Box(
                Modifier.align(Alignment.End).padding(end = 6.dp).size(56.dp).clickable(role = Role.Button, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Close, if (s.isRunning) "Annuler" else "Fermer", Modifier.size(28.dp)) }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Text(title(s), Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
                Spacer(Modifier.height(14.dp))
                body(s, state).forEach { Text(it, Modifier.padding(bottom = 12.dp)) }
                if (s == IdSet.Ready && state.ir == IrSource.NONE) Text(
                    "J'ai un adaptateur infrarouge (expérimental)",
                    Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = a.useAudioAdapter).padding(vertical = 14.dp),
                    style = MaterialTheme.typography.labelLarge, color = Rose,
                )
            }
            when (s) {
                IdSet.Ready -> Slab(if (state.ir == IrSource.NONE) "Me guider" else "Lancer\nID SET", 230.dp, 52, led = true, onClick = a.startIdSet)
                IdSet.ManualHold -> Slab("ID SET s'affiche", 200.dp, 44, onClick = a.idSetNext)
                IdSet.ManualPower -> Slab("Elle est allumée", 200.dp, 44, onClick = a.idSetNext)
                IdSet.Confirm -> {
                    Slab("Oui, fixe", 230.dp, 56) { a.idSetResult(true) }
                    Slab("Non", 150.dp, 44, Raspberry, Cream) { a.idSetResult(false) }
                }
                IdSet.Linked -> Slab("Terminer", 140.dp, 44, onClick = onClose)
                IdSet.Failed -> Slab("Recommencer", 140.dp, 38, onClick = a.startIdSet)
                else -> Box(
                    Modifier.fillMaxWidth().heightIn(min = 96.dp).clickable(role = Role.Button, onClick = a.cancelIdSet),
                    contentAlignment = Alignment.Center,
                ) { Text("Annuler", style = MaterialTheme.typography.titleLarge) }
            }
        }
    }
}

@Composable
private fun Slab(label: String, height: Dp, size: Int, color: Color = Sky, ink: Color = SkyInk, led: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = height).background(color).clickable(role = Role.Button, onClick = onClick).padding(20.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            label, Modifier.weight(1f), color = ink,
            style = TextStyle(fontFamily = display(100), fontSize = size.sp, lineHeight = (size * .95f).sp),
        )
        if (led) {
            Spacer(Modifier.width(12.dp))
            val alpha by rememberInfiniteTransition(label = "led")
                .animateFloat(1f, .15f, infiniteRepeatable(tween(350), RepeatMode.Reverse), label = "led")
            Box(Modifier.padding(bottom = 10.dp).size(24.dp).alpha(alpha).background(LedBlue, CircleShape))
        }
    }
}
