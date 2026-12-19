package com.saile.sxtream.ui.design

import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.saile.sxtream.core.model.AvatarId
import com.saile.sxtream.ui.design.resources.Res
import com.saile.sxtream.ui.design.resources.avatar_astronaut
import com.saile.sxtream.ui.design.resources.avatar_cactus
import com.saile.sxtream.ui.design.resources.avatar_capybara
import com.saile.sxtream.ui.design.resources.avatar_cat
import com.saile.sxtream.ui.design.resources.avatar_cheetah
import com.saile.sxtream.ui.design.resources.avatar_dinosaur
import com.saile.sxtream.ui.design.resources.avatar_gorilla
import com.saile.sxtream.ui.design.resources.avatar_hannya
import com.saile.sxtream.ui.design.resources.avatar_zombie
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

fun AvatarId.drawableResource(): DrawableResource = when (this) {
    AvatarId.ASTRONAUT -> Res.drawable.avatar_astronaut
    AvatarId.CACTUS -> Res.drawable.avatar_cactus
    AvatarId.CAPYBARA -> Res.drawable.avatar_capybara
    AvatarId.CAT -> Res.drawable.avatar_cat
    AvatarId.CHEETAH -> Res.drawable.avatar_cheetah
    AvatarId.DINOSAUR -> Res.drawable.avatar_dinosaur
    AvatarId.GORILLA -> Res.drawable.avatar_gorilla
    AvatarId.HANNYA -> Res.drawable.avatar_hannya
    AvatarId.ZOMBIE -> Res.drawable.avatar_zombie
}

/**
 * Exibe somente a arte do avatar (sem fundo colorido selecionável).
 */
@Composable
fun AvatarImage(
    avatar: AvatarId,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
) {
    Image(
        painter = painterResource(avatar.drawableResource()),
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier.clip(shape),
    )
}
