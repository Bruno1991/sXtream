package com.saile.sxtream.ui.adaptive

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.saile.sxtream.ui.design.SlatePalette

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdaptiveProfilesScreen(
    vm: ProfilesViewModel,
    onProfileSelected: () -> Unit,
) {
    val state by vm.state.collectAsState()
    LaunchedEffect(Unit) { vm.refresh() }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // Somente texto sXtream no topo (sem logo)
            Text(
                text = "sXtream",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (state.managing) "Gerenciar perfis" else "Quem está assistindo?",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.widthIn(max = 680.dp),
            ) {
                state.profiles.forEach { profile ->
                    val selected = profile.id == state.activeProfile.id
                    Surface(
                        modifier = Modifier
                            .width(124.dp)
                            .clickable {
                                if (state.managing) {
                                    vm.startEdit(profile)
                                } else {
                                    vm.selectProfile(profile.id)
                                    onProfileSelected()
                                }
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AvatarImage(
                                avatar = profile.avatar,
                                contentDescription = profile.name,
                                modifier = Modifier.size(92.dp),
                            )
                            Text(
                                text = profile.name,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center,
                            )
                            if (profile.kids) {
                                Text(
                                    text = "INFANTIL",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = SlatePalette.Slate900,
                                    modifier = Modifier
                                        .background(SlatePalette.Slate100, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            } else if (state.managing) {
                                Text("Editar", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                if (state.managing && state.canAddMore) {
                    Surface(
                        modifier = Modifier
                            .width(124.dp)
                            .clickable(onClick = vm::startCreate),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
                                Text("+", fontSize = 38.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text("Novo perfil", fontSize = 14.sp)
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            OutlinedButton(onClick = { if (state.managing) vm.exitManage() else vm.requestManage() }) {
                Text(if (state.managing) "Concluir" else "Gerenciar perfis")
            }
        }

        if (state.pinPromptVisible) {
            AdaptivePinDialog(
                title = "Digite o PIN do perfil principal",
                pin = state.pinInput,
                error = state.error,
                onPinChange = vm::onPinChange,
                onConfirm = vm::submitPin,
                onDismiss = vm::dismissPin,
            )
        }

        if (state.creatingNew || state.editingProfile != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(SlatePalette.Slate900.copy(alpha = 0.85f))
                    .clickable(enabled = false) {},
                contentAlignment = Alignment.Center,
            ) {
                Card(
                    modifier = Modifier
                        .padding(16.dp)
                        .widthIn(max = 520.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = if (state.editingProfile != null) "Editar perfil" else "Novo perfil",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        AdaptiveTextField(
                            value = state.formName,
                            onValueChange = vm::onFormNameChange,
                            label = "Nome do perfil",
                        )
                        Text("Escolha o avatar", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(AvatarId.entries, key = { it.name }) { avatar ->
                                Surface(
                                    modifier = Modifier.clickable { vm.onFormAvatarChange(avatar) },
                                    shape = RoundedCornerShape(12.dp),
                                    border = if (state.formAvatar == avatar) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                                ) {
                                    AvatarImage(
                                        avatar = avatar,
                                        contentDescription = avatar.name,
                                        modifier = Modifier.padding(4.dp).size(64.dp),
                                    )
                                }
                            }
                        }

                        val editing = state.editingProfile
                        if (editing == null || editing.id != Profile.MAIN_ID) {
                            AdaptiveChipButton(
                                label = if (state.formKids) "Perfil infantil: SIM" else "Perfil infantil: NÃO",
                                selected = state.formKids,
                                onClick = { vm.onFormKidsChange(!state.formKids) },
                            )
                        }

                        state.error?.let { Text(it, color = SlatePalette.Danger, fontSize = 13.sp) }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            if (editing != null && editing.id != Profile.MAIN_ID) {
                                Button(
                                    onClick = { vm.deleteProfile(editing.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = SlatePalette.Danger),
                                ) { Text("Excluir") }
                            } else {
                                Spacer(Modifier.width(1.dp))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = vm::cancelForm) { Text("Cancelar") }
                                Button(onClick = { vm.saveForm() }) { Text("Salvar") }
                            }
                        }
                    }
                }
            }
        }
    }
}
