package io.github.diegofranciscog.chasqui.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.diegofranciscog.chasqui.data.db.ChasquiDatabase
import io.github.diegofranciscog.chasqui.demo.DemoPatient
import io.github.diegofranciscog.chasqui.model.Knowledge
import kotlinx.coroutines.test.runTest
import java.io.File
import java.security.SecureRandom
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SummaryStoreTest {
    private val file: File = File.createTempFile("chasqui", ".db").also { it.delete() }
    private val vault = MemoryVault()
    private var now = 1_798_131_600L

    private class MemoryVault : KeyVault {
        var key: ByteArray? = null

        override suspend fun databaseKey(): ByteArray =
            key ?: ByteArray(KeyVault.KEY_BYTES).also { SecureRandom().nextBytes(it) }.also { key = it }

        override suspend fun destroy() {
            key = null
        }
    }

    private fun driver() = JdbcSqliteDriver("jdbc:sqlite:${file.path}", Properties(), ChasquiDatabase.Schema)

    private suspend fun open(vault: KeyVault = this.vault) = SummaryStore.open(driver(), vault) { now++ }

    @AfterTest
    fun cleanUp() {
        file.delete()
    }

    private suspend fun SummaryStore.fill() {
        save(DemoPatient.person)
        DemoPatient.allergies.forEach { save(it) }
        DemoPatient.medications.forEach { save(it) }
        DemoPatient.conditions.forEach { save(it) }
        DemoPatient.results.forEach { save(it) }
        DemoPatient.immunizations.forEach { save(it) }
    }

    @Test
    fun theSummarySurvivesClosingTheApp() = runTest {
        assertNull(open().summary.value)
        open().fill()
        assertEquals(DemoPatient, open().summary.value)
    }

    @Test
    fun nothingReadableIsLeftInTheFile() = runTest {
        open().fill()
        val raw = file.readBytes().toString(Charsets.ISO_8859_1)
        listOf("Rosa", "Penicilina", "J01C", "Losart", "0900000000", "1958").forEach { assertFalse(it in raw, it) }
        assertTrue("MEDICATION" in raw, "el tipo de fila sí queda visible, y así está documentado")
    }

    @Test
    fun settingsAreKeptAndErased() = runTest {
        val store = open()
        store.save(Settings("https://enlaces.example"))
        assertEquals("https://enlaces.example", open().settings.value.linkServer)
        assertFailsWith<IllegalArgumentException> { store.delete("settings") }
        store.eraseEverything()
        assertNull(store.settings.value.linkServer)
    }

    @Test
    fun editsReplaceAndDeletesRemove() = runTest {
        val store = open().apply { fill() }
        val first = DemoPatient.medications.first()
        store.save(first.copy(active = false))
        store.delete("a2")
        val summary = assertNotNull(store.summary.value)
        assertEquals(4, summary.medications.size)
        assertFalse(summary.medications.single { it.id == first.id }.active)
        assertEquals(listOf("a1"), summary.allergies.map { it.id })
        assertFailsWith<IllegalStateException> { store.save(DemoPatient.conditions.first().copy(id = "a1")) }
        assertFailsWith<IllegalArgumentException> { store.delete("person") }
    }

    @Test
    fun answersDistinguishNoneFromNotAsked() = runTest {
        val store = open()
        store.save(DemoPatient.person)
        assertEquals(Knowledge.NOT_ASKED, store.summary.value?.allergyKnowledge)
        store.save(Answers(noKnownAllergies = true))
        assertEquals(Knowledge.NONE_KNOWN, open().summary.value?.allergyKnowledge)
    }

    @Test
    fun anotherKeyOrASwappedRowDoesNotOpen() = runTest {
        open().fill()
        assertFailsWith<LockedDataException> { open(MemoryVault()) }
        driver().use { it.execute(null, "UPDATE record SET ciphertext = (SELECT ciphertext FROM record WHERE id = 'a2') WHERE id = 'a1'", 0) }
        assertFailsWith<LockedDataException> { open() }
    }

    @Test
    fun theSigningKeyIsStable() = runTest {
        val first = open().deviceKey().publicJwk
        assertEquals(first, open().deviceKey().publicJwk)
    }

    @Test
    fun keepsAShareLogThatCanBeRevoked() = runTest {
        val store = open()
        store.logShare(ShareChannel.QR, ShareDetail("Emergencia", 9))
        val link = store.logShare(ShareChannel.LINK, ShareDetail("Ficha completa", 14, "https://x.example", "secreto"), now + 3600)
        store.markRevoked(link)
        val events = store.shares()
        assertEquals(listOf(ShareChannel.LINK, ShareChannel.QR), events.map { it.channel })
        assertNotNull(events.first().revokedAt)
        assertEquals("secreto", events.first().detail.manageToken)
        assertFalse("secreto" in file.readBytes().toString(Charsets.ISO_8859_1))
    }

    @Test
    fun eraseEverythingLeavesNoRowsAndNoKey() = runTest {
        val store = open().apply { fill() }
        store.logShare(ShareChannel.QR, ShareDetail("Emergencia", 9))
        val key = store.deviceKey().publicJwk
        store.eraseEverything()
        assertNull(vault.key)
        assertNull(store.summary.value)
        assertTrue(store.shares().isEmpty())
        val raw = file.readBytes().toString(Charsets.ISO_8859_1)
        assertEquals(1, Regex("MEDICATION").findAll(raw).count(), "solo queda en la definición de la tabla")
        assertTrue(store.deviceKey().publicJwk != key)
    }
}
