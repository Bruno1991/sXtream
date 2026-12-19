package com.saile.sxtream.ui.adaptive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saile.sxtream.core.model.UserAgentPreset
import com.saile.sxtream.feature.onboarding.OnboardingViewModel
import com.saile.sxtream.ui.design.SlatePalette

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdaptiveOnboardingScreen(
    vm: OnboardingViewModel,
    onAuthenticated: () -> Unit,
) {
    val state by vm.state.collectAsState()

    Box(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = 540.dp)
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
                    text = "Conecte sua conta Xtream Codes ou cole um link M3U para preencher automaticamente.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp,
                )

                AdaptiveTextField(
                    value = state.server,
                    onValueChange = vm::onServerChanged,
                    label = "Servidor ou link M3U",
                    placeholder = "http://servidor:8080",
                )
                AdaptiveTextField(
                    value = state.username,
                    onValueChange = vm::onUsernameChanged,
                    label = "Usuário",
                )
                AdaptiveTextField(
                    value = state.password,
                    onValueChange = vm::onPasswordChanged,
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
                            onClick = { vm.onUserAgentChanged(preset.value) },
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
