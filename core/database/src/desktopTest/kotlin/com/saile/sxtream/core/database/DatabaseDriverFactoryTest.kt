package com.saile.sxtream.core.database

import com.saile.sxtream.core.model.Category
import com.saile.sxtream.core.model.MediaKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class DatabaseDriverFactoryTest {
    private val dir: File = Files.createTempDirectory("sxtream-db").toFile()
    private val dbPath = File(dir, "sxtream.db").absolutePath

    @AfterTest
    fun cleanup() {
        dir.deleteRecursively()
    }

    private fun openStore(): Pair<CatalogStore, app.cash.sqldelight.db.SqlDriver> {
        val driver = DatabaseDriverFactory(dbPath).createDriver()
        return CatalogStore(createDatabase(driver)) to driver
    }

    @Test
    fun `reabrir o banco em arquivo mantém os dados e não recria as tabelas`() = runTest {
        val (first, driver1) = openStore()
        first.replaceCategories(
            MediaKind.LIVE,
            listOf(Category(id = "1", kind = MediaKind.LIVE, rawName = "Notícias", title = "Notícias")),
        )
        driver1.close()

        val (second, driver2) = openStore()
        assertEquals(1, second.observeCategories(MediaKind.LIVE).first().size)
        driver2.close()
    }

    @Test
    fun `banco criado pela versão antiga sem user_version abre sem erro`() = runTest {
        // A 1.0.x criava as tabelas sem gravar PRAGMA user_version.
        val legacy = app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver("jdbc:sqlite:$dbPath")
        SXtreamDatabase.Schema.create(legacy)
        legacy.close()

        val (store, driver) = openStore()
        assertEquals(0, store.observeCategories(MediaKind.LIVE).first().size)
        driver.close()

        val (again, driver2) = openStore()
        assertEquals(0, again.observeCategories(MediaKind.LIVE).first().size)
        driver2.close()
    }
}
