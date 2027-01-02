package com.scanner.obd.ui

import android.content.Context
import android.telephony.TelephonyManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** How the cockpit, drawn for a phone lying down, fits the window it is in. */
@Immutable
data class ScreenFit(
    /** enlarges everything on a tablet, which is used from further away */
    val scale: Float = 1f,
    /** taller than wide: what sits side by side goes one below the other */
    val stacked: Boolean = false,
)

/** Smaller windows (a phone, a split screen) keep the phone sizes. Just under 600 dp, for rounding. */
private const val TABLET_MIN_DP = 590f
private const val STACKED_MIN_WIDTH_DP = 560f

fun screenFit(widthDp: Float, heightDp: Float): ScreenFit {
    val stacked = heightDp > widthDp && widthDp >= STACKED_MIN_WIDTH_DP
    if (minOf(widthDp, heightDp) < TABLET_MIN_DP) return ScreenFit(stacked = stacked)
    val scale = if (stacked) widthDp / 600f else minOf(widthDp / 840f, heightDp / 480f)
    return ScreenFit(scale.coerceIn(1f, 1.4f), stacked)
}

val LocalScreenFit = compositionLocalOf { ScreenFit() }

@Composable
fun FitScreen(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val window = LocalWindowInfo.current.containerSize
    val fit = screenFit(window.width / density.density, window.height / density.density)
    CompositionLocalProvider(LocalScreenFit provides fit) { Scaled(content) }
}

/** A dialog is a window of its own and starts again from the device's density. */
@Composable
private fun Scaled(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val scale = LocalScreenFit.current.scale
    CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale), content = content)
}

@Composable
fun FitDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable () -> Unit,
) = Dialog(onDismissRequest, properties) { Scaled(content) }

@Composable
fun FitAlertDialog(
    onDismissRequest: () -> Unit,
    containerColor: Color,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) = AlertDialog(
    onDismissRequest = onDismissRequest,
    containerColor = containerColor,
    confirmButton = { Scaled(confirmButton) },
    dismissButton = dismissButton?.let { { Scaled(it) } },
    title = title?.let { { Scaled(it) } },
    text = text?.let { { Scaled(it) } },
)

/** Two parts of a screen: side by side, or one above the other when the window is tall. */
@Composable
fun TwoPanes(
    firstShare: Float,
    modifier: Modifier = Modifier,
    spacing: Dp,
    stackedFirstShare: Float = firstShare,
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit,
) {
    if (LocalScreenFit.current.stacked) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(spacing)) {
            first(Modifier.weight(stackedFirstShare).fillMaxWidth())
            second(Modifier.weight(1f - stackedFirstShare).fillMaxWidth())
        }
    } else {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(spacing)) {
            first(Modifier.weight(firstShare).fillMaxHeight())
            second(Modifier.weight(1f - firstShare).fillMaxHeight())
        }
    }
}

/** Tablets without a voice line have no use for the phone screen. */
fun canMakeCalls(context: Context): Boolean {
    val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return false
    @Suppress("DEPRECATION")
    return telephony.isVoiceCapable
}
