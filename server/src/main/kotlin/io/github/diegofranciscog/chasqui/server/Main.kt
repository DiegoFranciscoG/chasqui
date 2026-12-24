package io.github.diegofranciscog.chasqui.server

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.ktor.server.application.log
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.flywaydb.core.Flyway
import javax.sql.DataSource
import kotlin.time.Duration.Companion.minutes

private val PURGE_EVERY = 10.minutes

fun main() {
    val config = Config.from(System.getenv())
    val source = HikariDataSource(
        HikariConfig().apply {
            jdbcUrl = config.databaseUrl
            username = config.databaseUser
            password = config.databasePassword
            maximumPoolSize = 5
        },
    )
    migrate(source)
    val repository = LinkRepository(source)
    embeddedServer(CIO, port = config.port) {
        chasqui(LinkService(repository, config.publicUrl), config.viewerOrigins, config.trustProxy, repository::ping)
        launch(Dispatchers.IO) {
            while (true) {
                runCatching(repository::deleteExpired)
                    .onSuccess { if (it > 0) log.info("Enlaces vencidos borrados: $it") }
                    .onFailure { log.warn("No se pudieron borrar los enlaces vencidos", it) }
                delay(PURGE_EVERY)
            }
        }
    }.start(wait = true)
}

internal fun migrate(source: DataSource) {
    Flyway.configure().dataSource(source).load().migrate()
}
