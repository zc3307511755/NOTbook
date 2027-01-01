package app.superbook.notes.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.superbook.notes.domain.AccessibilityCopy
import app.superbook.notes.domain.TagColors

@Composable
fun TagChip(
    name: String,
    colorId: String?,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val option = TagColors.option(colorId)
    val accent = option?.let { Color(it.argb) }
    val background = accent?.copy(alpha = 0.16f) ?: MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    val border = accent ?: MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val label = buildString {
        if (selected) {
            append(AccessibilityCopy.selectedCue())
            append(' ')
        }
        append('#')
        append(name)
    }
    Row(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(background)
            .border(1.dp, border, RoundedCornerShape(16.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .semantics {
                contentDescription = AccessibilityCopy.chipContentDescription(name, selected)
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (accent != null) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
        }
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun TagColorDot(
    colorId: String?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val option = TagColors.option(colorId)
    val fill = option?.let { Color(it.argb) } ?: MaterialTheme.colorScheme.outline
    val label = option?.label ?: TagColors.NONE_LABEL
    Box(
        modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(fill)
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                shape = CircleShape,
            )
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = AccessibilityCopy.chipContentDescription(label, selected)
            },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Text(AccessibilityCopy.selectedCue(), color = Color.White, style = MaterialTheme.typography.labelSmall)
        }
    }
}
