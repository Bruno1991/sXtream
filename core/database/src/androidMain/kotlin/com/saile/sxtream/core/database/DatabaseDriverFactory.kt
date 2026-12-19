package com.saile.sxtream.core.database

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver

actual class DatabaseDriverFactory(private val context: Context) {
    actual fun createDriver(): SqlDriver =
        AndroidSqliteDriver(
            schema = SXtreamDatabase.Schema,
            context = context,
            name = "sxtream.db",
            callback = object : AndroidSqliteDriver.Callback(SXtreamDatabase.Schema) {
                // WAL: a tela continua lendo enquanto a atualização do catálogo grava.
                override fun onConfigure(db: SupportSQLiteDatabase) {
                    super.onConfigure(db)
                    db.enableWriteAheadLogging()
                }
            },
        )
}
