package io.github.diegofranciscog.chasqui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/** Alto mínimo cómodo para dedos con poca precisión. */
private val Touch = 52.dp
private val Corner = RectangleShape

@Composable
fun Page(title: String, onBack: () -> Unit, footer: (@Composable ColumnScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val palette = LocalPalette.current
    Column(Modifier.fillMaxSize().background(palette.paper)) {
        TextButton(onBack, Modifier.padding(start = 8.dp, top = 4.dp).heightIn(min = Touch)) {
            Text("Volver", style = MaterialTheme.typography.labelLarge, color = palette.soft)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        ) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(18.dp))
            content()
            Spacer(Modifier.height(32.dp))
        }
        if (footer != null) Footer(footer)
    }
}

@Composable
fun Footer(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Rule()
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

@Composable
fun Rule(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(LocalPalette.current.line))
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, onYellow: Boolean = false) {
    val palette = LocalPalette.current
    Button(
        onClick,
        modifier.fillMaxWidth().heightIn(min = Touch),
        enabled = enabled,
        shape = Corner,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (onYellow) Black else palette.ink,
            contentColor = if (onYellow) Yellow else palette.paper,
            disabledContainerColor = palette.panel,
            disabledContentColor = palette.soft,
        ),
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, danger: Boolean = false, onYellow: Boolean = false) {
    val palette = LocalPalette.current
    val color = if (onYellow) Black else if (danger) palette.alert else palette.ink
    Box(
        modifier.fillMaxWidth().heightIn(min = Touch).clip(Corner).border(2.dp, color, Corner)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, color = color) }
}

@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = LocalPalette.current.ink) {
    TextButton(onClick, modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 0.dp)) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

/** Aviso que un lector de pantalla anuncia en cuanto aparece. */
@Composable
fun Notice(text: String, modifier: Modifier = Modifier, alert: Boolean = false, title: String? = null) {
    val palette = LocalPalette.current
    Column(
        modifier.fillMaxWidth().clip(Corner).background(if (alert) Crimson else palette.panel)
            .padding(horizontal = 16.dp, vertical = 13.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        val color = if (alert) Color.White else palette.ink
        if (title != null) Text(title, style = MaterialTheme.typography.titleLarge, color = color)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}

@Composable
fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    help: String? = null,
    error: String? = null,
    keyboard: KeyboardType = KeyboardType.Text,
    sentence: Boolean = true,
) {
    Column(modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        OutlinedTextField(
            value,
            onChange,
            Modifier.fillMaxWidth(),
            label = { Text(label) },
            textStyle = MaterialTheme.typography.bodyLarge,
            isError = error != null,
            singleLine = true,
            shape = Corner,
            keyboardOptions = KeyboardOptions(
                capitalization = if (sentence) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
                keyboardType = keyboard,
                imeAction = ImeAction.Next,
            ),
        )
        val note = error ?: help
        if (note != null) {
            Text(
                note,
                Modifier.padding(start = 2.dp, top = 5.dp),
                style = MaterialTheme.typography.bodySmall,
                color = if (error != null) LocalPalette.current.alert else LocalPalette.current.soft,
            )
        }
    }
}

/** Una sola respuesta entre pocas. Todas quedan a la vista, sin menús que abrir. */
@Composable
fun <T> Choice(label: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, perRow: Int = options.size) {
    val palette = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(bottom = 18.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = palette.soft)
        for (row in options.chunked(perRow)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((value, text) in row) {
                    val on = value == selected
                    Box(
                        Modifier.weight(1f).heightIn(min = Touch).clip(Corner)
                            .background(if (on) palette.ink else Color.Transparent)
                            .border(2.dp, palette.ink, Corner)
                            .selectable(on, role = Role.RadioButton) { onSelect(value) }
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text, style = MaterialTheme.typography.labelLarge, color = if (on) palette.paper else palette.ink)
                    }
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun Check(text: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, detail: String? = null) {
    val palette = LocalPalette.current
    Row(
        modifier.fillMaxWidth().heightIn(min = Touch).toggleable(checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked,
            onCheckedChange = null,
            colors = CheckboxDefaults.colors(
                checkedColor = palette.ink, uncheckedColor = palette.soft, checkmarkColor = palette.paper,
            ),
        )
        Spacer(Modifier.width(14.dp))
        Column {
            Text(text, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = palette.soft)
        }
    }
}
