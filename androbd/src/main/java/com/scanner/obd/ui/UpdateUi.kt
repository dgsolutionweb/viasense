package com.scanner.obd.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scanner.obd.update.AppUpdater
import com.scanner.obd.update.UpdateState
import com.scanner.obd.update.readableVersion

/** The version a notice is about, or null when there is nothing to tell. */
private fun UpdateState.newTag(): String? = when (this) {
    is UpdateState.Available -> tag
    is UpdateState.Downloading -> tag
    is UpdateState.Ready -> tag
    is UpdateState.Failed -> tag
    else -> null
}

private fun UpdateState.message(): String = when (this) {
    is UpdateState.Available -> "Versão ${readableVersion(tag)} disponível"
    is UpdateState.Downloading -> "Baixando a versão ${readableVersion(tag)}"
    is UpdateState.Ready -> "Versão ${readableVersion(tag)} pronta para instalar"
    is UpdateState.Failed -> if (tag != null) "O download falhou. Confira a internet." else "Não foi possível verificar. Confira a internet."
    UpdateState.Checking -> "Procurando atualização..."
    UpdateState.UpToDate -> "Você já tem a versão mais recente"
    UpdateState.Idle -> "Atualizações do app"
}

/** One line above the screen when there is a new version. It takes its own space: it must not cover the map. */
@Composable
fun UpdateNotice() {
    val update by AppUpdater.state.collectAsState()
    var dismissed by rememberSaveable { mutableStateOf<String?>(null) }
    val tag = update.newTag()
    val c = CockpitTokens.colors
    AnimatedVisibility(tag != null && tag != dismissed, enter = fadeIn(tween(200, easing = EaseOut)), exit = ExitTransition.None) {
        Row(
            Modifier.fillMaxWidth().background(c.surface).padding(start = 18.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                update.message(), color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            UpdateButton(update)
            EvIconButton(Icons.Rounded.Close, "Agora não", size = 22.dp) { dismissed = tag }
        }
    }
}

/** Installed version and the update button, for the settings of both looks. */
@Composable
fun UpdateSetting(modifier: Modifier = Modifier) {
    val update by AppUpdater.state.collectAsState()
    val c = CockpitTokens.colors
    Row(
        modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Viasense ${readableVersion(AppUpdater.installedVersion)}", color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(update.message(), color = c.textSecondary, fontSize = 13.sp, lineHeight = 17.sp)
        }
        UpdateButton(update)
    }
}

@Composable
private fun UpdateButton(update: UpdateState) {
    val context = LocalContext.current
    val c = CockpitTokens.colors
    val busy = update is UpdateState.Downloading || update is UpdateState.Checking
    val main = update.newTag() != null && !busy
    val label = when (update) {
        is UpdateState.Available -> "Atualizar"
        is UpdateState.Downloading -> "${update.percent}%"
        is UpdateState.Ready -> "Instalar"
        is UpdateState.Failed -> "Tentar de novo"
        UpdateState.Checking -> "Aguarde"
        UpdateState.Idle, UpdateState.UpToDate -> "Verificar"
    }
    Box(
        // 48 dp to touch, a little less to see
        Modifier.height(48.dp).pressable(enabled = !busy) { AppUpdater.act(context) }
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (main) c.accent else c.surfaceElevated)
            .widthIn(min = 104.dp)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, color = if (main) c.onAccent else c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}
