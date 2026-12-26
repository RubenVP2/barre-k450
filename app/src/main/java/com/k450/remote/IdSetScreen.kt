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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
private fun title(s: IdSet) = when (s) {
    IdSet.Ready -> stringResource(R.string.idset_ready)
    is IdSet.Arming -> stringResource(R.string.idset_arming, s.seconds)
    IdSet.TurningOff -> stringResource(R.string.idset_turning_off)
    is IdSet.Holding -> stringResource(R.string.idset_holding)
    IdSet.PoweringOn -> stringResource(R.string.idset_powering_on)
    IdSet.ManualHold -> stringResource(R.string.idset_manual_hold)
    IdSet.ManualPower -> stringResource(R.string.idset_manual_power)
    IdSet.Confirm -> stringResource(R.string.idset_confirm)
    IdSet.Linked -> stringResource(R.string.idset_linked)
    IdSet.Failed -> stringResource(R.string.idset_failed)
}

@Composable
private fun body(s: IdSet, state: UiState): List<String> {
    val ir = state.ir != IrSource.NONE
    val led = stringResource(R.string.idset_led)
    return when (s) {
        IdSet.Ready -> listOf(
            led,
            when {
                ir -> stringResource(R.string.idset_ready_ir)
                state.link == Link.CONNECTED -> stringResource(R.string.idset_ready_bt)
                else -> stringResource(R.string.idset_ready_manual)
            },
        )
        is IdSet.Arming -> listOf(stringResource(R.string.idset_arming_body))
        IdSet.TurningOff -> listOf(stringResource(R.string.idset_turning_off_body))
        is IdSet.Holding -> listOf(stringResource(R.string.idset_holding_body))
        IdSet.PoweringOn -> listOf(stringResource(R.string.idset_powering_on_body))
        IdSet.ManualHold -> listOf(stringResource(R.string.idset_manual_hold_body))
        IdSet.ManualPower -> listOf(stringResource(R.string.idset_manual_power_body))
        IdSet.Confirm -> listOf(stringResource(R.string.idset_confirm_body))
        IdSet.Linked -> listOf(stringResource(R.string.idset_linked_body))
        IdSet.Failed -> listOfNotNull(
            stringResource(R.string.idset_failed_mute),
            if (ir) stringResource(R.string.idset_failed_ir) else null,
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
            ) { Icon(Icons.Rounded.Close, if (s.isRunning) stringResource(R.string.cancel) else stringResource(R.string.close), Modifier.size(28.dp)) }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Text(title(s), Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
                Spacer(Modifier.height(14.dp))
                body(s, state).forEach { Text(it, Modifier.padding(bottom = 12.dp)) }
                if (s == IdSet.Ready && state.ir == IrSource.NONE) Text(
                    stringResource(R.string.ir_adapter),
                    Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = a.useAudioAdapter).padding(vertical = 14.dp),
                    style = MaterialTheme.typography.labelLarge, color = Rose,
                )
            }
            when (s) {
                IdSet.Ready -> Slab(if (state.ir == IrSource.NONE) stringResource(R.string.idset_guide) else stringResource(R.string.idset_start), 230.dp, 52, led = true, onClick = a.startIdSet)
                IdSet.ManualHold -> Slab(stringResource(R.string.idset_shown), 200.dp, 44, onClick = a.idSetNext)
                IdSet.ManualPower -> Slab(stringResource(R.string.idset_is_on), 200.dp, 44, onClick = a.idSetNext)
                IdSet.Confirm -> {
                    Slab(stringResource(R.string.idset_yes), 230.dp, 56) { a.idSetResult(true) }
                    Slab(stringResource(R.string.no), 150.dp, 44, Raspberry, Cream) { a.idSetResult(false) }
                }
                IdSet.Linked -> Slab(stringResource(R.string.done), 140.dp, 44, onClick = onClose)
                IdSet.Failed -> Slab(stringResource(R.string.retry), 140.dp, 38, onClick = a.startIdSet)
                else -> Box(
                    Modifier.fillMaxWidth().heightIn(min = 96.dp).clickable(role = Role.Button, onClick = a.cancelIdSet),
                    contentAlignment = Alignment.Center,
                ) { Text(stringResource(R.string.cancel), style = MaterialTheme.typography.titleLarge) }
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
