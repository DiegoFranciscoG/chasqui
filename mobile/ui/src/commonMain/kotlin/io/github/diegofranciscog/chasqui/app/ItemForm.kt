package io.github.diegofranciscog.chasqui.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.diegofranciscog.chasqui.catalog.Catalog
import io.github.diegofranciscog.chasqui.catalog.foldAccents
import io.github.diegofranciscog.chasqui.model.Allergy
import io.github.diegofranciscog.chasqui.model.Concept
import io.github.diegofranciscog.chasqui.model.Condition
import io.github.diegofranciscog.chasqui.model.Immunization
import io.github.diegofranciscog.chasqui.model.LabResult
import io.github.diegofranciscog.chasqui.model.Medication
import io.github.diegofranciscog.chasqui.model.PartialDate
import io.github.diegofranciscog.chasqui.model.PatientSummary
import io.github.diegofranciscog.chasqui.model.Severity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Lo que comparten los cinco formularios: guardar, borrar y volver. */
private class FormActions(val scope: CoroutineScope, val services: Services, val onBack: () -> Unit) {
    val store get() = services.store

    fun save(block: suspend () -> Unit) {
        scope.launch {
            block()
            onBack()
        }
    }
}

@Composable
fun ItemForm(screen: Screen.ItemForm, summary: PatientSummary, services: Services, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val actions = remember { FormActions(scope, services, onBack) }
    when (screen.category) {
        Category.ALLERGIES -> AllergyForm(summary.allergies.firstOrNull { it.id == screen.id }, actions)
        Category.MEDICATIONS -> MedicationForm(summary.medications.firstOrNull { it.id == screen.id }, actions)
        Category.CONDITIONS -> ConditionForm(summary.conditions.firstOrNull { it.id == screen.id }, actions)
        Category.RESULTS -> ResultForm(summary.results.firstOrNull { it.id == screen.id }, actions)
        Category.IMMUNIZATIONS -> ImmunizationForm(summary.immunizations.firstOrNull { it.id == screen.id }, actions)
    }
}

@Composable
private fun AllergyForm(item: Allergy?, actions: FormActions) {
    val picker = remember { ConceptPicker(item?.substance) { query -> matching(Catalog.allergens.map { it.concept }, query) } }
    var severity by remember { mutableStateOf(item?.severity ?: Severity.UNKNOWN) }
    var reaction by remember { mutableStateOf(item?.reaction.orEmpty()) }
    FormPage(Category.ALLERGIES, item?.id, actions, valid = { picker.isValid }, onSave = {
        val id = item?.id ?: actions.store.newId()
        actions.store.save(Allergy(id, picker.concept(), severity, reaction.clean()))
    }) { checked ->
        ConceptField("¿A qué tienes alergia?", picker, checked, "Escribe a qué tienes alergia")
        Choice(
            "¿Qué tan fuerte es?",
            listOf(Severity.SEVERE to "Grave", Severity.MILD to "Leve", Severity.UNKNOWN to "No sé"),
            severity, { severity = it },
        )
        Field("¿Qué te pasa?", reaction, { reaction = it.short() }, help = "Por ejemplo: ronchas, hinchazón, falta de aire")
    }
}

@Composable
private fun MedicationForm(item: Medication?, actions: FormActions) {
    val picker = remember { ConceptPicker(item?.medicine) { query -> Catalog.searchMedicines(query).map { it.toConcept() } } }
    var strength by remember { mutableStateOf(item?.strength.orEmpty()) }
    var dosage by remember { mutableStateOf(item?.dosage.orEmpty()) }
    var since by remember { mutableStateOf(item?.since?.iso.orEmpty()) }
    var active by remember { mutableStateOf(item?.active ?: true) }
    FormPage(Category.MEDICATIONS, item?.id, actions, valid = { picker.isValid && since.isOptionalDate() }, onSave = {
        val id = item?.id ?: actions.store.newId()
        actions.store.save(
            Medication(id, picker.concept(), strength.clean(), dosage.clean(), PartialDate.orNull(since), active),
        )
    }) { checked ->
        ConceptField(
            "Nombre de la medicina",
            picker,
            checked,
            "Escribe el nombre de la medicina",
            help = "El genérico, si lo sabes: está en letra pequeña en la caja",
            detail = Catalog::presentationOf,
        )
        val known = Catalog.medicines.firstOrNull { it.atc == picker.code }?.strengths.orEmpty()
        if (known.isNotEmpty() && known.size <= 6) {
            Choice("Presentación", known.map { it to it }, strength, { strength = it }, perRow = 3)
        }
        Field("Cantidad", strength, { strength = it.short() }, help = "Por ejemplo: 50 mg", sentence = false)
        Field("Cómo la tomas", dosage, { dosage = it.short() }, help = "Por ejemplo: 1 tableta cada mañana")
        DateField("Desde cuándo", since, { since = it }, checked && !since.isOptionalDate(), optional = true)
        Choice("¿La tomas ahora?", listOf(true to "Sí", false to "Ya no"), active, { active = it })
    }
}

@Composable
private fun ConditionForm(item: Condition?, actions: FormActions) {
    val picker = remember { ConceptPicker(item?.problem) { query -> Catalog.searchConditions(query) } }
    var since by remember { mutableStateOf(item?.since?.iso.orEmpty()) }
    var active by remember { mutableStateOf(item?.active ?: true) }
    FormPage(Category.CONDITIONS, item?.id, actions, valid = { picker.isValid && since.isOptionalDate() }, onSave = {
        val id = item?.id ?: actions.store.newId()
        actions.store.save(Condition(id, picker.concept(), PartialDate.orNull(since), active))
    }) { checked ->
        ConceptField("Enfermedad o problema", picker, checked, "Escribe el nombre del problema de salud")
        DateField("Desde cuándo", since, { since = it }, checked && !since.isOptionalDate(), optional = true)
        Choice("¿Lo tienes ahora?", listOf(true to "Sí", false to "Ya no"), active, { active = it })
    }
}

@Composable
private fun ResultForm(item: LabResult?, actions: FormActions) {
    val picker = remember { ConceptPicker(item?.test) { query -> matching(Catalog.labs.map { it.concept }, query) } }
    var value by remember { mutableStateOf(item?.value.orEmpty()) }
    var unit by remember { mutableStateOf(item?.unit.orEmpty()) }
    var takenOn by remember { mutableStateOf(item?.takenOn?.iso.orEmpty()) }
    fun validDate() = PartialDate.isValid(takenOn)
    FormPage(Category.RESULTS, item?.id, actions, valid = { picker.isValid && value.isNotBlank() && validDate() }, onSave = {
        val id = item?.id ?: actions.store.newId()
        actions.store.save(LabResult(id, picker.concept(), value.trim(), unit.clean(), PartialDate(takenOn)))
    }) { checked ->
        ConceptField("Examen", picker, checked, "Escribe el nombre del examen") { concept ->
            Catalog.labs.firstOrNull { it.concept == concept }?.unit?.let { unit = it }
        }
        Field(
            "Resultado", value, { value = it.short() }, error = "Escribe el resultado".takeIf { checked && value.isBlank() },
            help = "Cópialo tal como está en la hoja", sentence = false,
        )
        Field("Unidad", unit, { unit = it.short() }, help = "Por ejemplo: mg/dL", sentence = false)
        DateField("Fecha del examen", takenOn, { takenOn = it }, checked && !validDate())
    }
}

@Composable
private fun ImmunizationForm(item: Immunization?, actions: FormActions) {
    val picker = remember { ConceptPicker(item?.vaccine) { query -> matching(Catalog.vaccines, query) } }
    var givenOn by remember { mutableStateOf(item?.givenOn?.iso.orEmpty()) }
    var dose by remember { mutableStateOf(item?.dose?.toString().orEmpty()) }
    fun validDate() = PartialDate.isValid(givenOn)
    FormPage(Category.IMMUNIZATIONS, item?.id, actions, valid = { picker.isValid && validDate() }, onSave = {
        val id = item?.id ?: actions.store.newId()
        actions.store.save(Immunization(id, picker.concept(), PartialDate(givenOn), dose.toIntOrNull()?.takeIf { it > 0 }))
    }) { checked ->
        ConceptField("Vacuna", picker, checked, "Escribe el nombre de la vacuna")
        DateField("Fecha en que te la pusieron", givenOn, { givenOn = it }, checked && !validDate())
        Field("Número de dosis", dose, { dose = it.filter(Char::isDigit).take(2) }, help = "Si la hoja lo dice", keyboard = KeyboardType.Number)
    }
}

@Composable
private fun FormPage(
    category: Category,
    id: String?,
    actions: FormActions,
    valid: () -> Boolean,
    onSave: suspend () -> Unit,
    content: @Composable (checked: Boolean) -> Unit,
) {
    var checked by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    Page(
        if (id == null) category.add else category.change,
        actions.onBack,
        footer = {
            PrimaryButton("Guardar", {
                checked = true
                if (valid()) actions.save(onSave)
            })
            if (id != null) SecondaryButton("Borrar", { deleting = true }, danger = true)
        },
    ) { content(checked) }
    if (deleting && id != null) {
        ConfirmDialog(
            title = "¿Borrar este dato?",
            text = "Se borra de tu ficha. Los códigos que ya mostraste no cambian.",
            confirm = "Borrar",
            onConfirm = { actions.save { actions.store.delete(id) } },
            onDismiss = { deleting = false },
        )
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val palette = LocalPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextAction(confirm, onConfirm, color = palette.alert) },
        dismissButton = { TextAction("Cancelar", onDismiss) },
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
    )
}

/** Texto libre con sugerencias del catálogo. Si la persona no elige ninguna, se guarda lo que escribió, sin código. */
class ConceptPicker(initial: Concept?, private val search: (String) -> List<Concept>) {
    private var chosen by mutableStateOf(initial)
    var text by mutableStateOf(initial?.text.orEmpty())
        private set

    val code: String? get() = chosen?.code
    val isValid: Boolean get() = text.isNotBlank()
    val suggestions: List<Concept> get() = if (chosen != null || text.length < 2) emptyList() else search(text).take(5)

    fun type(value: String) {
        text = value.take(Concept.MAX_TEXT)
        if (chosen?.text != text) chosen = null
    }

    fun choose(concept: Concept) {
        chosen = concept
        text = concept.text
    }

    /** Un nombre escrito igual que en el catálogo cuenta como elegido, aunque no toque la sugerencia. */
    fun concept(): Concept = chosen
        ?: search(text).firstOrNull { it.text.foldAccents() == text.foldAccents() }
        ?: Concept(text.trim())
}

@Composable
private fun ConceptField(
    label: String,
    picker: ConceptPicker,
    checked: Boolean,
    missing: String,
    help: String? = null,
    detail: (Concept) -> String? = { null },
    onChoose: (Concept) -> Unit = {},
) {
    Field(label, picker.text, picker::type, help = help, error = missing.takeIf { checked && !picker.isValid })
    val suggestions = picker.suggestions
    if (suggestions.isNotEmpty()) {
        Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            for (concept in suggestions) {
                Column(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .clickable(role = Role.Button) {
                            picker.choose(concept)
                            onChoose(concept)
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text(concept.text, style = MaterialTheme.typography.bodyLarge)
                    detail(concept)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                }
                Rule()
            }
        }
    }
}

private fun matching(items: List<Concept>, query: String): List<Concept> =
    items.filter { query.foldAccents() in it.text.foldAccents() }

private fun String.clean(): String? = trim().ifEmpty { null }

private fun String.short(): String = take(Concept.MAX_TEXT)

private fun String.isOptionalDate(): Boolean = isBlank() || PartialDate.isValid(this)
