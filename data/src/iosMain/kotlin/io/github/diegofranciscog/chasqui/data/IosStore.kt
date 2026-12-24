package io.github.diegofranciscog.chasqui.data

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import io.github.diegofranciscog.chasqui.data.db.ChasquiDatabase
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import platform.Foundation.NSDate
import platform.Foundation.timeIntervalSince1970

suspend fun openIosStore(): SummaryStore = SummaryStore.open(
    driver = NativeSqliteDriver(ChasquiDatabase.Schema, "chasqui.db"),
    vault = KeychainVault(),
    clock = { NSDate().timeIntervalSince1970.toLong() },
)

fun iosHttpClient(): HttpClient = HttpClient(Darwin)
