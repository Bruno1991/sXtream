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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saile.sxtream.core.model.AvatarId
import com.saile.sxtream.core.model.Profile
import com.saile.sxtream.feature.profiles.ProfilesViewModel
import com.saile.sxtream.ui.design.AvatarImage
import com.saile.sxtream.ui.design.SXtreamSpacing
import com.saile.sxtream.ui.design.SlatePalette
import kotlinx.coroutines.launch

@Composable
fun TvProfilesScreen(
    vm: ProfilesViewModel,
    onProfileSelected: () -> Unit,
) {
    val state by vm.state.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { vm.refresh() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SlatePalette.Slate900)
            .padding(horizontal = SXtreamSpacing.TvSafeHorizontal, vertical = SXtreamSpacing.TvSafeVertical),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // Apenas o nome sXtream no topo (sem logo)
            Text(
                text = "sXtream",
                color = SlatePalette.Slate50,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (state.managing) "Gerenciar perfis" else "Quem está assistindo?",
                color = SlatePalette.Slate100,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(28.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(state.profiles, key = { it.id }) { profile ->
                    TvCardSurface(
                        onClick = {
                            if (state.managing) {
                                vm.startEdit(profile)
                            } else {
                                if (vm.selectProfile(profile.id)) onProfileSelected()
                            }
                        },
                        selected = profile.id == state.activeProfile.id,
                        containerColor = SlatePalette.Slate800,
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp).width(126.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AvatarImage(
                                avatar = profile.avatar,
                                contentDescription = profile.name,
                                modifier = Modifier.size(104.dp),
                            )
                            Text(
                                text = profile.name,
                                color = SlatePalette.Slate50,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            )
                            if (profile.kids) {
                                Text(
                                    text = "INFANTIL",
                                    color = SlatePalette.Slate900,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .background(SlatePalette.Slate50, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            } else if (state.managing) {
                                Text(
                                    text = "Editar",
                                    color = SlatePalette.Slate100,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                }

                if (state.managing && state.canAddMore) {
                    item(key = "add_profile") {
                        TvCardSurface(onClick = vm::startCreate) {
                            Column(
                                modifier = Modifier.padding(14.dp).width(126.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Box(
                                    modifier = Modifier.size(104.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(text = "+", color = SlatePalette.Slate50, fontSize = 44.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.height(10.dp))
                                Text(text = "Novo perfil", color = SlatePalette.Slate100, fontSize = 15.sp)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(28.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                TvButton(
                    label = if (state.managing) "Concluir" else "Gerenciar perfis",
                    primary = state.managing,
                    onClick = { if (state.managing) vm.exitManage() else vm.requestManage() },
                )
            }
        }

        // Modal de PIN parental
        if (state.pinPromptVisible) {
            TvPinDialog(
                title = "Digite o PIN parental",
                pin = state.pinInput,
                error = state.error,
                onPinChange = vm::onPinChange,
                onConfirm = { scope.launch { if (vm.submitPin()) onProfileSelected() } },
                onDismiss = vm::dismissPin,
            )
        }

        // Modal de criação / edição de perfil
        if (state.creatingNew || state.editingProfile != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(SlatePalette.Slate900.copy(alpha = 0.88f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .background(SlatePalette.Slate800, RoundedCornerShape(16.dp))
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = if (state.editingProfile != null) "Editar perfil" else "Novo perfil",
                        color = SlatePalette.Slate50,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    TvTextField(
                        value = state.formName,
                        onValueChange = vm::onFormNameChange,
                        label = "Nome do perfil",
                    )
                    Text(
                        text = "Escolha o avatar",
                        color = SlatePalette.Slate100,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(AvatarId.entries, key = { it.name }) { avatar ->
                            TvCardSurface(
                                onClick = { vm.onFormAvatarChange(avatar) },
                                selected = state.formAvatar == avatar,
                            ) {
                                AvatarImage(
                                    avatar = avatar,
                                    contentDescription = avatar.name,
                                    modifier = Modifier.padding(6.dp).size(68.dp),
                                )
                            }
                        }
                    }

                    val editing = state.editingProfile
                    if (editing == null || editing.id != Profile.MAIN_ID) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            TvButton(
                                label = if (state.formKids) "Perfil infantil: SIM" else "Perfil infantil: NÃO",
                                selected = state.formKids,
                                onClick = { vm.onFormKidsChange(!state.formKids) },
                            )
                            Text(
                                text = "Exibe apenas conteúdo infantil e bloqueia adulto.",
                                color = SlatePalette.Slate100,
                                fontSize = 13.sp,
                            )
                        }
                    }

                    state.error?.let { err ->
                        Text(text = err, color = SlatePalette.Danger, fontSize = 14.sp)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        if (editing != null && editing.id != Profile.MAIN_ID) {
                            TvButton(
                                label = "Excluir perfil",
                                danger = true,
                                onClick = { vm.deleteProfile(editing.id) },
                            )
                        } else {
                            Spacer(Modifier.width(1.dp))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TvButton(label = "Cancelar", onClick = vm::cancelForm)
                            TvButton(label = "Salvar", primary = true, onClick = { vm.saveForm() })
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TvPinDialog(
    title: String,
    pin: String,
    error: String?,
    onPinChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SlatePalette.Slate900.copy(alpha = 0.88f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .background(SlatePalette.Slate800, RoundedCornerShape(16.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(text = title, color = SlatePalette.Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            TvTextField(
                value = pin,
                onValueChange = onPinChange,
                label = "PIN (4 a 8 dígitos)",
                isPassword = true,
            )
            error?.let { Text(text = it, color = SlatePalette.Danger, fontSize = 14.sp) }
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TvButton(label = "Cancelar", onClick = onDismiss)
                Spacer(Modifier.width(10.dp))
                TvButton(label = "Confirmar", primary = true, onClick = onConfirm)
            }
        }
    }
}
