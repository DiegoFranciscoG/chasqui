package io.github.diegofranciscog.chasqui.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.diegofranciscog.chasqui.catalog.Catalog
import io.github.diegofranciscog.chasqui.data.db.ChasquiDatabase
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CatalogUpdaterTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also { ChasquiDatabase.Schema.create(it) }
    private val vault = object : KeyVault {
        override suspend fun databaseKey() = ByteArray(KeyVault.KEY_BYTES) { 7 }
        override suspend fun destroy() = Unit
    }
    private var now = 1_798_131_600L
    private var requests = 0
    private var answer: () -> Pair<HttpStatusCode, String> = { HttpStatusCode.OK to published("Bupropion", "2026-12-24") }

    private val http = HttpClient(
        MockEngine {
            requests++
            val (status, body) = answer()
            respond(body, status)
        },
    )

    private fun published(name: String, day: String) = """
        {"version":1,"checkedOn":"$day","medicines":{"source":{"name":"Cuadro","url":"https://www.conasa.gob.ec/c.pdf"},
        "readOn":"$day","items":[{"atc":"N06AX12","name":"$name"}]}}
    """

    /** Cada llamada equivale a abrir la app otra vez con la misma base. */
    private suspend fun open() = CatalogUpdater(SummaryStore.open(driver, vault) { now }, http, { now }).also {
        Catalog.reset()
        it.start()
    }

    @AfterTest
    fun backToTheListInsideTheApp() = Catalog.reset()

    @Test
    fun theFirstOpeningDownloadsTheOfficialList() = runTest {
        val updater = open()
        assertEquals("2026-12-24", updater.official.value?.checkedOn?.iso)
        assertEquals("Bupropion", Catalog.searchMedicines("bupropi").single().name)
    }

    @Test
    fun theSameDayItIsReadFromThePhone() = runTest {
        open()
        now += 3600
        val updater = open()
        assertEquals(1, requests)
        assertEquals("2026-12-24", updater.official.value?.checkedOn?.iso)
        assertEquals("Bupropion", Catalog.searchMedicines("bupropi").single().name)
    }

    @Test
    fun theNextDayItDownloadsAgain() = runTest {
        open()
        now += 24 * 3600
        answer = { HttpStatusCode.OK to published("Bupropion nuevo", "2026-12-25") }
        assertEquals("2026-12-25", open().official.value?.checkedOn?.iso)
        assertEquals("Bupropion nuevo", Catalog.searchMedicines("bupropi").single().name)
    }

    @Test
    fun withoutSignalTheLastListKeepsWorking() = runTest {
        open()
        now += 24 * 3600
        answer = { throw IOException("sin red") }
        val updater = open()
        assertEquals("2026-12-24", updater.official.value?.checkedOn?.iso)
        assertFalse(updater.refresh())
    }

    @Test
    fun aDamagedAnswerNeverReplacesAGoodList() = runTest {
        open()
        now += 24 * 3600
        answer = { HttpStatusCode.OK to "<html>mantenimiento</html>" }
        assertFalse(open().refresh())
        answer = { HttpStatusCode.NotFound to published("Otra", "2026-12-26") }
        assertFalse(open().refresh())
        assertEquals("Bupropion", Catalog.searchMedicines("bupropi").single().name)
    }

    @Test
    fun withoutSignalOnTheFirstDayTheBuiltInListIsUsed() = runTest {
        answer = { throw IOException("sin red") }
        assertNull(open().official.value)
        assertTrue(Catalog.medicines.isNotEmpty())
    }
}
