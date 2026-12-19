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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saile.sxtream.core.model.UserAgentPreset
import com.saile.sxtream.feature.onboarding.OnboardingViewModel
import com.saile.sxtream.ui.design.SXtreamSpacing
import com.saile.sxtream.ui.design.SlatePalette
import kotlinx.coroutines.launch

@Composable
fun TvOnboardingScreen(
    vm: OnboardingViewModel,
    onAuthenticated: () -> Unit,
) {
    val state by vm.state.collectAsState()
    val scope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SlatePalette.Slate900)
            .padding(horizontal = SXtreamSpacing.TvSafeHorizontal, vertical = SXtreamSpacing.TvSafeVertical),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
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
                text = "Conecte sua conta Xtream Codes ou cole um link M3U para preencher automaticamente.",
                color = SlatePalette.Slate100,
                fontSize = 15.sp,
            )

            TvTextField(
                value = state.server,
                onValueChange = vm::onServerChange,
                label = "Servidor ou link M3U",
                modifier = Modifier.initialFocus(),
                placeholder = "http://servidor:8080",
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                TvTextField(
                    value = state.username,
                    onValueChange = vm::onUsernameChange,
                    label = "Usuário",
                    modifier = Modifier.weight(1f),
                )
                TvTextField(
                    value = state.password,
                    onValueChange = vm::onPasswordChange,
                    label = "Senha",
                    isPassword = true,
                    modifier = Modifier.weight(1f),
                )
            }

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
