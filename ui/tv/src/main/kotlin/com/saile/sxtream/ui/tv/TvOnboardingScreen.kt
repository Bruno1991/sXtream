package com.saile.sxtream.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saile.sxtream.core.model.UserAgentPreset
import com.saile.sxtream.feature.onboarding.OnboardingLoginMode
import com.saile.sxtream.feature.onboarding.OnboardingViewModel
import com.saile.sxtream.feature.settings.UpdateViewModel
import com.saile.sxtream.feature.settings.toCard
import com.saile.sxtream.ui.design.SXtreamSpacing
import com.saile.sxtream.ui.design.SlatePalette

@Composable
fun TvOnboardingScreen(
    vm: OnboardingViewModel,
    updates: UpdateViewModel? = null,
    versionName: String = "",
    onAuthenticated: () -> Unit,
) {
    val state by vm.state.collectAsState()

    DisposableEffect(Unit) {
        onDispose { vm.stopQrSession() }
    }

    LaunchedEffect(state.mode) {
        if (state.mode == OnboardingLoginMode.QR && state.qrSession == null && !state.qrLoading) {
            vm.startQrSession(platform = "androidtv", onSuccess = onAuthenticated)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SlatePalette.Slate900)
            .padding(horizontal = SXtreamSpacing.TvSafeHorizontal, vertical = SXtreamSpacing.TvSafeVertical),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 700.dp)
                .fillMaxWidth()
                .background(SlatePalette.Slate800, RoundedCornerShape(16.dp))
                .padding(28.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "sXtream",
                color = SlatePalette.Slate50,
                fontSize = 32.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text = "Entre com seu CPF (DezPila), código QR pelo celular ou dados Xtream / link M3U.",
                color = SlatePalette.Slate100,
                fontSize = 15.sp,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvButton(
                    label = "CPF (DezPila)",
                    selected = state.mode == OnboardingLoginMode.CPF,
                    modifier = if (state.mode == OnboardingLoginMode.CPF) Modifier.initialFocus() else Modifier,
                    onClick = { vm.onModeChange(OnboardingLoginMode.CPF) },
                )
                TvButton(
                    label = "Código QR",
                    selected = state.mode == OnboardingLoginMode.QR,
                    onClick = { vm.onModeChange(OnboardingLoginMode.QR) },
                )
                TvButton(
                    label = "Xtream / M3U",
                    selected = state.mode == OnboardingLoginMode.XTREAM,
                    onClick = { vm.onModeChange(OnboardingLoginMode.XTREAM) },
                )
            }

            when (state.mode) {
                OnboardingLoginMode.CPF -> {
                    TvTextField(
                        value = state.cpf,
                        onValueChange = vm::onCpfChange,
                        label = "Digite seu CPF ou CNPJ",
                        placeholder = "000.000.000-00",
                    )
                    Text(
                        text = "Use o mesmo CPF da sua assinatura DezPila. Servidor e DNS reservas são preenchidos automaticamente.",
                        color = SlatePalette.Slate100,
                        fontSize = 13.sp,
                    )
                    state.errorMessage?.let { err ->
                        Text(text = err, color = SlatePalette.Danger, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        TvButton(
                            label = if (state.loading) "Entrando..." else "Entrar com CPF",
                            primary = true,
                            enabled = !state.loading,
                            onClick = { vm.submitCpf(deviceName = "Android TV", onSuccess = onAuthenticated) },
                        )
                    }
                }

                OnboardingLoginMode.QR -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SlatePalette.Slate900, RoundedCornerShape(12.dp))
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val qr = state.qrSession
                        if (qr != null) {
                            Text("Acesse no celular:", color = SlatePalette.Slate100, fontSize = 14.sp)
                            Text(qr.shortUrl.ifBlank { qr.url }, color = SlatePalette.Slate50, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text("e digite o código:", color = SlatePalette.Slate100, fontSize = 14.sp)
                            Text(
                                text = qr.formattedCode.ifBlank { "···" },
                                color = SlatePalette.Slate50,
                                fontSize = 34.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 4.sp,
                            )
                        }
                        state.qrStatusMessage?.let { msg ->
                            Text(msg, color = SlatePalette.Slate100, fontSize = 14.sp)
                        }
                        Spacer(Modifier.height(4.dp))
                        TvButton(
                            label = if (state.qrLoading) "Gerando..." else "Gerar novo código",
                            enabled = !state.qrLoading,
                            onClick = { vm.startQrSession(platform = "androidtv", onSuccess = onAuthenticated) },
                        )
                    }
                    state.errorMessage?.let { err ->
                        Text(text = err, color = SlatePalette.Danger, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }

                OnboardingLoginMode.XTREAM -> {
                    TvTextField(
                        value = state.server,
                        onValueChange = vm::onServerChange,
                        label = "Servidor ou link M3U",
                        placeholder = "http://servidor:8080",
                    )
                    TvTextField(
                        value = state.backupServers,
                        onValueChange = vm::onBackupServersChange,
                        label = "DNS reservas (opcional, separados por vírgula)",
                        placeholder = "http://dns-reserva.exemplo",
                    )
                    // Um embaixo do outro: com controle que se apresenta como teclado, a seta para o lado só move o cursor.
                    TvTextField(
                        value = state.username,
                        onValueChange = vm::onUsernameChange,
                        label = "Usuário",
                    )
                    TvTextField(
                        value = state.password,
                        onValueChange = vm::onPasswordChange,
                        label = "Senha",
                        isPassword = true,
                    )

                    Text(
                        text = "User-Agent",
                        color = SlatePalette.Slate100,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        UserAgentPreset.entries.forEach { preset ->
                            TvButton(
                                label = preset.label.substringBefore(" "),
                                selected = state.userAgent == preset.value,
                                onClick = { vm.onUserAgentChange(preset.value) },
                            )
                        }
                    }

                    state.errorMessage?.let { err ->
                        Text(text = err, color = SlatePalette.Danger, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }

                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        TvButton(
                            label = if (state.loading) "Conectando..." else "Testar e salvar",
                            primary = true,
                            enabled = !state.loading,
                            onClick = { vm.submit(onSuccess = onAuthenticated) },
                        )
                    }
                }
            }

            TvOnboardingUpdateSection(updates = updates, versionName = versionName)
        }
    }
}

@Composable
private fun TvOnboardingUpdateSection(
    updates: UpdateViewModel?,
    versionName: String,
) {
    if (updates == null && versionName.isBlank()) return
    if (updates == null) {
        Text(
            text = "Versão $versionName",
            color = SlatePalette.Slate500,
            fontSize = 12.sp,
        )
        return
    }

    val state by updates.state.collectAsState()
    val card = state.toCard()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SlatePalette.Slate900, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = buildString {
                        if (versionName.isNotBlank()) append("sXtream v$versionName · ")
                        append(card.message)
                    },
                    color = if (card.available) SlatePalette.Slate50 else SlatePalette.Slate100,
                    fontSize = 13.sp,
                    fontWeight = if (card.available) FontWeight.SemiBold else FontWeight.Normal,
                )
                card.error?.let { err ->
                    Text(text = err, color = SlatePalette.Danger, fontSize = 12.sp)
                }
            }
            TvButton(
                label = card.action,
                primary = card.available && !card.busy,
                enabled = !card.busy,
                onClick = updates::onAction,
            )
        }
        card.fraction?.let { fraction ->
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth().height(5.dp),
                color = SlatePalette.Slate50,
                trackColor = SlatePalette.Slate700,
            )
        }
    }
}

@Composable
internal fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    isPassword: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, color = SlatePalette.Slate100) },
        placeholder = if (placeholder.isNotEmpty()) ({ Text(placeholder, color = SlatePalette.Slate500) }) else null,
        singleLine = true,
        visualTransformation = if (isPassword) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = SlatePalette.Slate50,
            unfocusedTextColor = SlatePalette.Slate50,
            focusedBorderColor = SlatePalette.Slate50,
            unfocusedBorderColor = SlatePalette.Slate500,
            cursorColor = SlatePalette.Slate50,
            focusedContainerColor = SlatePalette.Slate900,
            unfocusedContainerColor = SlatePalette.Slate900,
        ),
        modifier = modifier.fillMaxWidth().verticalKeysLeaveField(),
    )
}
