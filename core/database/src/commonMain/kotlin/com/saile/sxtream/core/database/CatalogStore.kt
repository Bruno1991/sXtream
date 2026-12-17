package com.saile.sxtream.core.database

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.saile.sxtream.core.model.Category
import com.saile.sxtream.core.model.MediaItem
import com.saile.sxtream.core.model.MediaKind
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Operações transacionais em lote e busca FTS sem acento sobre o banco local SQLDelight. */
class CatalogStore(
    private val db: SXtreamDatabase,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val q = db.sXtreamQueries

    fun replaceCategories(kind: MediaKind, categories: List<Category>) {
        q.transaction {
            q.deleteCategoriesByKind(kind.name)
            for (c in categories) {
                q.upsertCategory(
                    id = c.id,
                    kind = c.kind.name,
                    raw_name = c.rawName,
                    title = c.title,
                    parent_id = c.parentId,
                    adult = if (c.adult) 1L else 0L,
                )
            }
        }
    }

    fun observeCategories(kind: MediaKind): Flow<List<Category>> =
        q.selectCategoriesByKind(kind.name).asFlow().mapToList(io).map { rows ->
            rows.map { r ->
                Category(
                    id = r.id,
                    kind = kind,
                    rawName = r.raw_name,
                    title = r.title,
                    parentId = r.parent_id,
                    adult = r.adult != 0L,
                )
            }
        }

    fun replaceMediaItems(kind: MediaKind, items: List<MediaItem>) {
        q.transaction {
            q.deleteMediaByKind(kind.name)
            q.deleteFtsByKind(kind.name)
            for (item in items) {
                q.upsertMediaItem(
                    item_key = item.key,
                    id = item.id,
                    kind = item.kind.name,
                    raw_name = item.rawName,
                    title = item.title,
                    category_ids = item.categoryIds.joinToString(","),
                    icon_url = item.iconUrl,
                    adult = if (item.adult) 1L else 0L,
                    added_millis = item.addedMillis,
                    num = item.num.toLong(),
                    search_text = item.searchText,
                    extra_json = "{}",
                )
                q.insertFts(item.key, item.kind.name, item.searchText)
            }
        }
    }

    /** Busca FTS4 por prefixo em texto já normalizado sem acentos. */
    fun searchTitles(normalizedQuery: String, limit: Long = 100L): List<String> {
        val terms = normalizedQuery.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (terms.isEmpty()) return emptyList()
        val ftsQuery = terms.joinToString(" ") { "${it.replace("\"", "")}*" }
        return q.searchMediaFts(ftsQuery, limit).executeAsList().map { it.title }
    }
}
