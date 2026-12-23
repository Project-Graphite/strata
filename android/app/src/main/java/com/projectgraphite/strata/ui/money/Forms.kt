package com.projectgraphite.strata.ui.money

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.Money
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.Choice
import com.projectgraphite.strata.ui.design.ChoiceSheet
import com.projectgraphite.strata.ui.design.Choosable
import com.projectgraphite.strata.ui.design.DateSheet
import com.projectgraphite.strata.ui.design.Field
import com.projectgraphite.strata.ui.design.Tone
import java.time.LocalDate
import java.util.Currency
import java.util.Locale

@Composable
fun AmountField(label: String, minor: Long?, currency: String, modifier: Modifier = Modifier, onChange: (Long?) -> Unit) {
    var text by remember(currency) { mutableStateOf(minor?.let { Money.editable(it, currency) }.orEmpty()) }
    Field(text, {
        text = it
        onChange(Money.typed(it, currency))
    }, "$label in $currency", modifier, keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal))
}

@Composable
fun <T> ChoiceField(label: String, choices: List<Choice<T>>, selected: T, modifier: Modifier = Modifier, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val chosen = choices.find { it.value == selected }
    Choosable(label, chosen?.label ?: "Choose", { open = true }, modifier, chosen?.dot)
    if (open) ChoiceSheet(label, choices, selected, { open = false }, onPick)
}

@Composable
fun CurrencyField(selected: String, modifier: Modifier = Modifier, onPick: (String) -> Unit) {
    val used = data(Resources.accounts).orEmpty().map { it.currency }
    val codes = remember(used) { (listOf(selected) + used + listOf("EGP", "USD", "EUR", "GBP", "SAR", "AED") + Currency.getAvailableCurrencies().map { it.currencyCode }.sorted()).distinct() }
    ChoiceField("Currency", codes.map { Choice(it, it, runCatching { Currency.getInstance(it).getDisplayName(Locale.ENGLISH) }.getOrNull()) }, selected, modifier, onPick)
}

@Composable
fun AccountField(label: String, selected: String?, modifier: Modifier = Modifier, onPick: (String?) -> Unit) = ChoiceField(
    label,
    listOf(Choice<String?>(null, "Not set")) + data(Resources.accounts).orEmpty().filter { it.archivedAt == null || it.id == selected }.map { Choice(it.id, it.name, it.currency, dot = Tone.of(it.colour)) },
    selected,
    modifier,
    onPick,
)

@Composable
fun DateField(label: String, day: LocalDate?, modifier: Modifier = Modifier, onPick: (LocalDate) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Choosable(label, day?.let(Days::label) ?: "Not set", { open = true }, modifier)
    if (open) DateSheet(label, day, { open = false }, onPick = onPick)
}

val colours = listOf("gray", "red", "orange", "yellow", "green", "teal", "blue", "purple", "pink", "brown")

@Composable
fun ColourField(selected: String?, onPick: (String) -> Unit) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    colours.forEach { name ->
        Box(
            Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(Tone.of(name))
                .border(3.dp, if (name == selected) Tone.ink else Color.Transparent, CircleShape)
                .clickable(role = Role.RadioButton) { onPick(name) }
                .semantics {
                    contentDescription = name
                    this.selected = name == selected
                },
        )
    }
}
