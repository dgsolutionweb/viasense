package com.scanner.obd.ui

import android.Manifest
import android.content.Context
import android.provider.CallLog
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CallMade
import androidx.compose.material.icons.outlined.CallMissed
import androidx.compose.material.icons.outlined.CallReceived
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
data class Contact(val name: String, val number: String, val starred: Boolean)

enum class CallKind { IN, OUT, MISSED }

@Immutable
data class RecentCall(val name: String, val number: String, val kind: CallKind, val timeMs: Long)

object PhoneBook {
    fun contacts(context: Context): List<Contact> = runCatching {
        val phone = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.STARRED,
        )
        context.contentResolver.query(
            phone,
            projection,
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE LOCALIZED",
        )?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val name = cursor.getString(0).orEmpty()
                    val number = cursor.getString(1).orEmpty()
                    if (name.isNotBlank() && number.isNotBlank()) add(Contact(name, number, cursor.getInt(2) != 0))
                }
            }.distinctBy { it.name to it.number.filter(Char::isDigit).takeLast(8) }
        }
    }.getOrNull().orEmpty()

    fun recents(context: Context): List<RecentCall> = runCatching {
        val projection = arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE)
        context.contentResolver.query(CallLog.Calls.CONTENT_URI, projection, null, null, "${CallLog.Calls.DATE} DESC")
            ?.use { cursor ->
                buildList {
                    while (size < 80 && cursor.moveToNext()) {
                        val kind = when (cursor.getInt(2)) {
                            CallLog.Calls.OUTGOING_TYPE -> CallKind.OUT
                            CallLog.Calls.MISSED_TYPE, CallLog.Calls.REJECTED_TYPE -> CallKind.MISSED
                            else -> CallKind.IN
                        }
                        val number = cursor.getString(1).orEmpty()
                        add(RecentCall(cursor.getString(0).orEmpty().ifBlank { number }, number, kind, cursor.getLong(3)))
                    }
                }
            }
    }.getOrNull().orEmpty()

    val permissions = arrayOf(
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.READ_CALL_LOG,
        Manifest.permission.CALL_PHONE,
    )
}

private enum class PhoneTab(val label: String) { RECENTS("Recentes"), FAVORITES("Favoritos"), CONTACTS("Contatos") }

private val CallGreen = Color(0xFF157F47)

private val EMERGENCY = listOf("Polícia" to "190", "SAMU" to "192", "Bombeiros" to "193")

@Composable
fun PhoneScreen(onDial: (String) -> Unit) {
    val c = CockpitTokens.colors
    val context = LocalContext.current
    var typed by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableStateOf(PhoneTab.RECENTS) }
    var query by rememberSaveable { mutableStateOf("") }
    var permissionRound by remember { mutableStateOf(0) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permissionRound++
    }
    val contacts by produceState(emptyList<Contact>(), permissionRound) {
        value = withContext(Dispatchers.IO) { PhoneBook.contacts(context) }
    }
    val recents by produceState(emptyList<RecentCall>(), permissionRound) {
        value = withContext(Dispatchers.IO) { PhoneBook.recents(context) }
    }
    val missing = remember(permissionRound) { PhoneBook.permissions.any { !MediaLibrary.has(context, it) } }

    val electric = LocalAppLook.current == AppLook.ELECTRIC
    Row(modifier = Modifier.fillMaxSize().padding(if (electric) 12.dp else 10.dp), horizontalArrangement = Arrangement.spacedBy(if (electric) 30.dp else 10.dp)) {
        Column(modifier = Modifier.weight(0.58f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (electric) EvTabs(PhoneTab.entries.map { it to it.label }, tab) { tab = it } else Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PhoneTab.entries.forEach { item ->
                    val selected = item == tab
                    Text(
                        item.label,
                        color = if (selected) c.accent else c.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .pressable { tab = item }
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) c.accentSoft else c.surface)
                            .padding(vertical = 12.dp),
                    )
                }
            }

            if (missing) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Permita contatos, histórico e ligações para usar o telefone aqui.",
                        color = c.textSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Button(onClick = { ask.launch(PhoneBook.permissions) }) { Text("Permitir") }
                }
            }

            if (tab == PhoneTab.CONTACTS) {
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surfaceElevated).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.Search, null, tint = c.textSecondary, modifier = Modifier.size(18.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text("Buscar contato", color = c.textSecondary, fontSize = 14.sp)
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(color = c.textPrimary, fontSize = 14.sp),
                            cursorBrush = SolidColor(c.accent),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (electric) 0.dp else 6.dp)) {
                when (tab) {
                    PhoneTab.RECENTS -> {
                        if (recents.isEmpty()) item { EmptyNote("Nenhuma ligação recente") }
                        val now = System.currentTimeMillis()
                        recents.groupBy { dayGroup(it.timeMs, now) }.forEach { (group, calls) ->
                            item {
                                if (electric) Text(group.label, color = c.textSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 14.dp, top = 6.dp))
                                else Text(group.label, color = c.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            items(calls) { call ->
                                val format = if (group == DayGroup.OLDER) "dd/MM HH:mm" else "HH:mm"
                                PersonRow(
                                    name = call.name,
                                    detail = SimpleDateFormat(format, Locale.forLanguageTag("pt-BR")).format(Date(call.timeMs)),
                                    kind = call.kind,
                                    onClick = { onDial(call.number) },
                                )
                            }
                        }
                    }
                    PhoneTab.FAVORITES -> {
                        val favorites = contacts.filter { it.starred }
                        if (favorites.isEmpty()) item { EmptyNote("Marque contatos com estrela na agenda para vê-los aqui") }
                        items(favorites) { PersonRow(it.name, it.number, null) { onDial(it.number) } }
                    }
                    PhoneTab.CONTACTS -> {
                        val found = contacts.filter { matchesQuery(it.name, it.number, query) }
                        if (found.isEmpty()) item { EmptyNote("Nenhum contato") }
                        items(found) { PersonRow(it.name, it.number, null) { onDial(it.number) } }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EMERGENCY.forEach { (label, number) ->
                    Text(
                        "$label $number",
                        color = c.red,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .pressable { onDial(number) }
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.redSoft)
                            .padding(vertical = 11.dp),
                    )
                }
            }
        }

        CockpitCard(modifier = Modifier.weight(0.42f).fillMaxHeight()) {
            Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        typed.ifEmpty { "Digite o número" },
                        color = if (typed.isEmpty()) c.textSecondary else c.textPrimary,
                        fontSize = if (typed.isEmpty()) 15.sp else 24.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.StartEllipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (typed.isNotEmpty()) {
                        RoundControl(Icons.AutoMirrored.Outlined.Backspace, "Apagar", 40, Color.Transparent, c.textSecondary) {
                            typed = typed.dropLast(1)
                        }
                    }
                }
                listOf("123", "456", "789", "*0#").forEach { row ->
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { key ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .pressable { if (typed.length < 18) typed += key }
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (electric) Color.Transparent else c.surfaceElevated),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(key.toString(), color = c.textPrimary, fontSize = if (electric) 30.sp else 22.sp, fontWeight = if (electric) FontWeight.Medium else FontWeight.SemiBold)
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .pressable(enabled = typed.isNotEmpty()) { onDial(typed) }
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (electric) CallGreen.copy(alpha = if (typed.isEmpty()) 0.45f else 1f) else if (typed.isEmpty()) c.surfaceElevated else c.accent),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    val tint = if (electric) Color.White else if (typed.isEmpty()) c.textSecondary else c.onAccent
                    Icon(Icons.Outlined.Call, null, tint = tint, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Ligar", color = tint, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun EmptyNote(text: String) {
    Text(
        text,
        color = CockpitTokens.colors.textSecondary,
        fontSize = 13.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(24.dp),
    )
}

@Composable
private fun PersonRow(name: String, detail: String, kind: CallKind?, onClick: () -> Unit) {
    val c = CockpitTokens.colors
    if (LocalAppLook.current == AppLook.ELECTRIC) {
        Row(Modifier.fillMaxWidth().height(62.dp).pressable(onClick = onClick).hairline().padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name, color = c.textPrimary, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val missed = kind == CallKind.MISSED
                Text(if (missed) "$detail, perdida" else detail, color = if (missed) c.red else c.textSecondary, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1)
            }
            Box(Modifier.width(62.dp).height(48.dp).clip(RoundedCornerShape(10.dp)).background(CallGreen), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Call, "Ligar", tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .pressable(onClick = onClick)
            .clip(RoundedCornerShape(12.dp))
            .background(c.surface)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(c.accentSoft), contentAlignment = Alignment.Center) {
            Text(name.take(1).uppercase(), color = c.accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f)) {
            Text(name, color = c.textPrimary, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, color = c.textSecondary, fontSize = 11.sp, maxLines = 1)
        }
        val (icon, tint) = when (kind) {
            CallKind.IN -> Icons.Outlined.CallReceived to c.textSecondary
            CallKind.OUT -> Icons.Outlined.CallMade to c.textSecondary
            CallKind.MISSED -> Icons.Outlined.CallMissed to c.red
            null -> Icons.Outlined.Call to c.textSecondary
        }
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
    }
}
