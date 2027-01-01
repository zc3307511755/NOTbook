package app.superbook.notes.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.superbook.notes.ui.icons.IconBack
import app.superbook.notes.ui.icons.IconCompose
import app.superbook.notes.ui.theme.FrostedFill
import app.superbook.notes.ui.theme.Ink

@Composable
fun FrostedCircleButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    content: @Composable () -> Unit,
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val fill = if (dark) Color.White.copy(alpha = 0.12f) else FrostedFill
    Surface(
        modifier = modifier
            .size(size)
            .shadow(4.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.06f), spotColor = Color.Black.copy(alpha = 0.08f))
            .semantics { this.contentDescription = contentDescription }
            .pressClickable(onClick = onClick),
        shape = CircleShape,
        color = fill,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
fun BlackPlusButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .size(58.dp)
            .shadow(6.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.10f), spotColor = Color.Black.copy(alpha = 0.12f))
            .semantics { this.contentDescription = contentDescription }
            .pressClickable(onClick = onClick),
        shape = CircleShape,
        color = Ink,
        shadowElevation = 0.dp,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            IconCompose(tint = Color.White)
        }
    }
}

@Composable
fun LargeScreenTitle(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        title,
        modifier = modifier.padding(horizontal = 22.dp, vertical = 6.dp),
        style = MaterialTheme.typography.displayLarge.copy(
            fontWeight = FontWeight.Bold,
            fontSize = 34.sp,
            lineHeight = 41.sp,
            color = MaterialTheme.colorScheme.onBackground,
        ),
        maxLines = 2,
    )
}

@Composable
fun HomeActionRow(
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    searchIcon: @Composable () -> Unit,
    settingsIcon: @Composable () -> Unit,
    onCalendar: (() -> Unit)? = null,
    onFavorites: (() -> Unit)? = null,
    onRecent: (() -> Unit)? = null,
    calendarIcon: (@Composable () -> Unit)? = null,
    favoritesIcon: (@Composable () -> Unit)? = null,
    recentIcon: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 18.dp, top = 8.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onRecent != null && recentIcon != null) {
            FrostedCircleButton(onClick = onRecent, contentDescription = "最近打开") { recentIcon() }
            Spacer(Modifier.width(10.dp))
        }
        if (onCalendar != null && calendarIcon != null) {
            FrostedCircleButton(onClick = onCalendar, contentDescription = "日历") { calendarIcon() }
            Spacer(Modifier.width(10.dp))
        }
        if (onFavorites != null && favoritesIcon != null) {
            FrostedCircleButton(onClick = onFavorites, contentDescription = "收藏") { favoritesIcon() }
            Spacer(Modifier.width(10.dp))
        }
        FrostedCircleButton(onClick = onSearch, contentDescription = "搜索") { searchIcon() }
        Spacer(Modifier.width(10.dp))
        FrostedCircleButton(onClick = onSettings, contentDescription = "设置") { settingsIcon() }
    }
}

@Composable
fun PillTabBar(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val fill = if (dark) Color(0xE61C1C1E) else Color(0xF2FFFFFF)
    Row(
        modifier
            .heightIn(min = 64.dp)
            .shadow(6.dp, RoundedCornerShape(32.dp), ambientColor = Color.Black.copy(alpha = 0.06f), spotColor = Color.Black.copy(alpha = 0.08f))
            .clip(RoundedCornerShape(32.dp))
            .background(fill)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
        content = content,
    )
}

@Composable
fun PillTabItem(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable (Color) -> Unit,
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val selectedFill = if (dark) Color.White.copy(alpha = 0.16f) else Color.White
    val tint = when {
        selected && !dark -> Ink
        selected -> Color.White
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        modifier
            .clip(RoundedCornerShape(26.dp))
            .background(if (selected) selectedFill else Color.Transparent)
            .pressClickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        icon(tint)
        Text(
            label,
            color = tint,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
            maxLines = 2,
        )
    }
}

@Composable
fun HomeBottomBar(
    plusDescription: String,
    onPlus: () -> Unit,
    tabs: @Composable RowScope.() -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PillTabBar(Modifier.weight(1f), content = tabs)
        Spacer(Modifier.width(12.dp))
        BlackPlusButton(onClick = onPlus, contentDescription = plusDescription)
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PaperCard(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surface,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Surface(
        modifier = modifier
            .shadow(2.dp, shape, ambientColor = Color.Black.copy(alpha = 0.04f), spotColor = Color.Black.copy(alpha = 0.06f))
            .then(
                when {
                    onClick != null && onLongClick != null -> Modifier.combinedClickable(
                        onClick = onClick,
                        onLongClick = onLongClick,
                    )
                    onClick != null -> Modifier.pressClickable(onClick = onClick)
                    else -> Modifier
                },
            ),
        shape = shape,
        color = color,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Column(content = content)
    }
}

@Composable
fun SecondaryScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    floating: (@Composable () -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    Box(
        modifier
            .fillMaxSize()
            .background(appScreenBackground()),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FrostedCircleButton(onClick = onBack, contentDescription = "返回") {
                    IconBack(tint = MaterialTheme.colorScheme.onBackground)
                }
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically, content = actions)
            }
            LargeScreenTitle(title, Modifier.padding(top = 10.dp, bottom = 8.dp))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                content(PaddingValues(bottom = 16.dp))
            }
        }
        if (floating != null) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(20.dp),
            ) {
                floating()
            }
        }
    }
}

val ZeroInsets = WindowInsets(0, 0, 0, 0)
