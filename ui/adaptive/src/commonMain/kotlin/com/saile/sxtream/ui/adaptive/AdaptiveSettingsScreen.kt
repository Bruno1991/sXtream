package com.saile.sxtream.ui.adaptive

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saile.sxtream.core.model.AccountInfo
import com.saile.sxtream.core.model.AccountStatus
import com.saile.sxtream.core.model.DisplayPrefs
import com.saile.sxtream.core.model.LiveFormat
import com.saile.sxtream.core.model.LiveMaxQuality
import com.saile.sxtream.core.model.SortOrder
import com.saile.sxtream.core.model.UserAgentPreset
import com.saile.sxtream.core.model.ViewMode
import com.saile.sxtream.feature.settings.BACKUP_FILE_NAME
import com.saile.sxtream.feature.settings.BackupRequest
import com.saile.sxtream.feature.settings.PinDialogMode
import com.saile.sxtream.feature.settings.SettingsViewModel
import com.saile.sxtream.feature.settings.UpdateViewModel
import com.saile.sxtream.feature.settings.toCard
import com.saile.sxtream.ui.design.AvatarImage
import com.saile.sxtream.ui.design.SlatePalette
import com.saile.sxtream.ui.design.rememberTextFilePicker
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdaptiveSettingsScreen(
    vm: SettingsViewModel,
    updates: UpdateViewModel?,
    versionName: String,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onOpenProfiles: () -> Unit,
    onLoggedOut: () -> Unit,
) {
    val state by vm.state.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        vm.refresh()
        vm.refreshAccountInfo()
    }
    val picker = rememberTextFilePicker(vm::backupContent, vm::onBackupSaved) { scope.launch { vm.restoreBackup(it) } }
    LaunchedEffect(state.backupRequest) {
        when (state.backupRequest) {
            BackupRequest.SAVE -> vm.onBackupPicker(picker.save(BACKUP_FILE_NAME))
            BackupRequest.OPEN -> vm.onBackupPicker(picker.open())
            null -> Unit
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "set_account") {
                AdaptiveSettingsCard(title = "Perfil e assinatura") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AvatarImage(
                            avatar = state.activeProfile.avatar,
                            contentDescription = null,
                            modifier = Modifier.size(52.dp),
                            shape = CircleShape,
                        )
                        Text(state.activeProfile.name, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
                        Button(onClick = onOpenProfiles) { Text("Trocar perfil") }
                    }
                    state.accountInfo?.let { info ->
                        SettingsFact("Situação", statusText(info))
                        SettingsFact("Vencimento", info.expiresAtMillis?.let(::formatDate) ?: "Sem vencimento")
                        SettingsFact("Conexões em uso", "${info.activeConnections} de ${info.maxConnections}")
                        if (info.isTrial) SettingsFact("Tipo", "Teste")
                    }
                }
            }

            if (updates != null) {
                item(key = "set_update") { AdaptiveUpdateCard(updates, versionName) }
            }

            item(key = "set_catalog") {
                AdaptiveSettingsCard(title = "Catálogo e aparelhos") {
                    Text(
                        "O catálogo fica salvo no aparelho e se atualiza sozinho no Wi-Fi. Favoritos e progresso passam para " +
                            "os outros aparelhos da casa pela rede local.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(onClick = vm::refreshCatalogNow, enabled = !state.refreshingCatalog) {
                            Text(if (state.refreshingCatalog) "Atualizando…" else "Atualizar catálogo agora")
                        }
                        OutlinedButton(onClick = vm::syncLanNow, enabled = !state.syncingLan) {
                            Text(if (state.syncingLan) "Sincronizando…" else "Sincronizar na rede local")
                        }
                    }
                    listOfNotNull(state.syncStatus, state.feedback).forEach {
                        Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    }
                }
            }

            item(key = "set_guide") {
                AdaptiveSettingsCard(title = "Guia de programação") {
                    Text(state.guideStatus, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val enabled = state.prefs.guideEnabled
                        AdaptiveChipButton("Guia completo: ${if (enabled) "SIM" else "NÃO"}", enabled, { vm.setGuideEnabled(!enabled) })
                        if (enabled) {
                            DisplayPrefs.GUIDE_HOURS_OPTIONS.forEach { hours ->
                                AdaptiveChipButton("A cada $hours h", state.prefs.guideHours == hours, { vm.setGuideHours(hours) })
                            }
                        }
                    }
                    if (state.prefs.guideEnabled) {
                        OutlinedButton(onClick = vm::refreshGuideNow, enabled = !state.refreshingGuide) {
                            Text(if (state.refreshingGuide) "Baixando o guia…" else "Atualizar guia agora (cerca de 16 MB)")
                        }
                    }
                }
            }

            item(key = "set_backup") {
                AdaptiveSettingsCard(title = "Backup dos favoritos") {
                    Text(
                        "Guarda os favoritos de todos os perfis em um arquivo, sem usuário nem senha. O add-on do Kodi abre o mesmo arquivo.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(onClick = { vm.requestBackup(BackupRequest.SAVE) }) { Text("Salvar em arquivo") }
                        OutlinedButton(onClick = { vm.requestBackup(BackupRequest.OPEN) }) { Text("Restaurar de arquivo") }
                    }
                    state.backupStatus?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp) }
                }
            }

            item(key = "set_xtream") {
                AdaptiveSettingsCard(title = "Dados Xtream") {
                    AdaptiveTextField(state.server, vm::onServerChange, "Servidor ou link M3U")
                    AdaptiveTextField(
                        state.backupServers,
                        vm::onBackupServersChange,
                        "DNS reservas (opcional, separados por vírgula)",
                    )
                    AdaptiveTextField(state.username, vm::onUsernameChange, "Usuário")
                    AdaptiveTextField(state.password, vm::onPasswordChange, "Senha", isPassword = true)

                    state.error?.let { Text(it, color = SlatePalette.Danger, fontSize = 13.sp) }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { scope.launch { vm.testAndSaveAccount() } },
                            enabled = !state.testing,
                        ) {
                            Text(if (state.testing) "Validando..." else "Testar e salvar")
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    vm.logout()
                                    onLoggedOut()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SlatePalette.Danger),
                        ) {
                            Text("Sair")
                        }
                    }
                }
            }

            item(key = "set_adv_toggle") {
                Card(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = vm::toggleAdvanced),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Avançado", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text(
                                "Reprodução, controle parental, User-Agent, tema e privacidade",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                            )
                        }
                        Text(
                            text = if (state.advancedExpanded) "Recolher ▲" else "Expandir ▼",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                        )
                    }
                }
            }

            if (state.advancedExpanded) {
                item(key = "adv_playback") {
                    AdaptiveSettingsCard(title = "Reprodução e Aparência") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            AdaptiveChipButton("MPEG-TS (.ts)", state.prefs.liveFormat == LiveFormat.TS, { vm.setLiveFormat(LiveFormat.TS) })
                            AdaptiveChipButton("HLS (.m3u8)", state.prefs.liveFormat == LiveFormat.M3U8, { vm.setLiveFormat(LiveFormat.M3U8) })
                            AdaptiveChipButton(if (darkTheme) "Tema: Escuro" else "Tema: Claro", darkTheme, onToggleTheme)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            AdaptiveChipButton("Grade", state.prefs.vodViewMode == ViewMode.GRID, { vm.setDefaultViewMode(ViewMode.GRID) })
                            AdaptiveChipButton("Lista", state.prefs.vodViewMode == ViewMode.LIST, { vm.setDefaultViewMode(ViewMode.LIST) })
                            AdaptiveChipButton("Painel", state.prefs.sortOrder == SortOrder.PANEL, { vm.setSortOrder(SortOrder.PANEL) })
                            AdaptiveChipButton("A–Z", state.prefs.sortOrder == SortOrder.NAME, { vm.setSortOrder(SortOrder.NAME) })
                            AdaptiveChipButton("Recentes", state.prefs.sortOrder == SortOrder.RECENT, { vm.setSortOrder(SortOrder.RECENT) })
                        }
                    }
                }

                item(key = "adv_quality") {
                    AdaptiveSettingsCard(title = "Qualidade dos canais") {
                        Text(
                            "Cada canal abre na melhor qualidade dentro destes limites. Automática vai até Full HD.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LiveMaxQuality.entries.forEach { quality ->
                                AdaptiveChipButton(quality.label, state.prefs.liveMaxQuality == quality, { vm.setLiveMaxQuality(quality) })
                            }
                        }
                        Text("Velocidade da internet", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            DisplayPrefs.BANDWIDTH_OPTIONS.forEach { mbps ->
                                AdaptiveChipButton(
                                    if (mbps == 0) "Sem limite" else "$mbps Mb/s",
                                    state.prefs.liveBandwidthMbps == mbps,
                                    { vm.setLiveBandwidth(mbps) },
                                )
                            }
                        }
                    }
                }

                item(key = "adv_parental") {
                    AdaptiveSettingsCard(title = "Controle parental") {
                        val hasPin = state.parental.pinHash != null
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = vm::openCreatePinDialog) {
                                Text(if (hasPin) "Alterar PIN" else "Configurar PIN")
                            }
                            if (hasPin) {
                                OutlinedButton(onClick = {
                                    if (state.parentalUnlocked) vm.lockParentalNow() else vm.openVerifyPinDialog()
                                }) {
                                    Text(if (state.parentalUnlocked) "Bloquear agora" else "Desbloquear")
                                }
                            }
                        }
                        if (hasPin) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                AdaptiveChipButton(
                                    "Bloquear adulto: ${if (state.parental.lockAdult) "SIM" else "NÃO"}",
                                    state.parental.lockAdult,
                                    { vm.updateParental { it.copy(lockAdult = !it.lockAdult) } },
                                )
                                AdaptiveChipButton(
                                    "Proteger ajustes: ${if (state.parental.protectSettings) "SIM" else "NÃO"}",
                                    state.parental.protectSettings,
                                    { vm.updateParental { it.copy(protectSettings = !it.protectSettings) } },
                                )
                                AdaptiveChipButton(
                                    "Ocultar bloqueados: ${if (state.parental.hideLocked) "SIM" else "NÃO"}",
                                    state.parental.hideLocked,
                                    { vm.updateParental { it.copy(hideLocked = !it.hideLocked) } },
                                )
                            }
                        }
                    }
                }

                item(key = "adv_ua") {
                    AdaptiveSettingsCard(title = "User-Agent") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            UserAgentPreset.entries.forEach { preset ->
                                AdaptiveChipButton(
                                    preset.label.substringBefore(" "),
                                    state.userAgent == preset.value,
                                    { vm.onUserAgentPresetChange(preset) },
                                )
                            }
                        }
                        AdaptiveTextField(state.userAgent, vm::onUserAgentChange, "User-Agent personalizado")
                    }
                }

                item(key = "adv_privacy") {
                    AdaptiveSettingsCard(title = "Privacidade e cache") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = vm::clearHistory) { Text("Limpar histórico") }
                            OutlinedButton(onClick = vm::clearFavorites) { Text("Limpar favoritos") }
                            OutlinedButton(onClick = { scope.launch { vm.clearCatalogCache() } }) { Text("Limpar cache") }
                        }
                    }
                }
            }

            item(key = "set_about") {
                AdaptiveSettingsCard(title = "Sobre") {
                    Text("sXtream · Versão $versionName", fontWeight = FontWeight.Bold)
                    Text(
                        "Cliente nativo Xtream Codes em Kotlin Multiplatform + Compose + Media3.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                }
            }
        }

        if (state.pinDialogMode != PinDialogMode.NONE) {
            AdaptivePinDialog(
                title = if (state.pinDialogMode == PinDialogMode.CREATE) "Definir PIN parental" else "Digite o PIN parental",
                pin = state.pinInput,
                error = state.error,
                onPinChange = vm::onPinInputChange,
                onConfirm = { scope.launch { vm.submitPinDialog() } },
                onDismiss = vm::dismissPinDialog,
            )
        }
    }
}

@Composable
private fun AdaptiveSettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            content()
        }
    }
}

@Composable
private fun SettingsFact(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun statusText(info: AccountInfo): String = when (info.status) {
    AccountStatus.ACTIVE -> "Ativa"
    AccountStatus.EXPIRED -> "Vencida"
    AccountStatus.BANNED -> "Suspensa"
    AccountStatus.DISABLED -> "Desativada"
    AccountStatus.UNKNOWN -> info.statusLabel
}

private fun formatDate(millis: Long): String = SimpleDateFormat("dd/MM/yyyy", Locale.ROOT).format(Date(millis))

@Composable
private fun AdaptiveUpdateCard(updates: UpdateViewModel, versionName: String) {
    val card = updates.state.collectAsState().value.toCard()
    AdaptiveSettingsCard(title = "Atualização do app") {
        SettingsFact("Versão instalada", versionName)
        Text(card.message, fontSize = 13.sp)
        card.fraction?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth()) }
        card.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        if (card.available) {
            Button(onClick = updates::onAction, enabled = !card.busy) { Text(card.action) }
        } else {
            OutlinedButton(onClick = updates::onAction, enabled = !card.busy) { Text(card.action) }
        }
    }
}
