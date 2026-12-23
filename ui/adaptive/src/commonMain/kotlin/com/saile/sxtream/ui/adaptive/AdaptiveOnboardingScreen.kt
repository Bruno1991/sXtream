package com.saile.sxtream.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saile.sxtream.core.model.UserAgentPreset
import com.saile.sxtream.feature.onboarding.OnboardingLoginMode
import com.saile.sxtream.feature.onboarding.OnboardingViewModel
import com.saile.sxtream.ui.design.SlatePalette

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdaptiveOnboardingScreen(
    vm: OnboardingViewModel,
    onAuthenticated: () -> Unit,
) {
    val state by vm.state.collectAsState()

    DisposableEffect(Unit) {
        onDispose { vm.stopQrSession() }
    }

    LaunchedEffect(state.mode) {
        if (state.mode == OnboardingLoginMode.QR && state.qrSession == null && !state.qrLoading) {
            vm.startQrSession(onSuccess = onAuthenticated)
        }
    }

    Box(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "sXtream",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text(
                    text = "Entre com seu CPF (DezPila), código QR ou dados Xtream / link M3U.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AdaptiveChipButton(
                        label = "CPF (DezPila)",
                        selected = state.mode == OnboardingLoginMode.CPF,
                        onClick = { vm.onModeChange(OnboardingLoginMode.CPF) },
                    )
                    AdaptiveChipButton(
                        label = "Xtream / M3U",
                        selected = state.mode == OnboardingLoginMode.XTREAM,
                        onClick = { vm.onModeChange(OnboardingLoginMode.XTREAM) },
                    )
                    AdaptiveChipButton(
                        label = "Código QR",
                        selected = state.mode == OnboardingLoginMode.QR,
                        onClick = { vm.onModeChange(OnboardingLoginMode.QR) },
                    )
                }

                when (state.mode) {
                    OnboardingLoginMode.CPF -> {
                        AdaptiveTextField(
                            value = state.cpf,
                            onValueChange = vm::onCpfChange,
                            label = "Digite seu CPF ou CNPJ",
                            placeholder = "000.000.000-00",
                        )
                        Text(
                            text = "Use o mesmo CPF da sua assinatura DezPila. O servidor e os DNS reservas são configurados automaticamente.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                        state.errorMessage?.let { err ->
                            Text(text = err, color = SlatePalette.Danger, fontSize = 13.sp)
                        }
                        Button(
                            onClick = { vm.submitCpf(onSuccess = onAuthenticated) },
                            enabled = !state.loading,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (state.loading) "Entrando..." else "Entrar com CPF")
                        }
                    }

                    OnboardingLoginMode.QR -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                    RoundedCornerShape(12.dp),
                                )
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val qr = state.qrSession
                            if (qr != null) {
                                Text("Acesse no celular:", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                                Text(qr.shortUrl.ifBlank { qr.url }, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text("e digite o código:", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                                Text(
                                    text = qr.formattedCode.ifBlank { "···" },
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 3.sp,
                                )
                            }
                            state.qrStatusMessage?.let { msg ->
                                Text(msg, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { vm.startQrSession(onSuccess = onAuthenticated) },
                                    enabled = !state.qrLoading,
                                ) {
                                    Text(if (state.qrLoading) "Gerando..." else "Novo código")
                                }
                            }
                        }
                        state.errorMessage?.let { err ->
                            Text(text = err, color = SlatePalette.Danger, fontSize = 13.sp)
                        }
                    }

                    OnboardingLoginMode.XTREAM -> {
                        AdaptiveTextField(
                            value = state.server,
                            onValueChange = vm::onServerChange,
                            label = "Servidor ou link M3U",
                            placeholder = "http://servidor:8080",
                        )
                        AdaptiveTextField(
                            value = state.backupServers,
                            onValueChange = vm::onBackupServersChange,
                            label = "DNS reservas (opcional, separados por vírgula)",
                            placeholder = "http://dns-reserva.exemplo",
                        )
                        AdaptiveTextField(
                            value = state.username,
                            onValueChange = vm::onUsernameChange,
                            label = "Usuário",
                        )
                        AdaptiveTextField(
                            value = state.password,
                            onValueChange = vm::onPasswordChange,
                            label = "Senha",
                            isPassword = true,
                        )

                        Text(
                            text = "User-Agent",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            UserAgentPreset.entries.forEach { preset ->
                                AdaptiveChipButton(
                                    label = preset.label.substringBefore(" "),
                                    selected = state.userAgent == preset.value,
                                    onClick = { vm.onUserAgentChange(preset.value) },
                                )
                            }
                        }

                        state.errorMessage?.let { err ->
                            Text(text = err, color = SlatePalette.Danger, fontSize = 13.sp)
                        }

                        Button(
                            onClick = { vm.submit(onSuccess = onAuthenticated) },
                            enabled = !state.loading,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (state.loading) "Conectando..." else "Testar e salvar")
                        }
                    }
                }
            }
        }
    }
}
