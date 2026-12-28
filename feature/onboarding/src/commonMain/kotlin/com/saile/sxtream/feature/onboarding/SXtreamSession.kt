package com.saile.sxtream.feature.onboarding

import com.saile.sxtream.core.common.AppClock
import com.saile.sxtream.core.common.AppError
import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.common.SystemAppClock
import com.saile.sxtream.core.database.CatalogStore
import com.saile.sxtream.core.database.UserDataStore
import com.saile.sxtream.core.epg.GuideKeys
import com.saile.sxtream.core.epg.GuideSource
import com.saile.sxtream.core.epg.epgNowNext
import com.saile.sxtream.core.model.Account
import com.saile.sxtream.core.model.AccountInfo
import com.saile.sxtream.core.model.AvatarId
import com.saile.sxtream.core.model.Category
import com.saile.sxtream.core.model.DisplayPrefs
import com.saile.sxtream.core.model.EpgEntry
import com.saile.sxtream.core.model.EpgNowNext
import com.saile.sxtream.core.model.Episode
import com.saile.sxtream.core.model.EpisodeRef
import com.saile.sxtream.core.model.Favorite
import com.saile.sxtream.core.model.FavoriteRemoval
import com.saile.sxtream.core.model.LiveChannel
import com.saile.sxtream.core.model.LiveFormat
import com.saile.sxtream.core.model.LiveMaxQuality
import com.saile.sxtream.core.model.MediaItem
import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.core.model.MovieDetails
import com.saile.sxtream.core.model.PlaybackProgress
import com.saile.sxtream.core.model.Profile
import com.saile.sxtream.core.model.Series
import com.saile.sxtream.core.model.SeriesDetails
import com.saile.sxtream.core.model.SortOrder
import com.saile.sxtream.core.model.episodeKey
import com.saile.sxtream.core.parental.ParentalConfig
import com.saile.sxtream.core.parental.ParentalPolicy
import com.saile.sxtream.core.player.PlayRequest
import com.saile.sxtream.core.security.PinHasher
import com.saile.sxtream.core.security.PinLockout
import com.saile.sxtream.core.security.SecretVault
import com.saile.sxtream.core.xtream.DezPilaApiClient
import com.saile.sxtream.core.xtream.DezPilaConfig
import com.saile.sxtream.core.xtream.XtreamClient
import com.saile.sxtream.core.xtream.exactTitle
import com.saile.sxtream.core.xtream.groupLiveChannels
import com.saile.sxtream.core.xtream.mergeLiveCategories
import com.saile.sxtream.core.xtream.naturalCompare
import com.saile.sxtream.core.xtream.searchKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/** Catálogo de um tipo já filtrado para o perfil ativo, com a versão em que foi lido. */
data class CatalogSnapshot(
    val categories: List<Category>,
    val items: List<MediaItem>,
    val version: Long,
)

/** Ver [SXtreamSession.viewKey]. */
data class CatalogViewKey(
    val versions: List<Long>,
    val account: Account?,
    val profile: Profile,
    val parental: ParentalConfig,
    val unlocked: Boolean,
    val sortOrder: SortOrder,
    /** Qualidade e internet escolhidas: decidem qual transmissão cada cartão de canal toca. */
    val liveLimit: Pair<LiveMaxQuality, Int>,
) {
    /** Falso se o que estava na tela era de outro perfil, conta ou bloqueio e não pode continuar visível. */
    fun sameViewer(other: CatalogViewKey): Boolean =
        account == other.account && profile == other.profile && parental == other.parental && unlocked == other.unlocked
}

/**
 * Sessão central offline-first do sXtream.
 * - Credenciais ficam exclusivamente no `SecretVault`.
 * - Catálogo, perfis, favoritos, progresso e EPG ficam no SQLDelight.
 * - Sem dependência de Compose ou Android UI.
 */
class SXtreamSession(
    private val vault: SecretVault,
    val catalog: CatalogStore,
    val userData: UserDataStore,
    val client: XtreamClient,
    val clock: AppClock = SystemAppClock(),
    /** Rede, parse e banco fora da thread da interface (TV box fraca trava com 50 mil itens). */
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /** Se a conferência automática pode usar a rede agora (no Android, só rede não tarifada). */
    private val allowBackgroundRefresh: () -> Boolean = { true },
    val dezPilaClient: DezPilaApiClient = DezPilaApiClient(),
    guideSource: GuideSource = GuideSource(),
) {
    private val background = CoroutineScope(SupervisorJob() + io)
    private val backgroundMutex = Mutex()
    private val pinMutex = Mutex()
    private val refreshMutexes = MediaKind.entries.associateWith { Mutex() }
    private val refreshing: MutableSet<MediaKind> = ConcurrentHashMap.newKeySet()

    /** Última tentativa automática por tipo: painel fora do ar não recebe uma nova a cada tela aberta. */
    private val lastAttempts = ConcurrentHashMap<MediaKind, Long>()

    /** Tipos que o painel respondeu não ter (conta sem séries, por exemplo). */
    private val emptyKinds: MutableSet<MediaKind> = ConcurrentHashMap.newKeySet()

    /** Muda quando o catálogo é apagado: uma gravação que começou antes disso para no próximo lote. */
    private val catalogGeneration = AtomicInteger()

    /** Categorias buscadas avulsas enquanto a primeira importação não termina. */
    private val previews = ConcurrentHashMap<String, List<MediaItem>>()

    private val infos = object : LinkedHashMap<String, Any>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Any>?) = size > MAX_INFOS
    }

    /** Quando a consulta automática da conta foi tentada pela última vez neste processo. */
    private val accountInfoAttempt = AtomicLong(NEVER)

    private val _catalogVersions = MutableStateFlow<Map<MediaKind, Long>>(emptyMap())

    /** Sobe a versão do tipo sempre que o catálogo salvo muda; as telas abertas se atualizam por aqui. */
    val catalogVersions: StateFlow<Map<MediaKind, Long>> = _catalogVersions.asStateFlow()

    private val json = Json { ignoreUnknownKeys = true }
    val parentalPolicy = ParentalPolicy(clock)
    val pinLockout = PinLockout(clock, vault)

    private val accountScopes = AccountScopes(vault)
    private val _account = MutableStateFlow<Account?>(loadAccount()?.also(::useDataOf))
    val account: StateFlow<Account?> = _account.asStateFlow()

    private val _accountInfo = MutableStateFlow<AccountInfo?>(null)
    val accountInfo: StateFlow<AccountInfo?> = _accountInfo.asStateFlow()

    private val _profiles = MutableStateFlow(userData.getProfiles())
    val profiles: StateFlow<List<Profile>> = _profiles.asStateFlow()

    private val _activeProfile = MutableStateFlow(resolveInitialProfile())
    val activeProfile: StateFlow<Profile> = _activeProfile.asStateFlow()

    private val _prefs = MutableStateFlow(loadPrefs())
    val prefs: StateFlow<DisplayPrefs> = _prefs.asStateFlow()

    private val _parental = MutableStateFlow(loadParental())
    val parental: StateFlow<ParentalConfig> = _parental.asStateFlow()

    val guide = LiveGuide(guideSource, userData, catalog, client, clock) { _account.value }
    private val guideAttempt = AtomicLong(NEVER)
    private val backup = FavoritesBackup(userData, catalog, clock)

    private fun loadAccount(): Account? =
        vault.get(KEY_ACCOUNT)?.let { runCatching { json.decodeFromString<Account>(it) }.getOrNull() }

    /** Favoritos e progresso passam a ser os desta conta. */
    private fun useDataOf(account: Account) {
        userData.accountScope = accountScopes.scopeFor(account)
    }

    private fun loadPrefs(): DisplayPrefs =
        vault.get(KEY_PREFS)?.let { runCatching { json.decodeFromString<DisplayPrefs>(it) }.getOrNull() } ?: DisplayPrefs()

    private fun loadParental(): ParentalConfig =
        vault.get(KEY_PARENTAL)?.let {
            val parts = it.split('\u001F')
            if (parts.size >= 6) {
                ParentalConfig(
                    enabled = parts[0] == "1",
                    pinHash = parts[1].ifBlank { null },
                    lockAdult = parts[2] == "1",
                    protectSettings = parts[3] == "1",
                    hideLocked = parts[4] == "1",
                    unlockMinutes = parts[5].toIntOrNull() ?: 10,
                    lockedCategoryKeys = parts.getOrNull(6)?.split(',')?.filter { k -> k.isNotBlank() }?.toSet().orEmpty(),
                )
            } else {
                null
            }
        } ?: ParentalConfig()

    private fun resolveInitialProfile(): Profile {
        val savedId = vault.get(KEY_ACTIVE_PROFILE) ?: Profile.MAIN_ID
        val list = _profiles.value
        return list.firstOrNull { it.id == savedId } ?: list.firstOrNull() ?: Profile.MAIN
    }

    suspend fun saveAccount(account: Account): AppResult<AccountInfo> {
        val result = client.login(account)
        if (result is AppResult.Ok) {
            val changed = _account.value?.server != account.server || _account.value?.username != account.username
            vault.put(KEY_ACCOUNT, json.encodeToString(account))
            useDataOf(account)
            _account.value = account
            _accountInfo.value = result.value
            if (changed) {
                clearCatalog()
            }
        }
        return result
    }

    /** ID estável por aparelho (formato MAC) usado pelo painel DezPila/CRD Hub. */
    fun deviceId(): String {
        vault.get(KEY_DEVICE_ID)?.takeIf { it.isNotBlank() }?.let { return it }
        val hex = UUID.randomUUID().toString().replace("-", "").take(12).uppercase()
        val mac = hex.chunked(2).joinToString(":")
        vault.put(KEY_DEVICE_ID, mac)
        return mac
    }

    /** Autentica via CPF/CNPJ na API do DezPila (CRD Hub) e configura automaticamente o servidor Xtream + DNS reservas. */
    suspend fun loginWithCpf(
        cpf: String,
        deviceName: String = "sXtream",
        os: String = "android",
        appVersion: String = "1.1.0",
    ): AppResult<AccountInfo> = withContext(io) {
        val credsRes = dezPilaClient.loginByCpf(
            cpfInput = cpf,
            deviceName = deviceName,
            deviceId = deviceId(),
            appVersion = appVersion,
            os = os,
        )
        when (credsRes) {
            is AppResult.Err -> credsRes
            is AppResult.Ok -> {
                val creds = credsRes.value
                if (creds.authUrl.isNotBlank()) {
                    vault.put(KEY_DEZPILA_AUTH_URL, creds.authUrl)
                }
                val primary = creds.servers.firstOrNull() ?: DezPilaConfig.DEFAULT_FALLBACK_SERVER
                val backups = creds.servers.drop(1)
                val account = Account(
                    server = primary,
                    username = creds.username,
                    password = creds.password,
                    backupServers = backups,
                    panelCode = creds.code,
                )
                saveAccount(account)
            }
        }
    }

    /** Obtém o endpoint de login por QR Code (salvo ou consultado no painel DezPila). */
    suspend fun resolveDezPilaAuthUrl(
        code: String = dezPilaClient.config.fixedCode,
        deviceName: String = "sXtream",
        os: String = "android",
        appVersion: String = "1.1.0",
    ): String = withContext(io) {
        vault.get(KEY_DEZPILA_AUTH_URL)?.takeIf { it.isNotBlank() }?.let { return@withContext it }
        val cfg = dezPilaClient.fetchConfig(
            code = code,
            deviceId = deviceId(),
            os = os,
            model = deviceName,
            appVersion = appVersion,
        )
        val url = (cfg as? AppResult.Ok)?.value?.authUrl?.takeIf { it.isNotBlank() }
            ?: dezPilaClient.config.authUrl
        if (url.isNotBlank()) vault.put(KEY_DEZPILA_AUTH_URL, url)
        url
    }

    /** Conclui o login após aprovação do QR Code no celular, resolvendo DNS principal e reserva no painel. */
    suspend fun loginWithQrCredentials(
        username: String,
        password: String,
        code: String = dezPilaClient.config.fixedCode,
        deviceName: String = "sXtream",
        os: String = "android",
        appVersion: String = "1.1.0",
    ): AppResult<AccountInfo> = withContext(io) {
        val cfg = dezPilaClient.fetchConfig(
            code = code,
            deviceId = deviceId(),
            os = os,
            model = deviceName,
            appVersion = appVersion,
        )
        val servers = when (cfg) {
            is AppResult.Ok -> cfg.value.orderedServers(dezPilaClient.config.fallbackServer)
            is AppResult.Err -> listOf(dezPilaClient.config.fallbackServer)
        }
        val account = Account(
            server = servers.first(),
            username = username.trim(),
            password = password,
            backupServers = servers.drop(1),
            panelCode = code,
        )
        saveAccount(account)
    }

    suspend fun refreshAccountInfo(): AppResult<AccountInfo> {
        val acc = _account.value ?: return AppResult.Err(AppError.Auth("Nenhuma conta configurada."))
        val res = client.login(acc)
        if (res is AppResult.Ok && _account.value == acc) _accountInfo.value = res.value
        return res
    }

    /** Vencimento, conexões e formatos aceitos (o player depende deles): uma consulta pequena ao abrir o app. */
    private fun loadAccountInfoOnce() {
        if (_accountInfo.value != null || _account.value == null) return
        val now = clock.monotonicMillis()
        val last = accountInfoAttempt.get()
        if (last != NEVER && now - last < RETRY_PAUSE_MS) return
        if (accountInfoAttempt.compareAndSet(last, now)) background.launch { refreshAccountInfo() }
    }

    suspend fun logout() {
        vault.remove(KEY_ACCOUNT)
        _account.value = null
        _accountInfo.value = null
        accountInfoAttempt.set(NEVER)
        clearCatalog()
    }

    /** Apaga o catálogo salvo e avisa as telas, que voltam a importar. */
    suspend fun clearCatalog() = withContext(io) {
        catalogGeneration.incrementAndGet()
        catalog.clearAll()
        previews.clear()
        synchronized(infos) { infos.clear() }
        lastAttempts.clear()
        guideAttempt.set(NEVER)
        emptyKinds.clear()
        _catalogVersions.update { versions -> MediaKind.entries.associateWith { (versions[it] ?: 0L) + 1L } }
    }

    /** Altera as preferências sem perder uma mudança feita ao mesmo tempo em outra thread. */
    @Synchronized
    fun updatePrefs(transform: (DisplayPrefs) -> DisplayPrefs): DisplayPrefs {
        val updated = transform(_prefs.value)
        if (updated != _prefs.value) {
            _prefs.value = updated
            vault.put(KEY_PREFS, json.encodeToString(updated))
        }
        return updated
    }

    fun saveParental(config: ParentalConfig) {
        _parental.value = config
        val serialized = listOf(
            if (config.enabled) "1" else "0",
            config.pinHash.orEmpty(),
            if (config.lockAdult) "1" else "0",
            if (config.protectSettings) "1" else "0",
            if (config.hideLocked) "1" else "0",
            config.unlockMinutes.toString(),
            config.lockedCategoryKeys.joinToString(","),
        ).joinToString("\u001F")
        vault.put(KEY_PARENTAL, serialized)
    }

    suspend fun setPin(pin: String): String? {
        val err = PinHasher.validatePin(pin)
        if (err != null) return err
        val hash = withContext(Dispatchers.Default) { PinHasher.hash(pin) }
        saveParental(_parental.value.copy(enabled = true, pinHash = hash))
        parentalPolicy.lockNow()
        return null
    }

    /** Configuração e troca de perfil protegidas: verdadeiro enquanto houver PIN e ele não tiver sido digitado. */
    fun needsPin(): Boolean = _parental.value.pinHash != null && !parentalPolicy.isTemporarilyUnlocked()

    /** PBKDF2 leva mais de um segundo em TV box: roda fora da thread da interface, uma tentativa por vez. */
    suspend fun verifyPin(pin: String): AppResult<Boolean> = pinMutex.withLock {
        withContext(Dispatchers.Default) { checkPin(pin) }
    }

    private fun checkPin(pin: String): AppResult<Boolean> {
        val wait = pinLockout.remainingWaitMillis()
        if (wait > 0L) {
            return AppResult.Err(AppError.Validation("Muitas tentativas. Aguarde ${(wait + 999) / 1000} s."))
        }
        val hash = _parental.value.pinHash ?: return AppResult.Ok(true)
        return if (PinHasher.verify(pin, hash)) {
            pinLockout.recordSuccess()
            parentalPolicy.unlock(_parental.value.unlockMinutes)
            AppResult.Ok(true)
        } else {
            val nextWait = pinLockout.recordFailure()
            val msg = if (nextWait > 0L) "PIN incorreto. Aguarde ${nextWait / 1000} s." else "PIN incorreto."
            AppResult.Err(AppError.Auth(msg))
        }
    }

    // ---------- Perfis ----------

    fun reloadProfiles() {
        val list = userData.getProfiles()
        _profiles.value = list
        val currentId = _activeProfile.value.id
        _activeProfile.value = list.firstOrNull { it.id == currentId } ?: list.firstOrNull() ?: Profile.MAIN
    }

    fun selectProfile(profileId: String) {
        val target = _profiles.value.firstOrNull { it.id == profileId } ?: return
        _activeProfile.value = target
        vault.put(KEY_ACTIVE_PROFILE, target.id)
    }

    fun createProfile(name: String, avatar: AvatarId, kids: Boolean): AppResult<Profile> {
        if (_profiles.value.size >= Profile.MAX_PROFILES) {
            return AppResult.Err(AppError.Validation("Limite de ${Profile.MAX_PROFILES} perfis atingido."))
        }
        val profile = Profile(
            id = "p_${UUID.randomUUID().toString().take(8)}",
            name = name.trim().ifEmpty { "Perfil ${_profiles.value.size + 1}" },
            avatar = avatar,
            kids = kids,
            sortOrder = _profiles.value.size,
        )
        userData.upsertProfile(profile)
        _profiles.value = userData.getProfiles()
        return AppResult.Ok(profile)
    }

    fun updateProfile(profile: Profile) {
        userData.upsertProfile(profile)
        _profiles.value = userData.getProfiles()
        if (_activeProfile.value.id == profile.id) _activeProfile.value = profile
    }

    fun deleteProfile(profileId: String) {
        if (profileId == Profile.MAIN_ID) return
        userData.deleteProfile(profileId)
        _profiles.value = userData.getProfiles()
        if (_activeProfile.value.id == profileId) selectProfile(Profile.MAIN_ID)
    }

    // ---------- Catálogo permanente com atualização silenciosa ----------

    /**
     * Categorias do tipo, prontas para a tela pedir só os itens que vai mostrar com [categoryItems].
     * Com catálogo salvo não espera a rede. Sem nada salvo, busca só as categorias e importa o resto por trás.
     */
    suspend fun openCatalog(kind: MediaKind, forceRefresh: Boolean = false): AppResult<List<Category>> = withContext(io) {
        loadAccountInfoOnce()
        val hasItems = catalog.hasMedia(kind)
        if (forceRefresh) {
            val res = refreshCatalog(kind, skipIfRecent = false)
            if (res is AppResult.Err && !hasItems) return@withContext res
        } else {
            val acc = _account.value
            if (!hasItems && acc != null && kind !in emptyKinds && catalog.getCategories(kind).isEmpty()) {
                when (val res = client.categories(acc, kind)) {
                    is AppResult.Err -> return@withContext res
                    is AppResult.Ok -> if (_account.value == acc) {
                        if (res.value.isEmpty()) emptyKinds.add(kind) else catalog.syncCategories(kind, res.value)
                    }
                }
            }
            refreshInBackground(kind)
        }
        val savedCats = catalog.getCategories(kind)
        val visibleCats = if (kind == MediaKind.LIVE) mergeLiveCategories(savedCats, emptyList()).first else savedCats
        AppResult.Ok(filterCategories(visibleCats))
    }

    /** Itens de uma categoria, já filtrados para o perfil. Na primeira importação, busca a categoria avulsa. */
    suspend fun categoryItems(
        kind: MediaKind,
        categoryId: String,
        limit: Int = Int.MAX_VALUE,
        newestFirst: Boolean = false,
    ): List<MediaItem> = withContext(io) {
        // Várias transmissões viram um cartão: o limite de canais só vale depois de juntá-las.
        val readLimit = if (kind == MediaKind.LIVE) Long.MAX_VALUE else limit.toLong()
        val saved = catalog.getMediaByCategory(kind, categoryId, readLimit, newestFirst)
        val items = if (saved.isEmpty() && catalogAgeMillis(kind) == null) {
            val preview = categoryPreview(kind, categoryId)
            val ordered = if (newestFirst) preview.sortedByDescending { it.addedMillis } else preview
            if (kind == MediaKind.LIVE) ordered else ordered.take(limit)
        } else {
            saved
        }
        val visible = filterAndSortItems(items, if (newestFirst) SortOrder.PANEL else _prefs.value.sortOrder)
        if (kind == MediaKind.LIVE) liveCards(visible).take(limit) else visible
    }

    /** Um cartão por canal, com a transmissão que cabe no limite de qualidade e de internet. */
    private fun liveCards(items: List<MediaItem>): List<LiveChannel> = _prefs.value.let { prefs ->
        groupLiveChannels(items.filterIsInstance<LiveChannel>(), prefs.liveMaxQuality, prefs.liveBandwidthMbps)
    }

    private suspend fun categoryPreview(kind: MediaKind, categoryId: String): List<MediaItem> {
        val acc = _account.value ?: return emptyList()
        val key = previewPrefix(kind) + categoryId
        previews[key]?.let { return it }
        val adultIds = catalog.getCategories(kind).filter { it.adult }.map { it.id }.toSet()
        val res = client.items(acc, kind, categoryId, adultIds)
        if (res !is AppResult.Ok || _account.value != acc) return emptyList()
        return res.value.distinctBy { it.key }.also { previews[key] = it }
    }

    /**
     * Lê apenas uma fatia paginada do banco para a visão "Todos" de filmes/séries sem carregar
     * dezenas de milhares de itens em memória.
     */
    suspend fun catalogPage(
        kind: MediaKind,
        limit: Int,
        offset: Int,
    ): Pair<List<MediaItem>, Boolean> = withContext(io) {
        val raw = catalog.getMediaItems(kind, limit = (limit + 1).toLong(), offset = offset.toLong())
        val hasMore = raw.size > limit
        val page = filterAndSortItems(raw.take(limit), _prefs.value.sortOrder)
        page to hasMore
    }

    /** Catálogo inteiro de um tipo. Use só para listas pequenas (canais); filmes passam de 20 mil itens. */
    suspend fun loadCatalog(kind: MediaKind, forceRefresh: Boolean = false): AppResult<CatalogSnapshot> = withContext(io) {
        loadAccountInfoOnce()
        val hasItems = catalog.hasMedia(kind)
        if (forceRefresh || !hasItems) {
            val res = refreshCatalog(kind, skipIfRecent = !forceRefresh)
            if (res is AppResult.Err && !hasItems && _account.value != null) return@withContext res
        } else {
            refreshInBackground(kind)
        }
        // Versão lida antes dos dados: se mudar no meio, a tela recarrega em vez de perder a mudança.
        val version = _catalogVersions.value[kind] ?: 0L
        val rawCats = catalog.getCategories(kind)
        val rawItems = catalog.getMediaItems(kind)
        val (cats, items) = if (kind == MediaKind.LIVE) mergeLiveCategories(rawCats, rawItems) else (rawCats to rawItems)
        if (kind == MediaKind.LIVE) refreshGuideInBackground()
        val visible = filterAndSortItems(items)
        AppResult.Ok(
            CatalogSnapshot(
                categories = filterCategories(cats),
                items = if (kind == MediaKind.LIVE) liveCards(visible) else visible,
                version = version,
            ),
        )
    }

    /** Tudo que decide o conteúdo de uma tela de catálogo: se não mudou, a tela não precisa recarregar. */
    fun viewKey(vararg kinds: MediaKind): CatalogViewKey = CatalogViewKey(
        versions = kinds.map { _catalogVersions.value[it] ?: 0L },
        account = _account.value,
        profile = _activeProfile.value,
        parental = _parental.value,
        unlocked = parentalPolicy.isTemporarilyUnlocked(),
        sortOrder = _prefs.value.sortOrder,
        liveLimit = _prefs.value.liveMaxQuality to _prefs.value.liveBandwidthMbps,
    )

    fun lastCategory(kind: MediaKind): String? = _prefs.value.lastCategories[kind.name]

    fun rememberCategory(kind: MediaKind, categoryId: String) {
        updatePrefs { it.copy(lastCategories = it.lastCategories + (kind.name to categoryId)) }
    }

    // ---------- Detalhes (em memória: reabrir um título é instantâneo) ----------

    suspend fun movieInfo(movieId: String): AppResult<MovieDetails> = cachedInfo("vod:$movieId") { client.movieInfo(it, movieId) }

    suspend fun seriesInfo(seriesId: String): AppResult<SeriesDetails> = cachedInfo("series:$seriesId") { client.seriesInfo(it, seriesId) }

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> cachedInfo(key: String, fetch: suspend (Account) -> AppResult<T>): AppResult<T> {
        synchronized(infos) { infos[key] }?.let { return AppResult.Ok(it as T) }
        val acc = _account.value ?: return AppResult.Err(AppError.Auth("Nenhuma conta configurada."))
        return withContext(io) { fetch(acc) }.also { res ->
            if (res is AppResult.Ok && _account.value == acc) synchronized(infos) { infos[key] = res.value }
        }
    }

    private fun catalogAgeMillis(kind: MediaKind): Long? =
        userData.getCacheUpdatedAt(cacheKey(kind))?.let { clock.nowEpochMillis() - it }

    private fun refreshInBackground(kind: MediaKind) {
        val age = catalogAgeMillis(kind)
        if (age != null && age < CATALOG_CHECK_MS) return
        // Sem marca de atualização, a primeira carga foi interrompida: completa em qualquer rede.
        if (age != null && !allowBackgroundRefresh()) return
        val now = clock.monotonicMillis()
        if (lastAttempts[kind]?.let { now - it < RETRY_PAUSE_MS } == true) return
        if (!refreshing.add(kind)) return
        lastAttempts[kind] = now
        background.launch {
            // Um tipo por vez: a lista inteira em memória pesa em TV box.
            backgroundMutex.withLock {
                try {
                    // Enquanto esperava a vez, o aparelho pode ter saído do Wi-Fi.
                    if (age == null || allowBackgroundRefresh()) refreshCatalog(kind, skipIfRecent = true)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // O catálogo salvo continua valendo; tenta de novo na próxima abertura.
                } finally {
                    refreshing.remove(kind)
                }
            }
        }
    }

    /** Baixa a lista do painel (o protocolo Xtream não informa só as mudanças) e grava a diferença. */
    private suspend fun refreshCatalog(kind: MediaKind, skipIfRecent: Boolean): AppResult<Unit> =
        refreshMutexes.getValue(kind).withLock {
            // Outra tela pode ter acabado de atualizar enquanto esta esperava.
            val recent = catalogAgeMillis(kind)?.let { it < CATALOG_CHECK_MS } == true
            if (skipIfRecent && recent && catalog.hasMedia(kind)) return AppResult.Ok(Unit)

            val acc = _account.value ?: return AppResult.Err(AppError.Auth("Nenhuma conta configurada."))
            val generation = catalogGeneration.get()
            val rawCats = when (val res = client.categories(acc, kind)) {
                is AppResult.Err -> return res
                is AppResult.Ok -> res.value
            }
            val adultIds = rawCats.filter { it.adult }.map { it.id }.toSet()
            val rawItems = when (val res = client.items(acc, kind, adultCategoryIds = adultIds)) {
                is AppResult.Err -> return res
                is AppResult.Ok -> numbered(res.value)
            }
            val (cats, items) = if (kind == MediaKind.LIVE) mergeLiveCategories(rawCats, rawItems) else (rawCats to rawItems)
            // Painel instável devolvendo lista vazia: não troca um catálogo bom por nada.
            if (items.isEmpty() || (cats.isEmpty() && catalog.getCategories(kind).isNotEmpty())) return AppResult.Ok(Unit)
            val stillValid = { _account.value == acc && catalogGeneration.get() == generation }
            if (!stillValid()) return AppResult.Ok(Unit)

            val savedNames = catalog.getCategories(kind).associate { it.id to it.rawName }
            val renamed = cats.any { savedNames[it.id] != null && savedNames[it.id] != it.rawName }
            val write = {
                // Sem a marca, uma gravação interrompida é refeita na próxima abertura em vez de parecer recente.
                userData.clearCacheUpdatedAt(cacheKey(kind))
                catalog.syncCategories(kind, cats) to catalog.syncMediaItems(kind, items, stillValid) {
                    userData.setCacheUpdatedAt(cacheKey(kind), clock.nowEpochMillis())
                }
            }
            // Id de categoria com outro nome (painel renumerado): se as telas vissem categorias novas com itens
            // antigos, o perfil infantil mostraria títulos de outra categoria. Só nesse caso grava tudo de uma vez.
            val (catsChanged, diff) = if (renamed) catalog.atomically(write) else write()
            if (diff.complete) {
                val prefix = previewPrefix(kind)
                previews.keys.toList().filter { it.startsWith(prefix) }.forEach(previews::remove)
            }
            if (catsChanged || diff.hasChanges) {
                _catalogVersions.update { it + (kind to (it[kind] ?: 0L) + 1L) }
            }
            return AppResult.Ok(Unit)
        }

    /** Painel que não numera os itens: vale a posição na lista, que é como os demais painéis numeram. */
    private fun numbered(items: List<MediaItem>): List<MediaItem> {
        if (items.any { it.num > 0 }) return items
        return items.mapIndexed { index, item ->
            when (item) {
                is LiveChannel -> item.copy(num = index + 1)
                is Movie -> item.copy(num = index + 1)
                is Series -> item.copy(num = index + 1)
            }
        }
    }

    private fun previewPrefix(kind: MediaKind) = "${kind.name}:"

    private fun cacheKey(kind: MediaKind) = "catalog:${kind.name}"

    fun filterCategories(categories: List<Category>): List<Category> {
        val profile = _activeProfile.value
        val cfg = _parental.value
        return categories.filterNot { parentalPolicy.isCategoryHidden(it, profile, cfg) }
    }

    fun filterAndSortItems(items: List<MediaItem>, sort: SortOrder = _prefs.value.sortOrder): List<MediaItem> {
        val profile = _activeProfile.value
        val cfg = _parental.value
        // Perfil infantil: só itens em categoria infantil do MESMO tipo (ids se repetem entre ao vivo,
        // filmes e séries). Sem categoria infantil no painel, não mostra nada (falha fechada).
        val kidsCats: Map<MediaKind, Set<String>> = if (profile.kids) {
            items.map { it.kind }.distinct().associateWith { kind ->
                catalog.getCategories(kind).filter { parentalPolicy.isKidsCategory(it) }.map { it.id }.toSet()
            }
        } else {
            emptyMap()
        }
        val filtered = items.filter { item ->
            if (profile.kids) {
                if (item.adult || parentalPolicy.isAdultText(item.rawName)) return@filter false
                val allowed = kidsCats[item.kind].orEmpty()
                if (item.categoryIds.none { it in allowed }) return@filter false
            }
            !(cfg.hideLocked && parentalPolicy.isItemLocked(item, cfg))
        }
        return when (sort) {
            SortOrder.PANEL -> filtered
            SortOrder.NAME -> filtered.sortedWith { a, b -> naturalCompare(a.title, b.title) }
            SortOrder.RECENT -> filtered.sortedByDescending { it.addedMillis }
        }
    }

    suspend fun searchGlobal(query: String): List<MediaItem> {
        val norm = searchKey(query)
        if (norm.isBlank()) return emptyList()
        // Perfil infantil e itens ocultos são filtrados depois da consulta: busca mais para não sobrar lista vazia.
        val filtered = _activeProfile.value.kids || _parental.value.hideLocked
        val limit = if (filtered) SEARCH_LIMIT * 10 else SEARCH_LIMIT
        return withContext(io) {
            filterAndSortItems(catalog.searchItems(norm, limitPerKind = limit.toLong()), SortOrder.PANEL)
                .groupBy { it.kind }
                .flatMap { (kind, items) -> (if (kind == MediaKind.LIVE) liveCards(items) else items).take(SEARCH_LIMIT) }
        }
    }

    // ---------- Favoritos, Progresso e EPG ----------

    /** Canal: vale em qualquer qualidade. Se uma delas já é favorita, todas saem; senão entra a escolhida. */
    fun toggleFavorite(item: MediaItem): Boolean {
        val profileId = _activeProfile.value.id
        val now = clock.nowEpochMillis()
        if (item is LiveChannel) {
            val saved = userData.getFavorites(profileId).mapTo(HashSet()) { it.itemKey }
            val favorites = item.variants.map { it.key }.filter { it in saved }
            if (favorites.isNotEmpty()) {
                favorites.forEach { userData.applyRemoval(FavoriteRemoval(profileId, it, now)) }
                return false
            }
        }
        return userData.toggleFavorite(
            Favorite(
                profileId = profileId,
                itemKey = item.key,
                kind = item.kind,
                itemId = item.id,
                title = if (item is LiveChannel) item.exactTitle() else item.title,
                iconUrl = item.iconUrl,
                addedAtMillis = now,
            ),
        )
    }

    /** Conteúdo do arquivo de backup dos favoritos da conta atual, sem nenhuma credencial. */
    suspend fun exportFavorites(): AppResult<String> = withContext(io) {
        val acc = _account.value ?: return@withContext AppResult.Err(AppError.Auth("Nenhuma conta configurada."))
        AppResult.Ok(backup.export(acc.username))
    }

    /** Devolve quantos favoritos entraram. */
    suspend fun importFavorites(text: String): AppResult<Int> = withContext(io) {
        val acc = _account.value ?: return@withContext AppResult.Err(AppError.Auth("Nenhuma conta configurada."))
        backup.import(text, acc.username).also { if (it is AppResult.Ok) reloadProfiles() }
    }

    fun recordPlayback(item: MediaItem, positionMs: Long, durationMs: Long, completed: Boolean, episode: EpisodeRef? = null) {
        userData.saveProgress(
            PlaybackProgress(
                profileId = _activeProfile.value.id,
                itemKey = episode?.let { episodeKey(it.id) } ?: item.key,
                kind = item.kind,
                itemId = item.id,
                title = item.title,
                iconUrl = item.iconUrl,
                episode = episode,
                positionMs = positionMs,
                durationMs = durationMs,
                completed = completed,
                updatedAtMillis = clock.nowEpochMillis(),
            ),
        )
    }

    /** Baixa o guia completo agora, em qualquer rede. */
    suspend fun refreshGuide(): AppResult<Unit> = withContext(io) { guide.refresh() }

    fun setGuideEnabled(enabled: Boolean) {
        updatePrefs { it.copy(guideEnabled = enabled) }
        if (enabled) refreshGuideInBackground() else background.launch { guide.clear() }
    }

    private fun guideIsFresh(): Boolean =
        guide.updatedAtMillis()?.let { clock.nowEpochMillis() - it < _prefs.value.guideHours * HOUR_MS } == true

    /** O guia passa de 15 MB: sozinho, só em rede sem cobrança, e depois do catálogo se ele também estiver vencido. */
    private fun refreshGuideInBackground() {
        if (!_prefs.value.guideEnabled || _account.value == null || guideIsFresh() || !allowBackgroundRefresh()) return
        val now = clock.monotonicMillis()
        val last = guideAttempt.get()
        if (last != NEVER && now - last < GUIDE_RETRY_MS) return
        if (!guideAttempt.compareAndSet(last, now)) return
        background.launch {
            backgroundMutex.withLock {
                try {
                    if (_prefs.value.guideEnabled && allowBackgroundRefresh()) guide.refresh(::guideIsFresh)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // O guia salvo continua valendo; tenta de novo mais tarde.
                }
            }
        }
    }

    fun guideKeys(channels: List<LiveChannel>): Map<String, List<String>> = channels.associate { it.key to GuideKeys.of(it) }

    /** Agora e a seguir dos canais de uma lista, só do guia salvo: não consulta o painel canal por canal. */
    suspend fun guideNowNext(keys: Map<String, List<String>>): Map<String, EpgNowNext> = withContext(io) {
        if (_prefs.value.guideEnabled) guide.nowNext(keys) else emptyMap()
    }

    /** Programação de um canal: do guia completo ou, se ele não tiver o canal, da consulta curta ao painel. */
    suspend fun channelEpg(channel: LiveChannel, limit: Int = 8): Pair<List<EpgEntry>, EpgNowNext> = withContext(io) {
        val now = clock.nowEpochMillis()
        if (_prefs.value.guideEnabled) {
            refreshGuideInBackground()
            val entries = guide.schedule(channel, limit)
            if (entries.isNotEmpty()) return@withContext entries to epgNowNext(entries, now)
        }
        val cached = userData.getEpgForChannel(channel.id, now)
        if (cached.isNotEmpty()) return@withContext cached to epgNowNext(cached, now)
        val acc = _account.value ?: return@withContext emptyList<EpgEntry>() to EpgNowNext()
        val res = client.shortEpg(acc, channel.id, limit = 4)
        if (res is AppResult.Ok && res.value.isNotEmpty()) {
            userData.saveEpgEntries(res.value, nowMillis = clock.nowEpochMillis())
            res.value to epgNowNext(res.value, now)
        } else {
            emptyList<EpgEntry>() to EpgNowNext()
        }
    }

    // ---------- Montagem de PlayRequest (com fallback seguro) ----------

    fun buildLivePlayRequest(channel: LiveChannel, epg: List<EpgEntry> = emptyList()): PlayRequest? {
        val acc = _account.value ?: return null
        val allowed = _accountInfo.value?.outputFormats.orEmpty()
        val preferred = _prefs.value.liveFormat
        val primaryFmt = when {
            allowed.isEmpty() -> preferred
            preferred == LiveFormat.TS && "ts" in allowed -> LiveFormat.TS
            preferred == LiveFormat.M3U8 && "m3u8" in allowed -> LiveFormat.M3U8
            "m3u8" in allowed -> LiveFormat.M3U8
            else -> LiveFormat.TS
        }
        val altFmt = if (primaryFmt == LiveFormat.TS) LiveFormat.M3U8 else LiveFormat.TS
        val primaryUrl = client.liveUrl(acc, channel.id, primaryFmt)
        val fallbackUrl = when {
            allowed.isEmpty() || (altFmt == LiveFormat.TS && "ts" in allowed) || (altFmt == LiveFormat.M3U8 && "m3u8" in allowed) ->
                client.liveUrl(acc, channel.id, altFmt)
            _accountInfo.value?.streamBase != null && _accountInfo.value?.streamBase != acc.server ->
                client.liveUrl(acc, channel.id, primaryFmt, _accountInfo.value?.streamBase)
            else -> channel.directSource
        }
        return PlayRequest(
            url = primaryUrl,
            fallbackUrl = fallbackUrl?.takeIf { it != primaryUrl },
            title = if (channel.num > 0) "${channel.num} · ${channel.title}" else channel.title,
            subtitle = channel.quality.label,
            resumeMs = 0L,
            userAgent = acc.effectiveUserAgent,
            live = true,
            epg = epg,
        )
    }

    private fun resolveFallbackBase(account: Account): String? =
        _accountInfo.value?.streamBase?.takeIf { it != account.server }
            ?: account.backupServers.firstOrNull { it != account.server }

    fun buildMoviePlayRequest(movie: Movie, resumeMs: Long = 0L): PlayRequest? {
        val acc = _account.value ?: return null
        val primaryUrl = client.movieUrl(acc, movie.id, movie.extension)
        val fallbackUrl = movie.directSource
            ?: resolveFallbackBase(acc)?.let { client.movieUrl(acc, movie.id, movie.extension, it) }
        return PlayRequest(
            url = primaryUrl,
            fallbackUrl = fallbackUrl?.takeIf { it != primaryUrl },
            title = movie.title,
            subtitle = movie.year,
            resumeMs = resumeMs,
            userAgent = acc.effectiveUserAgent,
            live = false,
        )
    }

    fun buildEpisodePlayRequest(series: Series, episode: Episode, resumeMs: Long = 0L): PlayRequest? {
        val acc = _account.value ?: return null
        val primaryUrl = client.episodeUrl(acc, episode.id, episode.extension)
        val fallbackUrl = episode.directSource
            ?: resolveFallbackBase(acc)?.let { client.episodeUrl(acc, episode.id, episode.extension, it) }
        return PlayRequest(
            url = primaryUrl,
            fallbackUrl = fallbackUrl?.takeIf { it != primaryUrl },
            title = series.title,
            subtitle = "T${episode.season} E${episode.number} · ${episode.title}",
            resumeMs = resumeMs,
            userAgent = acc.effectiveUserAgent,
            live = false,
        )
    }

    companion object {
        private const val KEY_ACCOUNT = "account_json"
        private const val KEY_PREFS = "display_prefs_json"
        private const val KEY_PARENTAL = "parental_cfg"
        private const val KEY_ACTIVE_PROFILE = "active_profile_id"
        private const val KEY_DEVICE_ID = "dezpila_device_id"
        private const val KEY_DEZPILA_AUTH_URL = "dezpila_auth_url"
        private const val MAX_INFOS = 40
        private const val SEARCH_LIMIT = 60
        private const val CATALOG_CHECK_MS = 6L * 3_600_000L
        private const val RETRY_PAUSE_MS = 30_000L
        private const val GUIDE_RETRY_MS = 10L * 60_000L
        private const val HOUR_MS = 3_600_000L
        private const val NEVER = Long.MIN_VALUE
    }
}
