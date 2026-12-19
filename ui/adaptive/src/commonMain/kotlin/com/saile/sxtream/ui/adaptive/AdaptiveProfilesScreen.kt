package com.saile.sxtream.ui.adaptive

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saile.sxtream.core.model.AvatarId
import com.saile.sxtream.core.model.Profile
import com.saile.sxtream.feature.profiles.ProfilesViewModel
import com.saile.sxtream.ui.design.AvatarImage
import com.saile.sxtream.ui.design.SlatePalette
import com.saile.sxtream.ui.design.SxIcons
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdaptiveProfilesScreen(
    vm: ProfilesViewModel,
    onProfileSelected: () -> Unit,
) {
    val state by vm.state.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { vm.refresh() }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            AdaptiveBrand()
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (state.managing) "Gerenciar perfis" else "Quem está assistindo?",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.widthIn(max = 680.dp),
            ) {
                state.profiles.forEach { profile ->
                    ProfileTile(
                        name = profile.name,
                        detail = when {
                            state.managing -> "Editar"
                            profile.kids -> "Infantil"
                            else -> ""
                        },
                        active = profile.id == state.activeProfile.id,
                        onClick = {
                            if (state.managing) {
                                vm.startEdit(profile)
                            } else {
                                if (vm.selectProfile(profile.id)) onProfileSelected()
                            }
                        },
                    ) {
                        AvatarImage(profile.avatar, null, Modifier.fillMaxSize(), shape = CircleShape)
                    }
                }

                if (state.canAddMore) {
                    ProfileTile(
                        name = "Novo perfil",
                        detail = "",
                        active = false,
                        onClick = {
                            // Com PIN parental, requestManage pede o PIN antes de liberar a criação.
                            if (!vm.state.value.managing) vm.requestManage()
                            if (vm.state.value.managing) vm.startCreate()
                        },
                    ) {
                        Icon(SxIcons.Plus, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(34.dp))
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
                title = "Digite o PIN parental",
                pin = state.pinInput,
                error = state.error,
                onPinChange = vm::onPinChange,
                onConfirm = { scope.launch { if (vm.submitPin()) onProfileSelected() } },
                onDismiss = vm::dismissPin,
            )
        }

        if (state.creatingNew || state.editingProfile != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.75f))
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
                                    shape = CircleShape,
                                    border = if (state.formAvatar == avatar) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                                ) {
                                    AvatarImage(
                                        avatar = avatar,
                                        contentDescription = avatar.name,
                                        modifier = Modifier.padding(4.dp).size(64.dp),
                                        shape = CircleShape,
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

@Composable
private fun ProfileTile(
    name: String,
    detail: String,
    active: Boolean,
    onClick: () -> Unit,
    picture: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(100.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                    .then(if (active) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier),
                contentAlignment = Alignment.Center,
            ) { picture() }
            if (active) {
                Icon(
                    SxIcons.Check,
                    "Perfil atual",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                        .padding(4.dp)
                        .size(16.dp),
                )
            }
        }
        Text(name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(detail, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
