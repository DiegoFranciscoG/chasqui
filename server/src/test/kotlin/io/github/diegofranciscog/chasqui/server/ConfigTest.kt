package io.github.diegofranciscog.chasqui.server

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ConfigTest {
    private val complete = mapOf(
        "CHASQUI_DB_URL" to "jdbc:postgresql://db/chasqui",
        "CHASQUI_DB_USER" to "chasqui",
        "CHASQUI_DB_PASSWORD" to "x",
        "CHASQUI_PUBLIC_URL" to "https://enlaces.example/",
        "CHASQUI_VIEWER_ORIGINS" to "https://a.example, https://b.example",
    )

    @Test
    fun readsTheEnvironment() {
        val config = Config.from(complete)
        assertEquals("https://enlaces.example", config.publicUrl)
        assertEquals(listOf("https://a.example", "https://b.example"), config.viewerOrigins)
        assertEquals(8080, config.port)
        assertEquals(false, config.trustProxy)
    }

    @Test
    fun refusesToStartWithoutSecretsOrWithOpenCors() {
        complete.keys.forEach { name -> assertFailsWith<IllegalStateException>(name) { Config.from(complete - name) } }
        assertFailsWith<IllegalStateException> { Config.from(complete + ("CHASQUI_DB_PASSWORD" to " ")) }
        assertFailsWith<IllegalArgumentException> { Config.from(complete + ("CHASQUI_VIEWER_ORIGINS" to "*")) }
    }
}
