package io.github.diegofranciscog.chasqui.app

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.diegofranciscog.chasqui.model.EmergencyContact
import io.github.diegofranciscog.chasqui.model.PartialDate
import io.github.diegofranciscog.chasqui.model.Person
import io.github.diegofranciscog.chasqui.model.Sex
import kotlinx.coroutines.launch

@Composable
fun PersonForm(person: Person?, services: Services, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var given by remember { mutableStateOf(person?.givenName.orEmpty()) }
    var family by remember { mutableStateOf(person?.familyName.orEmpty()) }
    var birth by remember { mutableStateOf(person?.birthDate?.iso.orEmpty()) }
    var sex by remember { mutableStateOf(person?.sex ?: Sex.UNKNOWN) }
    var blood by remember { mutableStateOf(person?.bloodType) }
    var contact by remember { mutableStateOf(person?.emergencyContact?.name.orEmpty()) }
    var phone by remember { mutableStateOf(person?.emergencyContact?.phone.orEmpty()) }
    var checked by remember { mutableStateOf(false) }

    val birthDate = PartialDate.orNull(birth)
    val valid = given.isNotBlank() && family.isNotBlank() && birthDate != null && (contact.isBlank() == phone.isBlank())

    Page(
        if (person == null) "Empecemos por ti" else "Mis datos",
        onBack,
        footer = {
            PrimaryButton("Guardar", {
                checked = true
                if (valid) {
                    val saved = Person(
                        given.trim(), family.trim(), checkNotNull(birthDate), sex, blood,
                        if (contact.isBlank()) null else EmergencyContact(contact.trim(), phone.trim()),
                    )
                    scope.launch {
                        services.store.save(saved)
                        onBack()
                    }
                }
            })
        },
    ) {
        Field("Nombres", given, { given = it }, error = "Escribe tus nombres".takeIf { checked && given.isBlank() })
        Field("Apellidos", family, { family = it }, error = "Escribe tus apellidos".takeIf { checked && family.isBlank() })
        DateField("Fecha de nacimiento", birth, { birth = it }, showError = checked && birthDate == null)
        Choice(
            "Sexo",
            listOf(Sex.FEMALE to "Mujer", Sex.MALE to "Hombre", Sex.OTHER to "Otro", Sex.UNKNOWN to "No decir"),
            sex, { sex = it }, perRow = 2,
        )
        Choice(
            "Tipo de sangre",
            Person.BLOOD_TYPES.map { it to it } + (null to "No sé"),
            blood, { blood = it }, perRow = 3,
        )
        Text("A quién llamar en una emergencia", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        val halfContact = checked && contact.isBlank() != phone.isBlank()
        Field("Nombre", contact, { contact = it }, error = "Falta el nombre".takeIf { halfContact && contact.isBlank() })
        Field(
            "Teléfono", phone, { phone = it },
            error = "Falta el teléfono".takeIf { halfContact && phone.isBlank() }, keyboard = KeyboardType.Phone,
        )
    }
}

@Composable
fun DateField(label: String, value: String, onChange: (String) -> Unit, showError: Boolean, optional: Boolean = false) {
    Field(
        label,
        value,
        // Guiones automáticos: con el teclado numérico basta escribir 19580721.
        { onChange(dashed(it)) },
        help = if (optional) "Puedes dejarlo vacío o poner solo el año: 2019" else "Año, mes y día: 1958-07-21. Si no recuerdas, solo el año.",
        error = "Escribe la fecha como 1958-07-21, 1958-07 o 1958".takeIf { showError },
        keyboard = KeyboardType.Number,
        sentence = false,
    )
}

internal fun dashed(text: String): String {
    val digits = text.filter { it.isDigit() }.take(8)
    return listOf(digits.take(4), digits.drop(4).take(2), digits.drop(6)).filter { it.isNotEmpty() }.joinToString("-")
}
