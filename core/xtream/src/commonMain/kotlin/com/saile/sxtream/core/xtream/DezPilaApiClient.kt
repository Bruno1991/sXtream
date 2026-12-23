package com.saile.sxtream.core.xtream

import com.saile.sxtream.core.common.AppError
import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.common.redact
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Configuração do painel central (CRD Hub / DezPila). */
data class DezPilaConfig(
    val apiBases: List<String> = listOf(DEFAULT_API_BASE),
    val cpfApiBase: String = DEFAULT_CPF_API_BASE,
    val project: String = DEFAULT_PROJECT,
    val fixedCode: String = DEFAULT_FIXED_CODE,
    val projectKey: String = "",
    val fallbackServer: String = DEFAULT_FALLBACK_SERVER,
    val authUrl: String = "",
) {
    companion object {
        const val DEFAULT_API_BASE = "https://api.crdhub.cloud/v1"
        const val DEFAULT_CPF_API_BASE = "https://api.crdhub.cloud"
        const val DEFAULT_PROJECT = "dezpila"
        const val DEFAULT_FIXED_CODE = "1060"
        const val DEFAULT_FALLBACK_SERVER = "http://autopecasuniweb.bond"
    }
}

/** Credenciais devolvidas pelo login por CPF do painel DezPila. */
data class DezPilaCredentials(
    val code: String,
    val username: String,
    val password: String,
    val servers: List<String> = emptyList(),
    val authUrl: String = "",
    val extraApiBases: List<String> = emptyList(),
)

/** Configuração resolvida pelo endpoint `app.php?action=config` do painel central. */
data class DezPilaPanelConfig(
    val server: String,
    val serverBackup: String = "",
    val authUrl: String = "",
    val extraApiBases: List<String> = emptyList(),
    val appName: String = "",
) {
    fun orderedServers(fallbackServer: String = DezPilaConfig.DEFAULT_FALLBACK_SERVER): List<String> = buildList {
        listOf(server, serverBackup, fallbackServer).forEach { raw ->
            val clean = normalizeServerUrl(raw)
            if (clean.isNotEmpty() && clean !in this) add(clean)
        }
    }
}

/** Sessão de pareamento QR Code para login sem digitação na TV (`tv-api.php`). */
data class DezPilaQrSession(
    val url: String,
    val shortUrl: String,
    val formattedCode: String,
    val pollToken: String,
    val expiresInSec: Int,
    val intervalSec: Int,
)

sealed interface DezPilaQrStatus {
    data object Pending : DezPilaQrStatus
    data object Expired : DezPilaQrStatus
    data class Approved(val username: String, val password: String, val token: String = "") : DezPilaQrStatus
}

/** Remove caracteres não numéricos de CPF ou CNPJ. */
fun cleanCpfCnpj(raw: String): String = raw.filter(Char::isDigit).take(14)

/** Formata CPF (11 dígitos) ou CNPJ (14 dígitos) para exibição amigável na UI. */
fun formatCpfCnpj(raw: String): String {
    val d = cleanCpfCnpj(raw)
    return when {
        d.length <= 3 -> d
        d.length <= 6 -> "${d.substring(0, 3)}.${d.substring(3)}"
        d.length <= 9 -> "${d.substring(0, 3)}.${d.substring(3, 6)}.${d.substring(6)}"
        d.length <= 11 -> "${d.substring(0, 3)}.${d.substring(3, 6)}.${d.substring(6, 9)}-${d.substring(9)}"
        d.length <= 12 -> "${d.substring(0, 2)}.${d.substring(2, 5)}.${d.substring(5, 8)}/${d.substring(8)}"
        else -> "${d.substring(0, 2)}.${d.substring(2, 5)}.${d.substring(5, 8)}/${d.substring(8, 12)}-${d.substring(12)}"
    }
}

/**
 * Cliente seguro para a API do DezPila (CRD Hub):
 * - Login por CPF/CNPJ (`POST /v1/login.php`)
 * - Resolução de DNS principal + reserva (`GET /v1/app.php?action=config`)
 * - Login por QR Code na TV (`POST /tv-api.php?acao=iniciar|status`)
 *
 * Nunca faz downgrade silencioso de HTTPS para HTTP e mascara qualquer dado sensível em erros.
 */
class DezPilaApiClient(
    val config: DezPilaConfig = DezPilaConfig(),
    private val http: HttpClient = XtreamClient.defaultHttpClient(),
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Serializable
    private data class CpfLoginRequest(
        val projeto: String,
        val cpf: String,
        val aparelho: String,
        val app: String,
    )

    @Serializable
    private data class CpfLoginResponse(
        val ok: Boolean = false,
        val code: String? = null,
        val user: String? = null,
        val pass: String? = null,
        val msg: String? = null,
    )

    @Serializable
    private data class PanelConfigResponse(
        val ok: Boolean = false,
        val msg: String? = null,
        val server: String? = null,
        @SerialName("server_backup") val serverBackup: String? = null,
        val auth: String? = null,
        val apis: List<String> = emptyList(),
        val name: String? = null,
    )

    @Serializable
    private data class QrStartRequest(
        val nome: String,
        val plataforma: String,
        val app: String,
    )

    @Serializable
    private data class QrStartResponse(
        val ok: Boolean = false,
        val url: String? = null,
        @SerialName("url_curta") val urlCurta: String? = null,
        @SerialName("codigo_formatado") val codigoFormatado: String? = null,
        val poll: String? = null,
        @SerialName("expira_em_seg") val expiraEmSeg: Int = 300,
        @SerialName("intervalo_seg") val intervaloSeg: Int = 3,
    )

    @Serializable
    private data class QrStatusRequest(val poll: String)

    @Serializable
    private data class QrAccessPayload(
        val usuario: String? = null,
        val senha: String? = null,
    )

    @Serializable
    private data class QrStatusResponse(
        val status: String? = null,
        val token: String? = null,
        val acesso: QrAccessPayload? = null,
    )

    suspend fun loginByCpf(
        cpfInput: String,
        deviceName: String,
        deviceId: String,
        appVersion: String,
        os: String = "android",
    ): AppResult<DezPilaCredentials> {
        val cpf = cleanCpfCnpj(cpfInput)
        if (cpf.length != 11 && cpf.length != 14) {
            return AppResult.Err(AppError.Validation("Digite o CPF (11 dígitos) ou CNPJ (14 dígitos) completo."))
        }
        val base = config.cpfApiBase.trim().trimEnd('/')
        val url = "$base/v1/login.php"
        val bodyJson = json.encodeToString(
            CpfLoginRequest(
                projeto = config.project,
                cpf = cpf,
                aparelho = "${deviceName.ifBlank { "sXtream" }} · $deviceId",
                app = "sXtream $appVersion",
            ),
        )
        val raw = try {
            val response = http.post(url) {
                header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                header(HttpHeaders.CacheControl, "no-store")
                setBody(bodyJson)
            }
            if (!response.status.isSuccess()) {
                return AppResult.Err(AppError.Network("Erro HTTP ${response.status.value} ao consultar o servidor de CPF."))
            }
            response.bodyAsText()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return AppResult.Err(AppError.Network(redact(e.message ?: "Sem conexão com o servidor de login.", cpf)))
        }

        val parsed = runCatching { json.decodeFromString<CpfLoginResponse>(raw) }.getOrNull()
            ?: return AppResult.Err(AppError.Parse("Resposta inválida do servidor de login."))

        if (!parsed.ok || parsed.user.isNullOrBlank() || parsed.pass.isNullOrBlank()) {
            return AppResult.Err(AppError.Auth(parsed.msg?.takeIf { it.isNotBlank() } ?: "CPF não encontrado ou sem acesso ativo."))
        }

        val code = parsed.code?.takeIf { it.isNotBlank() } ?: config.fixedCode
        val panelCfg = fetchConfig(code = code, deviceId = deviceId, os = os, model = deviceName, appVersion = appVersion)
        val servers = when (panelCfg) {
            is AppResult.Ok -> panelCfg.value.orderedServers(config.fallbackServer)
            is AppResult.Err -> listOfNotNull(normalizeServerUrl(config.fallbackServer).takeIf { it.isNotEmpty() })
        }
        val resolvedAuth = (panelCfg as? AppResult.Ok)?.value?.authUrl.orEmpty()
        val extraApis = (panelCfg as? AppResult.Ok)?.value?.extraApiBases.orEmpty()

        return AppResult.Ok(
            DezPilaCredentials(
                code = code,
                username = parsed.user.trim(),
                password = parsed.pass,
                servers = servers,
                authUrl = resolvedAuth,
                extraApiBases = extraApis,
            ),
        )
    }

    suspend fun fetchConfig(
        code: String = config.fixedCode,
        deviceId: String,
        os: String = "android",
        model: String = "sXtream",
        appVersion: String = "1.1.0",
        extraBases: List<String> = emptyList(),
    ): AppResult<DezPilaPanelConfig> {
        val bases = (config.apiBases + extraBases)
            .map { it.trim().trimEnd('/') }
            .filter { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }
            .distinct()
        if (bases.isEmpty()) {
            return AppResult.Err(AppError.Validation("Nenhuma API de painel configurada."))
        }

        val query = buildList {
            add("action=config")
            add("code=${urlEncode(code.ifBlank { config.fixedCode })}")
            add("mac=${urlEncode(deviceId)}")
            add("os=${urlEncode(os)}")
            add("model=${urlEncode(model)}")
            add("v=${urlEncode(appVersion)}")
            if (config.projectKey.isNotBlank()) add("key=${urlEncode(config.projectKey)}")
        }.joinToString("&")

        var lastErr: AppResult.Err? = null
        for (base in bases) {
            val url = "$base/app.php?$query"
            val result = try {
                val response = http.get(url) {
                    header(HttpHeaders.CacheControl, "no-store")
                }
                if (!response.status.isSuccess()) {
                    AppResult.Err(AppError.Network("Erro HTTP ${response.status.value} no painel."))
                } else {
                    val body = response.bodyAsText()
                    val parsed = runCatching { json.decodeFromString<PanelConfigResponse>(body) }.getOrNull()
                    if (parsed == null) {
                        AppResult.Err(AppError.Parse("Resposta inválida do painel."))
                    } else if (!parsed.ok || parsed.server.isNullOrBlank()) {
                        AppResult.Err(AppError.Auth(parsed.msg?.takeIf { it.isNotBlank() } ?: "Servidor não configurado no painel."))
                    } else {
                        return AppResult.Ok(
                            DezPilaPanelConfig(
                                server = normalizeServerUrl(parsed.server),
                                serverBackup = normalizeServerUrl(parsed.serverBackup.orEmpty()),
                                authUrl = parsed.auth?.trim()?.trimEnd('/').orEmpty(),
                                extraApiBases = parsed.apis.take(5),
                                appName = parsed.name.orEmpty(),
                            ),
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppResult.Err(AppError.Network(redact(e.message ?: "Falha de rede ao consultar o painel.", config.projectKey)))
            }
            lastErr = result
        }
        return lastErr ?: AppResult.Err(AppError.Network("Não foi possível consultar o painel."))
    }

    suspend fun startQrLogin(
        authUrl: String,
        deviceName: String,
        platform: String,
        appVersion: String,
    ): AppResult<DezPilaQrSession> {
        val base = authUrl.trim().trimEnd('/')
        if (base.isEmpty()) return AppResult.Err(AppError.Validation("Endereço de login por QR não configurado."))
        val url = "$base/tv-api.php?acao=iniciar"
        val payload = json.encodeToString(QrStartRequest(nome = deviceName, plataforma = platform, app = "sXtream $appVersion"))
        val raw = try {
            val response = http.post(url) {
                header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                header(HttpHeaders.CacheControl, "no-store")
                setBody(payload)
            }
            if (!response.status.isSuccess()) {
                return AppResult.Err(AppError.Network("Erro HTTP ${response.status.value} ao iniciar login por QR."))
            }
            response.bodyAsText()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return AppResult.Err(AppError.Network(redact(e.message ?: "Falha ao iniciar login por QR.")))
        }

        val parsed = runCatching { json.decodeFromString<QrStartResponse>(raw) }.getOrNull()
            ?: return AppResult.Err(AppError.Parse("Resposta inválida ao iniciar QR."))
        if (!parsed.ok || parsed.url.isNullOrBlank() || parsed.poll.isNullOrBlank()) {
            return AppResult.Err(AppError.Auth("Não foi possível gerar o código QR agora."))
        }
        return AppResult.Ok(
            DezPilaQrSession(
                url = parsed.url,
                shortUrl = parsed.urlCurta.orEmpty(),
                formattedCode = parsed.codigoFormatado.orEmpty(),
                pollToken = parsed.poll,
                expiresInSec = parsed.expiraEmSeg.coerceAtLeast(30),
                intervalSec = parsed.intervaloSeg.coerceIn(2, 15),
            ),
        )
    }

    suspend fun pollQrLogin(authUrl: String, pollToken: String): AppResult<DezPilaQrStatus> {
        val base = authUrl.trim().trimEnd('/')
        if (base.isEmpty() || pollToken.isBlank()) return AppResult.Err(AppError.Validation("Sessão QR inválida."))
        val url = "$base/tv-api.php?acao=status"
        val payload = json.encodeToString(QrStatusRequest(poll = pollToken))
        val raw = try {
            val response = http.post(url) {
                header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                header(HttpHeaders.CacheControl, "no-store")
                setBody(payload)
            }
            if (!response.status.isSuccess()) {
                return AppResult.Err(AppError.Network("Erro HTTP ${response.status.value} ao consultar status do QR."))
            }
            response.bodyAsText()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return AppResult.Err(AppError.Network(redact(e.message ?: "Falha de rede no status do QR.")))
        }

        val parsed = runCatching { json.decodeFromString<QrStatusResponse>(raw) }.getOrNull()
            ?: return AppResult.Err(AppError.Parse("Resposta inválida no status do QR."))

        return when (parsed.status) {
            "aprovado" -> {
                val user = parsed.acesso?.usuario?.trim().orEmpty()
                val pass = parsed.acesso?.senha.orEmpty()
                if (user.isEmpty() || pass.isEmpty()) {
                    AppResult.Err(AppError.Auth("Sua conta ainda não tem acesso liberado."))
                } else {
                    AppResult.Ok(DezPilaQrStatus.Approved(username = user, password = pass, token = parsed.token.orEmpty()))
                }
            }
            "expirado" -> AppResult.Ok(DezPilaQrStatus.Expired)
            else -> AppResult.Ok(DezPilaQrStatus.Pending)
        }
    }
}
