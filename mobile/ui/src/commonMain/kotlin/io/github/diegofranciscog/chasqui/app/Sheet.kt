package io.github.diegofranciscog.chasqui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.diegofranciscog.chasqui.catalog.Catalog
import io.github.diegofranciscog.chasqui.catalog.SafetyReport
import io.github.diegofranciscog.chasqui.data.Answers
import io.github.diegofranciscog.chasqui.data.SummaryStore
import io.github.diegofranciscog.chasqui.model.Knowledge
import io.github.diegofranciscog.chasqui.model.PatientSummary
import io.github.diegofranciscog.chasqui.model.Severity
import io.github.diegofranciscog.chasqui.safety.MedicationSafety
import kotlinx.coroutines.launch

private val Gutter = 20.dp

/** Ancho que ocupa la cuerda a la izquierda de cada dato. */
private val CordSpace = 40.dp

@Composable
fun Sheet(summary: PatientSummary, services: Services, navigator: Navigator) {
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val alerts = remember(summary) { MedicationSafety.check(summary) }
    val official by services.catalogs.official.collectAsState()
    val reports = remember(summary, official) { recentReports(summary, localDate(services.now()).year) }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), list) {
            item(key = "person") {
                Header(summary, services, navigator) { category ->
                    scope.launch { list.animateScrollToItem(sectionIndex(summary, category, alerts.isNotEmpty())) }
                }
            }
            if (alerts.isNotEmpty()) {
                item(key = "alerts") {
                    Notice(
                        alerts.joinToString("\n") { it.sentence() } + "\nPregunta a tu médico antes de cambiar algo.",
                        alert = true,
                        title = "Ojo con tus medicinas",
                    )
                }
            }
            for (category in Category.entries) {
                section(category, summary, reports, navigator) { scope.launch { services.store.sayNone(summary, category) } }
            }
            item(key = "end") { Spacer(Modifier.height(28.dp)) }
        }
        Column(Modifier.navigationBarsPadding()) {
            Footer {
                PrimaryButton("Mostrar mi código", { navigator.open(Screen.Share) })
                SecondaryButton("Leer una receta", { navigator.open(Screen.Prescription) })
            }
        }
    }
}

@Composable
private fun Header(summary: PatientSummary, services: Services, navigator: Navigator, onOpen: (Category) -> Unit) {
    val person = summary.person
    val today = remember { localDate(services.now()) }
    Column(Modifier.fillMaxWidth().background(Yellow).statusBarsPadding()) {
        Column(Modifier.padding(horizontal = Gutter)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.End)) {
                TextAction("Mis datos", { navigator.open(Screen.PersonForm) }, color = Black)
                TextAction("Ajustes", { navigator.open(Screen.Settings) }, color = Black)
            }
            Text(person.fullName, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge, color = Black)
            Spacer(Modifier.height(8.dp))
            Text(
                listOfNotNull(plural(person.ageOn(today), "año", "años"), person.bloodType?.let { "sangre $it" }).joinToString(", "),
                style = MaterialTheme.typography.titleMedium,
                color = Black,
            )
            person.emergencyContact?.let {
                Text("En emergencia, llamar a ${it.name}: ${it.phone}", style = MaterialTheme.typography.bodyMedium, color = Black)
            }
        }
        Quipu(summary, onOpen, Modifier.padding(top = 16.dp, bottom = 10.dp))
    }
}

/** Reporte de ARCSA para cada medicina que la persona toma ahora. */
private fun recentReports(summary: PatientSummary, year: Int): Map<String, SafetyReport> =
    summary.medications.filter { it.active }.mapNotNull { medication ->
        Catalog.recentReport(medication.medicine, year)?.let { medication.id to it }
    }.toMap()

private fun LazyListScope.section(
    category: Category,
    summary: PatientSummary,
    reports: Map<String, SafetyReport>,
    navigator: Navigator,
    onNone: () -> Unit,
) {
    val lines = category.lines(summary)
    val knowledge = category.knowledge(summary)
    item(key = category.name) { SectionTitle(category) { navigator.open(Screen.ItemForm(category)) } }
    if (lines.isEmpty()) {
        item(key = "${category.name}-empty") { EmptySection(category, knowledge, onNone) }
    }
    lines.forEach { line ->
        item(key = line.id) {
            Column {
                EntryRow(category, line) { navigator.open(Screen.ItemForm(category, line.id)) }
                reports[line.id]?.let { ReportNote(category, it) }
            }
        }
    }
}

@Composable
private fun SectionTitle(category: Category, onAdd: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Gutter)
            .cord(LocalLook.current.wool.getValue(category), Tie.START)
            .padding(top = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            category.title,
            Modifier.weight(1f).padding(start = CordSpace).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            color = palette.cords.getValue(category),
        )
        TextAction("Agregar", onAdd)
    }
}

@Composable
private fun EntryRow(category: Category, line: Line, onOpen: () -> Unit) {
    val palette = LocalPalette.current
    Column(
        Modifier.fillMaxWidth()
            .clickable(onClickLabel = category.change, onClick = onOpen)
            .padding(horizontal = Gutter)
            .cord(LocalLook.current.wool.getValue(category), if (line.past) Tie.NONE else Tie.ENTRY)
            .padding(start = CordSpace, top = 8.dp, bottom = 12.dp)
            .heightIn(min = 34.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(line.title, style = MaterialTheme.typography.titleMedium, color = if (line.past) palette.soft else palette.ink)
        if (line.detail != null) Text(line.detail, style = MaterialTheme.typography.bodyMedium, color = palette.soft)
    }
}

@Composable
private fun ReportNote(category: Category, report: SafetyReport) {
    val palette = LocalPalette.current
    val browser = LocalUriHandler.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Gutter)
            .cord(LocalLook.current.wool.getValue(category), Tie.NONE)
            .padding(start = CordSpace),
    ) {
        Text(
            "ARCSA publicó ${report.date.spokenWhen()} un reporte de seguridad: ${report.title}. " +
                "No dejes la medicina por tu cuenta, pregúntale a tu médico.",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.alert,
        )
        TextAction("Leer el reporte", { browser.openUri(report.url) })
    }
}

@Composable
private fun EmptySection(category: Category, knowledge: Knowledge, onNone: () -> Unit) {
    val palette = LocalPalette.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Gutter)
            .cord(LocalLook.current.wool.getValue(category), Tie.NONE)
            .padding(start = CordSpace, bottom = 10.dp),
    ) {
        val none = category.noneAnswer
        when {
            none == null -> Text("Todavía no anotas nada.", style = MaterialTheme.typography.bodyMedium, color = palette.soft)
            knowledge == Knowledge.NONE_KNOWN -> Text(none.stated, style = MaterialTheme.typography.bodyLarge)
            else -> {
                Text(
                    "Sin respuesta. Quien te atienda no sabrá si tienes o no.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.soft,
                )
                TextAction(none.action, onNone, Modifier.padding(start = 0.dp))
            }
        }
    }
}

class NoneAnswer(val action: String, val stated: String)

val Category.noneAnswer: NoneAnswer?
    get() = when (this) {
        Category.ALLERGIES -> NoneAnswer("No tengo alergias", "No tiene alergias conocidas.")
        Category.MEDICATIONS -> NoneAnswer("No tomo medicinas", "No toma medicinas.")
        Category.CONDITIONS -> NoneAnswer("No tengo enfermedades", "No tiene problemas de salud conocidos.")
        else -> null
    }

private fun Category.knowledge(summary: PatientSummary): Knowledge = when (this) {
    Category.ALLERGIES -> summary.allergyKnowledge
    Category.MEDICATIONS -> summary.medicationKnowledge
    Category.CONDITIONS -> summary.conditionKnowledge
    else -> Knowledge.NOT_ASKED
}

fun Category.lines(summary: PatientSummary): List<Line> = when (this) {
    // Las graves van primero.
    Category.ALLERGIES -> summary.allergies.sortedByDescending { it.severity == Severity.SEVERE }.map { it.line() }
    Category.MEDICATIONS -> summary.medications.map { it.line() }.sortedBy { it.past }
    Category.CONDITIONS -> summary.conditions.map { it.line() }.sortedBy { it.past }
    Category.RESULTS -> summary.results.sortedByDescending { it.takenOn }.map { it.line() }
    Category.IMMUNIZATIONS -> summary.immunizations.sortedByDescending { it.givenOn }.map { it.line() }
}

/** Posición del título de una parte dentro de la lista: persona, avisos y luego cada parte con sus datos. */
private fun sectionIndex(summary: PatientSummary, category: Category, hasAlerts: Boolean): Int {
    val before = Category.entries.takeWhile { it != category }.sumOf { 1 + it.count(summary).coerceAtLeast(1) }
    return 1 + (if (hasAlerts) 1 else 0) + before
}

private suspend fun SummaryStore.sayNone(summary: PatientSummary, category: Category) = save(
    Answers(
        noKnownAllergies = summary.noKnownAllergies || category == Category.ALLERGIES,
        noMedications = summary.noMedications || category == Category.MEDICATIONS,
        noConditions = summary.noConditions || category == Category.CONDITIONS,
    ),
)
