package io.github.diegofranciscog.chasqui.data

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import io.github.diegofranciscog.chasqui.card.DeviceKey
import io.github.diegofranciscog.chasqui.data.db.ChasquiDatabase
import io.github.diegofranciscog.chasqui.model.Allergy
import io.github.diegofranciscog.chasqui.model.Condition
import io.github.diegofranciscog.chasqui.model.Immunization
import io.github.diegofranciscog.chasqui.model.LabResult
import io.github.diegofranciscog.chasqui.model.Medication
import io.github.diegofranciscog.chasqui.model.PatientSummary
import io.github.diegofranciscog.chasqui.model.Person
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Respuestas a "¿tienes alergias?", "¿tomas medicinas?" y "¿tienes alguna enfermedad?" cuando es que no. */
@Serializable
data class Answers(
    val noKnownAllergies: Boolean = false,
    val noMedications: Boolean = false,
    val noConditions: Boolean = false,
)

/** Preferencias de la app. Sin [linkServer] solo se comparte con el código QR, que no usa internet. */
@Serializable
data class Settings(val linkServer: String? = null)

enum class ShareChannel { QR, LINK }

@Serializable
data class ShareDetail(
    val note: String,
    val recordsSent: Int,
    val manageUrl: String? = null,
    val manageToken: String? = null,
)

data class ShareEvent(
    val id: String,
    val channel: ShareChannel,
    val createdAt: Long,
    val expiresAt: Long?,
    val revokedAt: Long?,
    val detail: ShareDetail,
)

/** Lista oficial tal como se descargó. */
class SavedCatalog(val content: String, val fetchedAt: Long)

/** Ficha guardada en el teléfono. Todo contenido clínico se cifra antes de tocar SQLite. */
@OptIn(ExperimentalUuidApi::class)
class SummaryStore private constructor(
    private val driver: SqlDriver,
    private val vault: KeyVault,
    private val clock: () -> Long,
) {
    private val database = ChasquiDatabase(driver)
    private val mutex = Mutex()
    private val state = MutableStateFlow<PatientSummary?>(null)
    private val settingsState = MutableStateFlow(Settings())
    private var openCipher: RowCipher? = null

    /** Ficha actual, o null si la persona todavía no escribe su nombre. */
    val summary: StateFlow<PatientSummary?> = state.asStateFlow()

    val settings: StateFlow<Settings> = settingsState.asStateFlow()

    fun newId(): String = Uuid.random().toString()

    suspend fun save(person: Person) = write(Kind.PERSON, PERSON_ID, Person.serializer(), person)

    suspend fun save(answers: Answers) = write(Kind.ANSWERS, ANSWERS_ID, Answers.serializer(), answers)

    suspend fun save(settings: Settings) = write(Kind.SETTINGS, SETTINGS_ID, Settings.serializer(), settings)

    suspend fun save(item: Allergy) = write(Kind.ALLERGY, item.id, Allergy.serializer(), item)

    suspend fun save(item: Medication) = write(Kind.MEDICATION, item.id, Medication.serializer(), item)

    suspend fun save(item: Condition) = write(Kind.CONDITION, item.id, Condition.serializer(), item)

    suspend fun save(item: LabResult) = write(Kind.RESULT, item.id, LabResult.serializer(), item)

    suspend fun save(item: Immunization) = write(Kind.IMMUNIZATION, item.id, Immunization.serializer(), item)

    suspend fun delete(id: String) = mutex.withLock {
        require(id !in FIXED_IDS) { "Los datos de la persona se cambian, no se borran" }
        database.recordQueries.delete(id)
        reload()
    }

    /** Clave de firma de este teléfono; se crea la primera vez que alguien comparte. */
    suspend fun deviceKey(): DeviceKey = mutex.withLock {
        val queries = database.signingKeyQueries
        val row = queries.select().executeAsOneOrNull() ?: run {
            val key = DeviceKey.generate()
            queries.insert(cipher().seal(key.exportPrivate(), SIGNING_CONTEXT), key.exportPublic())
            queries.select().executeAsOne()
        }
        DeviceKey.import(cipher().open(row.private_ciphertext, SIGNING_CONTEXT), row.public_raw)
    }

    suspend fun logShare(channel: ShareChannel, detail: ShareDetail, expiresAt: Long? = null): String = mutex.withLock {
        val id = newId()
        val sealed = cipher().seal(json.encodeToString(ShareDetail.serializer(), detail).encodeToByteArray(), "share:$id")
        database.shareEventQueries.insert(id, channel.name, clock(), expiresAt, sealed)
        id
    }

    suspend fun shares(limit: Long = 50): List<ShareEvent> = mutex.withLock {
        database.shareEventQueries.selectRecent(limit).executeAsList().map {
            val detail = cipher().open(it.ciphertext, "share:${it.id}").decodeToString()
            ShareEvent(
                it.id, ShareChannel.valueOf(it.channel), it.created_at, it.expires_at, it.revoked_at,
                json.decodeFromString(ShareDetail.serializer(), detail),
            )
        }
    }

    suspend fun markRevoked(id: String) = mutex.withLock { database.shareEventQueries.revoke(clock(), id) }

    suspend fun savedCatalog(): SavedCatalog? = mutex.withLock {
        database.officialCatalogQueries.select().executeAsOneOrNull()?.let { SavedCatalog(it.content, it.fetched_at) }
    }

    suspend fun saveCatalog(content: String) = mutex.withLock { database.officialCatalogQueries.save(content, clock()) }

    /** Derecho de eliminación (LOPDP, art. 15): borra las filas, compacta el archivo y destruye la clave. */
    suspend fun eraseEverything() = mutex.withLock {
        database.transaction {
            database.recordQueries.deleteAll()
            database.shareEventQueries.deleteAll()
            database.signingKeyQueries.deleteAll()
        }
        driver.execute(null, "VACUUM", 0)
        vault.destroy()
        openCipher = null
        state.value = null
        settingsState.value = Settings()
    }

    private suspend fun <T> write(kind: Kind, id: String, serializer: KSerializer<T>, value: T) = mutex.withLock {
        val sealed = cipher().seal(json.encodeToString(serializer, value).encodeToByteArray(), context(kind, id))
        database.transaction {
            val existing = database.recordQueries.selectKind(id).executeAsOneOrNull()
            check(existing == null || existing == kind.name) { "El identificador ya pertenece a otro tipo de dato" }
            database.recordQueries.save(id, kind.name, sealed, clock())
        }
        reload()
    }

    private suspend fun reload() {
        val rows = database.recordQueries.selectAll().executeAsList().map { row ->
            val kind = Kind.valueOf(row.kind)
            kind to cipher().open(row.ciphertext, context(kind, row.id)).decodeToString()
        }
        fun <T> all(kind: Kind, serializer: KSerializer<T>): List<T> =
            rows.filter { it.first == kind }.map { json.decodeFromString(serializer, it.second) }

        settingsState.value = all(Kind.SETTINGS, Settings.serializer()).firstOrNull() ?: Settings()
        val answers = all(Kind.ANSWERS, Answers.serializer()).firstOrNull() ?: Answers()
        state.value = all(Kind.PERSON, Person.serializer()).firstOrNull()?.let { person ->
            PatientSummary(
                person = person,
                allergies = all(Kind.ALLERGY, Allergy.serializer()),
                medications = all(Kind.MEDICATION, Medication.serializer()),
                conditions = all(Kind.CONDITION, Condition.serializer()),
                results = all(Kind.RESULT, LabResult.serializer()),
                immunizations = all(Kind.IMMUNIZATION, Immunization.serializer()),
                noKnownAllergies = answers.noKnownAllergies,
                noMedications = answers.noMedications,
                noConditions = answers.noConditions,
            )
        }
    }

    private suspend fun cipher(): RowCipher = openCipher ?: RowCipher.of(vault.databaseKey()).also { openCipher = it }

    private fun context(kind: Kind, id: String) = "record:$kind:$id"

    private enum class Kind { PERSON, ANSWERS, SETTINGS, ALLERGY, MEDICATION, CONDITION, RESULT, IMMUNIZATION }

    companion object {
        private const val PERSON_ID = "person"
        private const val ANSWERS_ID = "answers"
        private const val SETTINGS_ID = "settings"
        private val FIXED_IDS = setOf(PERSON_ID, ANSWERS_ID, SETTINGS_ID)
        private const val SIGNING_CONTEXT = "signing_key:1"
        private val json = Json { ignoreUnknownKeys = true }

        /** Abre la base. [clock] entrega segundos desde 1970. Lanza [LockedDataException] si la clave no corresponde. */
        suspend fun open(driver: SqlDriver, vault: KeyVault, clock: () -> Long): SummaryStore {
            // Pide a SQLite que sobrescriba con ceros lo que borra, en vez de solo marcarlo como libre.
            driver.executeQuery(null, "PRAGMA secure_delete = ON", { QueryResult.Value(Unit) }, 0)
            return SummaryStore(driver, vault, clock).also { store -> store.mutex.withLock { store.reload() } }
        }
    }
}
