package com.saile.sxtream.core.database

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.saile.sxtream.core.model.Category
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.MediaItem
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.model.Quality
import com.saile.sxtream.core.model.Series
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
private data class MediaExtra(
    val epgChannelId: String = "",
    val quality: Quality = Quality.NONE,
    val archiveDays: Int = 0,
    val year: String = "",
    val rating: Double = 0.0,
    val extension: String = "mp4",
    val plot: String = "",
    val backdropUrl: String = "",
    val directSource: String? = null,
)

/** Resultado de uma sincronização do catálogo; [complete] é falso se foi interrompida no meio. */
data class CatalogDiff(val added: Int, val updated: Int, val removed: Int, val complete: Boolean = true) {
    val hasChanges: Boolean get() = added + updated + removed > 0
}

/** Operações transacionais em lote e busca FTS sem acento sobre o banco local SQLDelight. */
class CatalogStore(
    private val db: SXtreamDatabase,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val q = db.sXtreamQueries
    private val json = Json { ignoreUnknownKeys = true }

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

    fun getCategories(kind: MediaKind): List<Category> =
        q.selectCategoriesByKind(kind.name).executeAsList().map { r ->
            Category(
                id = r.id,
                kind = kind,
                rawName = r.raw_name,
                title = r.title,
                parentId = r.parent_id,
                adult = r.adult != 0L,
            )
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

    /** Grava as categorias só se algo mudou. Devolve se houve mudança. */
    fun syncCategories(kind: MediaKind, categories: List<Category>): Boolean {
        val unique = categories.distinctBy { it.id }
        if (getCategories(kind) == unique) return false
        replaceCategories(kind, unique)
        return true
    }

    /**
     * Deixa o catálogo do tipo igual a [items] gravando só a diferença: o que entrou, saiu ou mudou.
     *
     * Grava em lotes curtos para não segurar o banco (a interface lê favoritos e progresso enquanto isso).
     * [shouldContinue] é consultado dentro de cada transação: se a conta mudar ou o catálogo for apagado no meio,
     * para de gravar. [onComplete] roda na última transação, só se tudo foi gravado.
     */
    fun syncMediaItems(
        kind: MediaKind,
        items: List<MediaItem>,
        shouldContinue: () -> Boolean = { true },
        onComplete: () -> Unit = {},
    ): CatalogDiff {
        val saved = getMediaItems(kind).associateBy { it.key }
        val incoming = items.associateBy { it.key }
        val added = incoming.values.filter { it.key !in saved }
        val removed = saved.keys.filter { it !in incoming }
        val updated = incoming.values.filter { item -> saved[item.key]?.let { it != item } == true }
        val searchChanged = updated.filter { saved.getValue(it.key).searchText != it.searchText }.mapTo(HashSet()) { it.key }

        val ftsRows: Map<String, List<Long>> = if (removed.isEmpty() && searchChanged.isEmpty()) {
            emptyMap()
        } else {
            val stale = removed.toHashSet().apply { addAll(searchChanged) }
            q.selectFtsRowIdsByKind(kind.name).executeAsList()
                .mapNotNull { row -> row.item_key?.takeIf { it in stale }?.let { it to row.row_id } }
                .groupBy({ it.first }, { it.second })
        }

        fun <T> writeInBatches(list: List<T>, write: (T) -> Unit): Boolean = list.chunked(WRITE_BATCH).all { batch ->
            q.transactionWithResult {
                val ok = shouldContinue()
                if (ok) batch.forEach(write)
                ok
            }
        }

        val done = writeInBatches(removed) { key ->
            q.deleteMediaByKey(key)
            ftsRows[key].orEmpty().forEach(q::deleteFtsByRowId)
        } && writeInBatches(updated) { item ->
            updateItem(item)
            if (item.key in searchChanged) {
                ftsRows[item.key].orEmpty().forEach(q::deleteFtsByRowId)
                q.insertFts(item.key, item.kind.name, item.searchText)
            }
        } && writeInBatches(added) { item ->
            insertItem(item)
            q.insertFts(item.key, item.kind.name, item.searchText)
        } && q.transactionWithResult { shouldContinue().also { ok -> if (ok) onComplete() } }
        return CatalogDiff(added = added.size, updated = updated.size, removed = removed.size, complete = done)
    }

    /** Executa [body] em uma transação só: quem estiver lendo vê tudo ou nada. */
    fun <T> atomically(body: () -> T): T = q.transactionWithResult { body() }

    private fun insertItem(item: MediaItem) = q.upsertMediaItem(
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
        extra_json = encodeExtra(item),
    )

    private fun updateItem(item: MediaItem) = q.updateMediaItem(
        raw_name = item.rawName,
        title = item.title,
        category_ids = item.categoryIds.joinToString(","),
        icon_url = item.iconUrl,
        adult = if (item.adult) 1L else 0L,
        added_millis = item.addedMillis,
        num = item.num.toLong(),
        search_text = item.searchText,
        extra_json = encodeExtra(item),
        item_key = item.key,
    )

    private fun encodeExtra(item: MediaItem): String = json.encodeToString(
        when (item) {
            is LiveChannel -> MediaExtra(
                epgChannelId = item.epgChannelId,
                quality = item.quality,
                archiveDays = item.archiveDays,
                directSource = item.directSource,
            )
            is Movie -> MediaExtra(
                year = item.year,
                rating = item.rating,
                extension = item.extension,
                quality = item.quality,
                directSource = item.directSource,
            )
            is Series -> MediaExtra(
                year = item.year,
                rating = item.rating,
                plot = item.plot,
                backdropUrl = item.backdropUrl,
            )
        },
    )

    /** Sem `limit`, devolve o catálogo inteiro do tipo (painéis passam de 50 mil itens). */
    fun getMediaItems(kind: MediaKind, limit: Long = Long.MAX_VALUE, offset: Long = 0L): List<MediaItem> =
        q.selectMediaByKind(kind.name, limit, offset).executeAsList().map(::toMediaItem)

    /** A chave do item é sempre `tipo:id` (ver `XtreamParser`), então a leitura usa a chave primária. */
    fun getMediaItem(kind: MediaKind, id: String): MediaItem? =
        q.selectMediaByKey("${kind.name.lowercase()}:$id").executeAsOneOrNull()?.let(::toMediaItem)

    fun hasMedia(kind: MediaKind): Boolean = q.hasMediaOfKind(kind.name).executeAsOne()

    /** Só os itens de uma categoria: é o que as telas mostram, sem ler o catálogo inteiro. */
    fun getMediaByCategory(
        kind: MediaKind,
        categoryId: String,
        limit: Long = Long.MAX_VALUE,
        newestFirst: Boolean = false,
    ): List<MediaItem> {
        val rows = if (newestFirst) {
            q.selectNewestByCategory(kind.name, categoryId, limit)
        } else {
            q.selectMediaByCategory(kind.name, categoryId, limit)
        }
        return rows.executeAsList().map(::toMediaItem)
    }

    /** Busca FTS4 por prefixo em texto já normalizado sem acentos; [limitPerKind] vale para cada tipo. */
    fun searchItems(normalizedQuery: String, limitPerKind: Long = 100L): List<MediaItem> {
        val terms = normalizedQuery.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (terms.isEmpty()) return emptyList()
        val ftsQuery = terms.joinToString(" ") { "${it.replace("\"", "")}*" }
        return MediaKind.entries.flatMap { kind ->
            q.searchMediaFts(ftsQuery, kind.name, limitPerKind).executeAsList().map(::toMediaItem)
        }
    }

    fun searchTitles(normalizedQuery: String, limit: Long = 100L): List<String> =
        searchItems(normalizedQuery, limit).map { it.title }

    fun clearAll() {
        q.transaction {
            for (kind in MediaKind.entries) {
                q.deleteCategoriesByKind(kind.name)
                q.deleteMediaByKind(kind.name)
                q.deleteFtsByKind(kind.name)
            }
            // EPG e marcas de cache são da conta anterior (ids de canal se repetem entre painéis).
            q.deleteAllEpg()
            q.deleteAllCacheMeta()
        }
    }

    private fun toMediaItem(r: Media_item_entity): MediaItem {
        val cats = r.category_ids.split(',').filter { it.isNotBlank() }
        val extra = runCatching { json.decodeFromString<MediaExtra>(r.extra_json) }.getOrDefault(MediaExtra())
        return when (MediaKind.valueOf(r.kind)) {
            MediaKind.LIVE -> LiveChannel(
                key = r.item_key,
                id = r.id,
                rawName = r.raw_name,
                title = r.title,
                categoryIds = cats,
                iconUrl = r.icon_url,
                adult = r.adult != 0L,
                addedMillis = r.added_millis,
                num = r.num.toInt(),
                searchText = r.search_text,
                epgChannelId = extra.epgChannelId,
                quality = extra.quality,
                archiveDays = extra.archiveDays,
                directSource = extra.directSource,
            )
            MediaKind.VOD -> Movie(
                key = r.item_key,
                id = r.id,
                rawName = r.raw_name,
                title = r.title,
                categoryIds = cats,
                iconUrl = r.icon_url,
                adult = r.adult != 0L,
                addedMillis = r.added_millis,
                num = r.num.toInt(),
                searchText = r.search_text,
                year = extra.year,
                rating = extra.rating,
                extension = extra.extension,
                quality = extra.quality,
                directSource = extra.directSource,
            )
            MediaKind.SERIES -> Series(
                key = r.item_key,
                id = r.id,
                rawName = r.raw_name,
                title = r.title,
                categoryIds = cats,
                iconUrl = r.icon_url,
                adult = r.adult != 0L,
                addedMillis = r.added_millis,
                num = r.num.toInt(),
                searchText = r.search_text,
                year = extra.year,
                rating = extra.rating,
                plot = extra.plot,
                backdropUrl = extra.backdropUrl,
            )
        }
    }

    private companion object {
        const val WRITE_BATCH = 500
    }
}
