package app.superbook.notes.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun SearchBarField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "搜索标题、正文或笔记本",
    readOnly: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val field = @Composable {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(placeholder) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = "搜索") },
            singleLine = true,
            readOnly = readOnly,
            enabled = onClick == null,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                disabledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                disabledTextColor = MaterialTheme.colorScheme.onSurface,
                disabledPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        )
    }
    if (onClick != null) {
        GlassSurface(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), onClick = onClick, shadow = 4.dp) {
            BoxPad { field() }
        }
    } else {
        GlassSurface(modifier.fillMaxWidth(), shadow = 4.dp) {
            BoxPad { field() }
        }
    }
}

@Composable
private fun BoxPad(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(Modifier.padding(6.dp)) { content() }
}
