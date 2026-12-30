package com.scanner.obd.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class ParkedCar(val lat: Double, val lon: Double, val at: Long) {
    fun place() = Place("Onde estacionei", dayAndTime(at), lat, lon)
}

/** Where the car was left: saved when the adapter disconnects, or by hand. */
object Parking {
    private fun prefs(context: Context) = context.getSharedPreferences("parking", Context.MODE_PRIVATE)

    fun save(context: Context, lat: Double, lon: Double) =
        prefs(context).edit().putString("spot", "$lat,$lon,${System.currentTimeMillis()}").apply()

    fun last(context: Context): ParkedCar? = runCatching {
        val (lat, lon, at) = prefs(context).getString("spot", null)!!.split(',')
        ParkedCar(lat.toDouble(), lon.toDouble(), at.toLong())
    }.getOrNull()
}

/** "Hoje · 14:10", "Ontem · 14:10" or "03/12 · 14:10". */
fun dayAndTime(at: Long, now: Long = System.currentTimeMillis()): String {
    fun day(time: Long) = Calendar.getInstance().apply { timeInMillis = time }.let { it.get(Calendar.YEAR) to it.get(Calendar.DAY_OF_YEAR) }
    val yesterday = Calendar.getInstance().apply { timeInMillis = now; add(Calendar.DAY_OF_YEAR, -1) }.timeInMillis
    val locale = Locale.forLanguageTag("pt-BR")
    val name = when (day(at)) {
        day(now) -> "Hoje"
        day(yesterday) -> "Ontem"
        else -> SimpleDateFormat("dd/MM", locale).format(Date(at))
    }
    return "$name · ${SimpleDateFormat("HH:mm", locale).format(Date(at))}"
}

@Composable
fun ParkingDialog(trip: TripController, onDismiss: () -> Unit) {
    val c = CockpitTokens.colors
    val context = LocalContext.current
    var car by remember { mutableStateOf(Parking.last(context)) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.width(420.dp).clip(RoundedCornerShape(16.dp)).background(c.surface).padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Onde estacionei", color = c.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                BigIconButton(Icons.Rounded.Close, "Fechar", size = 22.dp, onClick = onDismiss)
            }
            val saved = car
            Text(
                if (saved == null) "O app salva o local quando o adaptador OBD2 desconecta com o carro parado e o app aberto. Você também pode salvar agora."
                else listOfNotNull(dayAndTime(saved.at), trip.distanceTo(saved.place())?.let { "a ${distanceLabel(it)} daqui" }).joinToString(", "),
                color = c.textSecondary, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(bottom = 6.dp),
            )
            if (saved != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AccentButton("Voltar a pé", Modifier.weight(1f)) { walkTo(context, saved) }
                BigButton("Ver no mapa", Modifier.weight(1f)) {
                    onDismiss()
                    trip.pick(saved.place(), keep = false)
                }
            }
            val save = {
                val here = trip.position()
                if (here == null) {
                    Toast.makeText(context, "Aguardando o GPS.", Toast.LENGTH_SHORT).show()
                } else {
                    Parking.save(context, here.latitude, here.longitude)
                    car = Parking.last(context)
                }
            }
            if (saved == null) AccentButton("Salvar este local", Modifier.fillMaxWidth(), onClick = save)
            else BigButton("Estacionei aqui agora", Modifier.fillMaxWidth(), onClick = save)
        }
    }
}

/** Our own routes are for cars; Google Maps knows the ones on foot. */
private fun walkTo(context: Context, car: ParkedCar) {
    val spot = "${car.lat},${car.lon}"
    val walking = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$spot&mode=w")).setPackage("com.google.android.apps.maps")
    val anyMap = Intent(Intent.ACTION_VIEW, Uri.parse("geo:$spot?q=$spot(Meu carro)"))
    if (runCatching { context.startActivity(walking) }.isFailure && runCatching { context.startActivity(anyMap) }.isFailure) {
        Toast.makeText(context, "Nenhum app de mapas instalado.", Toast.LENGTH_SHORT).show()
    }
}
