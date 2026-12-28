package app.superbook.notes.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    tonal: Color = MaterialTheme.colorScheme.surface,
    shadow: Dp = 10.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val fill = if (dark) tonal.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.78f)
    val stroke = if (dark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.86f)
    val interaction = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .clip(shape)
            .then(
                if (onClick != null) {
                    Modifier
                        .pressFeedback(interaction)
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Button,
                            onClick = onClick,
                        )
                } else {
                    Modifier
                },
            ),
        shape = shape,
        color = fill,
        border = BorderStroke(1.dp, stroke),
        shadowElevation = shadow,
        tonalElevation = 0.dp,
    ) {
        Box(content = content)
    }
}

@Composable
fun Modifier.pressFeedback(
    interaction: MutableInteractionSource = remember { MutableInteractionSource() },
): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = if (pressed) {
            tween(durationMillis = 90)
        } else {
            spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMedium)
        },
        label = "pressScale",
    )
    val depth by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = if (pressed) tween(90) else spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "pressDepth",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale * depth
    }
}

@Composable
fun Modifier.pressClickable(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    return this
        .pressFeedback(interaction)
        .clickable(enabled = enabled, interactionSource = interaction, indication = null, onClick = onClick)
}

internal fun Color.luminance(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue
