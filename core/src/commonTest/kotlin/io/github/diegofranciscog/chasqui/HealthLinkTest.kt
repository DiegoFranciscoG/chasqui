package io.github.diegofranciscog.chasqui

import io.github.diegofranciscog.chasqui.codec.toBase64Url
import io.github.diegofranciscog.chasqui.link.HealthLink
import io.github.diegofranciscog.chasqui.link.HealthLinkException
import io.github.diegofranciscog.chasqui.link.SealedFile
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class HealthLinkTest {
    private val url = "https://enlaces.example/m/" + "a".repeat(43)

    private fun link(json: String) = HealthLink.PREFIX + json.encodeToByteArray().toBase64Url()

    @Test
    fun linkRoundTripsAloneAndBehindAViewer() {
        val link = HealthLink(url, HealthLink.newKey(), 1_798_200_000, passcodeRequired = true, label = "Ficha de Rosa")
        assertEquals(link, HealthLink.parse(link.toUri()))
        assertEquals(link, HealthLink.parse("https://visor.example/#" + link.toUri()))
    }

    @Test
    fun readsTheExamplePayloadOfTheSpecification() {
        val example = "shlink:/eyJ1cmwiOiJodHRwczovL2Voci5leGFtcGxlLm9yZy9xci9ZOXh3VWRkdFF0Ny1jWmExTEpKd1lKdmpvRFhFY21uR1VLQkNzRkFGIiw" +
            "iZmxhZyI6IkxQIiwia2V5IjoicnhUZ1lsT2FLSlBGdGNFZDBxY2NlTjh3RVU0cDk0U3FBd0lXUWU2dVg3USIsImxhYmVsIjoiRGVtbyBTSEwgZm9yIF" +
            "NNQVJUIn0"
        val link = HealthLink.parse(example)
        assertTrue(link.passcodeRequired)
        assertEquals("Demo SHL for SMART", link.label)
    }

    @Test
    fun rejectsUnsafeOrUnsupportedLinks() {
        val key = ByteArray(32).toBase64Url()
        listOf(
            "https://ejemplo.com",
            "shlink:/???",
            link("[]"),
            link("""{"url":"http://enlaces.example/m/x","key":"$key"}"""),
            link("""{"url":"javascript:alert(1)","key":"$key"}"""),
            link("""{"url":"$url","key":"$key","v":2}"""),
            link("""{"url":"$url","key":"$key","flag":"U"}"""),
            link("""{"url":"$url","key":"AAAA"}"""),
            link("""{"url":"$url${"x".repeat(100)}","key":"$key"}"""),
        ).forEach { assertFailsWith<HealthLinkException>(it) { HealthLink.parse(it) } }
    }

    @Test
    fun neverPrintsTheKey() {
        val link = HealthLink(url, HealthLink.newKey())
        assertFalse(link.key.toBase64Url() in link.toString())
        assertFalse(url in link.toString())
    }

    @Test
    fun sealedFileOpensOnlyWithItsKey() = runTest {
        val key = HealthLink.newKey()
        val sealed = SealedFile.seal("""{"resourceType":"Bundle"}""", key)
        assertEquals("""{"resourceType":"Bundle"}""", SealedFile.open(sealed, key))
        assertNotEquals(sealed, SealedFile.seal("""{"resourceType":"Bundle"}""", key), "cada cifrado usa un vector nuevo")
        assertFailsWith<HealthLinkException> { SealedFile.open(sealed, HealthLink.newKey()) }

        val parts = sealed.split('.').toMutableList()
        parts[3] = (if (parts[3].first() == 'A') "B" else "A") + parts[3].drop(1)
        assertFailsWith<HealthLinkException> { SealedFile.open(parts.joinToString("."), key) }
        listOf("", "a.b.c", "a..b.c.d").forEach { assertFailsWith<HealthLinkException>(it) { SealedFile.open(it, key) } }
    }
}
