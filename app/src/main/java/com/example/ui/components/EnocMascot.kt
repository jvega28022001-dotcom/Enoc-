package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R

/**
 * Enoc's signature mascot: an open gilded manuscript, ornate quill feather, and
 * dark bronze inkwell expressing history, legacy, and scholarly research.
 * Rendered asynchronously with Coil (`AsyncImage`) per performance guidelines.
 */
@Composable
fun EnocMascotAvatar(
    size: Dp,
    modifier: Modifier = Modifier,
    showHalo: Boolean = true,
    animateFloat: Boolean = true,
    isActiveThinking: Boolean = false,
) {
    val gold = MaterialTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "enoc_mascot_idle")

    val floatOffsetDp by if (animateFloat) {
        transition.animateFloat(
            initialValue = -1.5f,
            targetValue = 1.5f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (isActiveThinking) 1200 else 3200,
                    easing = FastOutSlowInEasing,
                ),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "mascot_float",
        )
    } else {
        androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    }

    val haloAlpha by if (showHalo) {
        transition.animateFloat(
            initialValue = if (isActiveThinking) 0.28f else 0.14f,
            targetValue = if (isActiveThinking) 0.52f else 0.28f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (isActiveThinking) 1000 else 2800,
                    easing = FastOutSlowInEasing,
                ),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "mascot_halo",
        )
    } else {
        androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_enoc_mascot_1798823775316)
    } else {
        null
    }

    val haloSize = if (showHalo) size + (size * 0.22f) else size

    Box(
        modifier = modifier
            .size(haloSize)
            .offset(y = floatOffsetDp.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (showHalo) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                gold.copy(alpha = haloAlpha),
                                gold.copy(alpha = haloAlpha * 0.25f),
                                Color.Transparent,
                            ),
                        ),
                        shape = CircleShape,
                    ),
            )
        }
        Surface(
            shape = CircleShape,
            color = Color(0xFF0B0B0D),
            border = BorderStroke(
                width = if (size >= 80.dp) 1.4.dp else 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        gold.copy(alpha = 0.85f),
                        gold.copy(alpha = 0.35f),
                        gold.copy(alpha = 0.72f),
                    ),
                ),
            ),
            shadowElevation = if (size >= 80.dp) 8.dp else 2.dp,
            modifier = Modifier
                .size(size)
                .padding(1.dp),
        ) {
            AsyncImage(
                model = R.drawable.img_enoc_mascot_1798823775316,
                contentDescription = "Mascota de Enoc: manuscrito abierto, pluma y tintero",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
            )
        }
    }
}
