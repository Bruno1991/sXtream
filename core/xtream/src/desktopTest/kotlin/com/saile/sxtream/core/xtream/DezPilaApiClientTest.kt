package com.saile.sxtream.core.xtream

import com.saile.sxtream.core.common.AppError
import com.saile.sxtream.core.common.AppResult
import com.saile.sxtream.core.model.Account
import com.saile.sxtream.core.model.AccountStatus
import com.saile.sxtream.mock.MockXtreamConfig
import com.saile.sxtream.mock.mockXtreamModule
import io.ktor.http.ContentType
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.receiveText
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.coroutines.test.runTest
import java.net.ServerSocket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class DezPilaApiClientTest {

    @Test
    fun `formata e limpa CPF e CNPJ corretamente`() {
        assertEquals("12345678901", cleanCpfCnpj("123.456.789-01"))
        assertEquals("123.456.789-01", formatCpfCnpj("12345678901"))
        assertEquals("12.345.678/0001-99", formatCpfCnpj("12345678000199"))
        assertEquals("123.456", formatCpfCnpj("123456"))
    }

    @Test
    fun `rejeita CPF incompleto antes de chamar rede`() = runTest {
        val client = DezPilaApiClient(DezPilaConfig(cpfApiBase = "http://127.0.0.1:1"))
        val res = client.loginByCpf("12345", "Test", "AA:BB:CC:DD:EE:FF", "1.1.0")
        assertIs<AppResult.Err>(res)
        assertIs<AppError.Validation>(res.error)
    }

    @Test
    fun `integra login por CPF, resolucao de DNS e login QR contra servidor local`() = runTest {
        val port = ServerSocket(0).use { it.localPort }
        var pollCalls = 0
        val server = embeddedServer(CIO, host = "127.0.0.1", port = port) {
            routing {
                post("/v1/login.php") {
                    val body = call.receiveText()
                    if (body.contains("12345678901")) {
                        call.respondText(
                            """{"ok":true,"code":"1060","user":"u_cpf","pass":"p_cpf"}""",
                            ContentType.Application.Json,
                        )
                    } else {
                        call.respondText(
                            """{"ok":false,"msg":"CPF não encontrado"}""",
                            ContentType.Application.Json,
                        )
                    }
                }
                get("/v1/app.php") {
                    call.respondText(
                        """{"ok":true,"server":"http://dns1.exemplo","server_backup":"http://dns2.exemplo","auth":"http://127.0.0.1:$port","name":"DezPila"}""",
                        ContentType.Application.Json,
                    )
                }
                post("/tv-api.php") {
                    when (call.request.queryParameters["acao"]) {
                        "iniciar" -> call.respondText(
                            """{"ok":true,"url":"https://entrar.exemplo/abc","url_curta":"entrar.exemplo","codigo_formatado":"1234-5678","poll":"tok1","expira_em_seg":180,"intervalo_seg":2}""",
                            ContentType.Application.Json,
                        )
                        "status" -> {
                            pollCalls++
                            val resp = when (pollCalls) {
                                1 -> """{"status":"pendente"}"""
                                else -> """{"status":"aprovado","token":"t1","acesso":{"usuario":"qr_user","senha":"qr_pass"}}"""
                            }
                            call.respondText(resp, ContentType.Application.Json)
                        }
                    }
                }
            }
        }.start(wait = false)

        val base = "http://127.0.0.1:$port"
        val client = DezPilaApiClient(
            DezPilaConfig(
                apiBases = listOf("$base/v1"),
                cpfApiBase = base,
                fallbackServer = "http://fallback.exemplo",
            ),
        )
        try {
            val ok = client.loginByCpf("123.456.789-01", "Pixel", "AA:BB:CC:DD:EE:FF", "1.1.0")
            assertIs<AppResult.Ok<DezPilaCredentials>>(ok)
            assertEquals("u_cpf", ok.value.username)
            assertEquals("p_cpf", ok.value.password)
            assertEquals(
                listOf("http://dns1.exemplo", "http://dns2.exemplo", "http://fallback.exemplo"),
                ok.value.servers,
            )
            assertEquals(base, ok.value.authUrl)

            val notFound = client.loginByCpf("999.999.999-99", "Pixel", "AA:BB:CC:DD:EE:FF", "1.1.0")
            assertIs<AppResult.Err>(notFound)
            assertIs<AppError.Auth>(notFound.error)

            val qr = client.startQrLogin(base, "TV", "androidtv", "1.1.0")
            assertIs<AppResult.Ok<DezPilaQrSession>>(qr)
            assertEquals("1234-5678", qr.value.formattedCode)

            val p1 = client.pollQrLogin(base, qr.value.pollToken)
            assertIs<AppResult.Ok<DezPilaQrStatus>>(p1)
            assertIs<DezPilaQrStatus.Pending>(p1.value)

            val p2 = client.pollQrLogin(base, qr.value.pollToken)
            assertIs<AppResult.Ok<DezPilaQrStatus>>(p2)
            val approved = assertIs<DezPilaQrStatus.Approved>(p2.value)
            assertEquals("qr_user", approved.username)
            assertEquals("qr_pass", approved.password)
        } finally {
            server.stop(200, 500)
        }
    }

    @Test
    fun `XtreamClient faz failover automatico para DNS reserva quando servidor principal falha`() = runTest {
        val deadPort = ServerSocket(0).use { it.localPort }
        val livePort = ServerSocket(0).use { it.localPort }
        val server = embeddedServer(CIO, host = "127.0.0.1", port = livePort) {
            mockXtreamModule(MockXtreamConfig(host = "127.0.0.1", port = livePort))
        }.start(wait = false)

        val client = XtreamClient()
        try {
            val account = Account(
                server = "http://127.0.0.1:$deadPort",
                username = "teste",
                password = "teste123",
                backupServers = listOf("http://127.0.0.1:$livePort"),
            )
            val login = client.login(account)
            assertIs<AppResult.Ok<*>>(login)
            assertEquals(AccountStatus.ACTIVE, (login as AppResult.Ok).value.status)
            assertTrue(account.allServers().size == 2)
        } finally {
            client.close()
            server.stop(200, 500)
        }
    }
}
