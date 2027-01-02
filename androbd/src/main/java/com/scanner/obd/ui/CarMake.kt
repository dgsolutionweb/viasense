package com.scanner.obd.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Brands sold in Brazil. Not all have a list of codes: see [makerTitle]. */
enum class CarMake(val label: String) {
    VOLKSWAGEN("Volkswagen"),
    CHEVROLET("Chevrolet"),
    FIAT("Fiat"),
    FORD("Ford"),
    TOYOTA("Toyota"),
    HONDA("Honda"),
    HYUNDAI("Hyundai"),
    RENAULT("Renault"),
    NISSAN("Nissan"),
    JEEP("Jeep"),
    OTHER("Outra"),
}

/** Meaning of the codes of each brand, read once from the file that comes with the app. */
private val makerCodes: Map<CarMake, Map<String, String>> by lazy {
    val found = mutableMapOf<CarMake, MutableMap<String, String>>()
    var current = mutableMapOf<String, String>()
    CarMake::class.java.getResourceAsStream("/viasense/maker_codes.txt")?.bufferedReader()?.useLines { lines ->
        lines.filter { it.isNotBlank() && !it.startsWith("#") }.forEach { line ->
            if (line.startsWith("[")) {
                current = found.getOrPut(CarMake.valueOf(line.trim('[', ']'))) { mutableMapOf() }
            } else {
                current[line.substringBefore(' ')] = line.substringAfter(' ')
            }
        }
    }
    found
}

/** What [make] means by [code]; null when it is not in our list. */
fun makerTitle(code: String, make: CarMake?): String? = makerCodes[make]?.get(code.trim().uppercase())

/** The brand of the car. Touching the chosen one again clears it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MakeSetting(make: CarMake?, onChange: (CarMake?) -> Unit, modifier: Modifier = Modifier) {
    val c = CockpitTokens.colors
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Alguns códigos de falha mudam de significado conforme a marca.", color = c.textSecondary, fontSize = 13.sp, lineHeight = 17.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CarMake.entries.forEach { option ->
                val chosen = option == make
                TextAction(option.label, Modifier.semantics { selected = chosen; role = Role.RadioButton }, filled = chosen) {
                    onChange(if (chosen) null else option)
                }
            }
        }
    }
}
