@file:OptIn(ExperimentalFoundationApi::class)

package com.saile.sxtream.ui.tv

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

@Composable
fun TvSettingsScreen(
    vm: SettingsViewModel,
    updates: UpdateViewModel?,
    versionName: String,
    onOpenProfiles: () -> Unit,
    onLoggedOut: () -> Unit,
) {
    val state by vm.state.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { vm.refresh() }
    val picker = rememberTextFilePicker(vm::backupContent, vm::onBackupSaved) { scope.launch { vm.restoreBackup(it) } }
    LaunchedEffect(state.backupRequest) {
        when (state.backupRequest) {
            BackupRequest.SAVE -> vm.onBackupPicker(picker.save(BACKUP_FILE_NAME))
            BackupRequest.OPEN -> vm.onBackupPicker(picker.open())
            null -> Unit
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalBringIntoViewSpec provides CenterLockedBringIntoViewSpec) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().dpadRepeatThrottle(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                // 1. Perfis (primeiro bloco, para não abrir teclado ao entrar em Configurações)
                item(key = "sec_profiles") {
                    SettingsCard(title = "Perfis") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AvatarImage(
                                    avatar = state.activeProfile.avatar,
                                    contentDescription = state.activeProfile.name,
                                    modifier = Modifier.size(48.dp),
                                )
                                Column {
                                    Text(
                                        text = "Perfil ativo: ${state.activeProfile.name}",
                                        color = SlatePalette.Slate50,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "${state.profiles.size} perfil(is) configurado(s)",
                                        color = SlatePalette.Slate100,
                                        fontSize = 13.sp,
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                TvButton(
                                    label = if (state.syncingLan) "Sincronizando..." else "Sincronizar na LAN",
                                    enabled = !state.syncingLan,
                                    onClick = vm::syncLanNow,
                                )
                                TvButton(label = "Trocar ou gerenciar perfis", primary = true, onClick = onOpenProfiles)
                            }
                        }
                        state.syncStatus?.let { status ->
                            Text(text = status, color = SlatePalette.Slate100, fontSize = 13.sp)
                        }
                    }
                }

                if (updates != null) {
                    item(key = "sec_update") { TvUpdateCard(updates, versionName) }
                }

                item(key = "sec_guide") {
                    SettingsCard(title = "Guia de programação") {
                        Text(state.guideStatus, color = SlatePalette.Slate100, fontSize = 13.sp)
                        val enabled = state.prefs.guideEnabled
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TvButton(
                                label = "Guia completo: ${if (enabled) "SIM" else "NÃO"}",
                                selected = enabled,
                                onClick = { vm.setGuideEnabled(!enabled) },
                            )
                            if (enabled) {
                                TvButton(
                                    label = if (state.refreshingGuide) "Baixando o guia..." else "Atualizar guia agora",
                                    enabled = !state.refreshingGuide,
                                    onClick = vm::refreshGuideNow,
                                )
                            }
                        }
                        if (enabled) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DisplayPrefs.GUIDE_HOURS_OPTIONS.forEach { hours ->
                                    TvButton("A cada $hours h", selected = state.prefs.guideHours == hours, onClick = { vm.setGuideHours(hours) })
                                }
                            }
                        }
                    }
                }

                item(key = "sec_backup") {
                    SettingsCard(title = "Backup dos favoritos") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TvButton(label = "Salvar em arquivo", onClick = { vm.requestBackup(BackupRequest.SAVE) })
                            TvButton(label = "Restaurar de arquivo", onClick = { vm.requestBackup(BackupRequest.OPEN) })
                        }
                        state.backupStatus?.let { Text(it, color = SlatePalette.Slate100, fontSize = 13.sp) }
                    }
                }

                // 2. Dados Xtream (Testar e salvar ao lado de Sair)
                item(key = "sec_xtream") {
                    SettingsCard(title = "Dados Xtream") {
                        TvTextField(
                            value = state.server,
                            onValueChange = vm::onServerChange,
                            label = "Servidor ou link M3U",
                        )
                        TvTextField(
                            value = state.backupServers,
                            onValueChange = vm::onBackupServersChange,
                            label = "DNS reservas (opcional, separados por vírgula)",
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
                        state.accountInfo?.let { info ->
                            Text(
                                text = "Status: ${info.statusLabel} · Conexões: ${info.activeConnections}/${info.maxConnections}",
                                color = SlatePalette.Slate100,
                                fontSize = 13.sp,
                            )
                        }
                        state.feedback?.let { Text(it, color = SlatePalette.Success, fontSize = 13.sp) }
                        state.error?.let { Text(it, color = SlatePalette.Danger, fontSize = 13.sp) }

                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TvButton(
                                label = if (state.testing) "Validando..." else "Testar e salvar",
                                primary = true,
                                enabled = !state.testing,
                                onClick = { scope.launch { vm.testAndSaveAccount() } },
                            )
                            TvButton(
                                label = "Sair",
                                danger = true,
                                onClick = {
                                    scope.launch {
                                        vm.logout()
                                        onLoggedOut()
                                    }
                                },
                            )
                        }
                    }
                }

                // 3. Compartimento recolhível Avançado (Reprodução, Controle Parental, User-Agent, Privacidade)
                item(key = "sec_advanced_toggle") {
                    TvCardSurface(onClick = vm::toggleAdvanced, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text("Avançado", color = SlatePalette.Slate50, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    "Reprodução, controle parental, User-Agent e privacidade",
                                    color = SlatePalette.Slate100,
                                    fontSize = 13.sp,
                                )
                            }
                            Text(
                                text = if (state.advancedExpanded) "Recolher ▲" else "Expandir ▼",
                                color = SlatePalette.Slate50,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                if (state.advancedExpanded) {
                    item(key = "adv_playback") {
                        SettingsCard(title = "Reprodução") {
                            Text("Formato preferido de canais ao vivo", color = SlatePalette.Slate100, fontSize = 13.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TvButton(
                                    label = "MPEG-TS (.ts)",
                                    selected = state.prefs.liveFormat == LiveFormat.TS,
                                    onClick = { vm.setLiveFormat(LiveFormat.TS) },
                                )
                                TvButton(
                                    label = "HLS (.m3u8)",
                                    selected = state.prefs.liveFormat == LiveFormat.M3U8,
                                    onClick = { vm.setLiveFormat(LiveFormat.M3U8) },
                                )
                            }
                            Text("Visualização padrão", color = SlatePalette.Slate100, fontSize = 13.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TvButton(
                                    label = "Grade",
                                    selected = state.prefs.vodViewMode == ViewMode.GRID,
                                    onClick = { vm.setDefaultViewMode(ViewMode.GRID) },
                                )
                                TvButton(
                                    label = "Lista",
                                    selected = state.prefs.vodViewMode == ViewMode.LIST,
                                    onClick = { vm.setDefaultViewMode(ViewMode.LIST) },
                                )
                            }
                            Text("Ordenação padrão", color = SlatePalette.Slate100, fontSize = 13.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TvButton("Painel", selected = state.prefs.sortOrder == SortOrder.PANEL, onClick = { vm.setSortOrder(SortOrder.PANEL) })
                                TvButton("A–Z", selected = state.prefs.sortOrder == SortOrder.NAME, onClick = { vm.setSortOrder(SortOrder.NAME) })
                                TvButton("Recentes", selected = state.prefs.sortOrder == SortOrder.RECENT, onClick = { vm.setSortOrder(SortOrder.RECENT) })
                            }
                        }
                    }

                    item(key = "adv_quality") {
                        SettingsCard(title = "Qualidade dos canais") {
                            Text(
                                "Cada canal abre na melhor qualidade dentro destes limites. Automática vai até Full HD.",
                                color = SlatePalette.Slate100,
                                fontSize = 13.sp,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                LiveMaxQuality.entries.forEach { quality ->
                                    TvButton(quality.label, selected = state.prefs.liveMaxQuality == quality, onClick = { vm.setLiveMaxQuality(quality) })
                                }
                            }
                            Text("Velocidade da internet", color = SlatePalette.Slate100, fontSize = 13.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DisplayPrefs.BANDWIDTH_OPTIONS.forEach { mbps ->
                                    TvButton(
                                        label = if (mbps == 0) "Sem limite" else "$mbps Mb/s",
                                        selected = state.prefs.liveBandwidthMbps == mbps,
                                        onClick = { vm.setLiveBandwidth(mbps) },
                                    )
                                }
                            }
                        }
                    }

                    item(key = "adv_parental") {
                        SettingsCard(title = "Controle parental") {
                            val hasPin = state.parental.pinHash != null
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TvButton(
                                    label = if (hasPin) "Alterar PIN" else "Configurar PIN",
                                    primary = !hasPin,
                                    onClick = vm::openCreatePinDialog,
                                )
                                if (hasPin) {
                                    TvButton(
                                        label = if (state.parentalUnlocked) "Bloquear agora" else "Desbloquear temporariamente",
                                        onClick = {
                                            if (state.parentalUnlocked) vm.lockParentalNow() else vm.openVerifyPinDialog()
                                        },
                                    )
                                }
                            }
                            if (hasPin) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TvButton(
                                        label = "Bloquear adulto: ${if (state.parental.lockAdult) "SIM" else "NÃO"}",
                                        selected = state.parental.lockAdult,
                                        onClick = { vm.updateParental { it.copy(lockAdult = !it.lockAdult) } },
                                    )
                                    TvButton(
                                        label = "Proteger ajustes: ${if (state.parental.protectSettings) "SIM" else "NÃO"}",
                                        selected = state.parental.protectSettings,
                                        onClick = { vm.updateParental { it.copy(protectSettings = !it.protectSettings) } },
                                    )
                                    TvButton(
                                        label = "Ocultar bloqueados: ${if (state.parental.hideLocked) "SIM" else "NÃO"}",
                                        selected = state.parental.hideLocked,
                                        onClick = { vm.updateParental { it.copy(hideLocked = !it.hideLocked) } },
                                    )
                                }
                            }
                        }
                    }

                    item(key = "adv_user_agent") {
                        SettingsCard(title = "User-Agent") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                UserAgentPreset.entries.forEach { preset ->
                                    TvButton(
                                        label = preset.label.substringBefore(" "),
                                        selected = state.userAgent == preset.value,
                                        onClick = { vm.onUserAgentPresetChange(preset) },
                                    )
                                }
                            }
                            TvTextField(
                                value = state.userAgent,
                                onValueChange = vm::onUserAgentChange,
                                label = "User-Agent personalizado",
                            )
                        }
                    }

                    item(key = "adv_privacy") {
                        SettingsCard(title = "Privacidade e cache") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TvButton(label = "Limpar histórico", onClick = vm::clearHistory)
                                TvButton(label = "Limpar favoritos", onClick = vm::clearFavorites)
                                TvButton(label = "Limpar cache do catálogo", onClick = { scope.launch { vm.clearCatalogCache() } })
                            }
                        }
                    }
                }

                // 4. Sobre (somente texto sXtream, sem logo)
                item(key = "sec_about") {
                    SettingsCard(title = "Sobre") {
                        Text("sXtream · Versão $versionName", color = SlatePalette.Slate50, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Cliente nativo Xtream Codes em Kotlin Multiplatform + Compose for TV + Media3 ExoPlayer.",
                            color = SlatePalette.Slate100,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        }

        if (state.pinDialogMode != PinDialogMode.NONE) {
            TvPinDialog(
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
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SlatePalette.Slate800, RoundedCornerShape(14.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text = title, color = SlatePalette.Slate50, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
private fun TvUpdateCard(updates: UpdateViewModel, versionName: String) {
    val card = updates.state.collectAsState().value.toCard()
    SettingsCard(title = "Atualização do app") {
        Text("Versão instalada: $versionName", color = SlatePalette.Slate100, fontSize = 13.sp)
        Text(card.message, color = SlatePalette.Slate50, fontSize = 15.sp)
        card.fraction?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth()) }
        card.error?.let { Text(it, color = SlatePalette.Danger, fontSize = 14.sp) }
        TvButton(label = card.action, primary = card.available, enabled = !card.busy, onClick = updates::onAction)
    }
}
