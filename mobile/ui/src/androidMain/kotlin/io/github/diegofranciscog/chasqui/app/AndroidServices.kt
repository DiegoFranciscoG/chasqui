package io.github.diegofranciscog.chasqui.app

import android.content.Context
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import io.github.diegofranciscog.chasqui.data.SummaryStore
import io.github.diegofranciscog.chasqui.data.db.ChasquiDatabase
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp

private fun now(): Long = System.currentTimeMillis() / 1000

suspend fun openAndroidStore(context: Context): SummaryStore = SummaryStore.open(
    driver = AndroidSqliteDriver(ChasquiDatabase.Schema, context.applicationContext, "chasqui.db"),
    vault = KeystoreVault(context.applicationContext),
    clock = ::now,
)

fun androidServices(store: SummaryStore, device: Device): Services =
    Services(store, device, HttpClient(OkHttp), ::loadPrescriptionReader, ::now)
