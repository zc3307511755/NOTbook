package app.superbook.notes.ui.splash

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.superbook.notes.ui.icons.SuperbookMark
import kotlinx.coroutines.delay

private const val SPLASH_MS = 2000L

@Composable
fun SplashGate(content: @Composable () -> Unit) {
    var showSplash by remember { mutableStateOf(true) }
    if (showSplash) {
        SplashScreen(onFinished = { showSplash = false })
    } else {
        content()
    }
}

@Composable
private fun SplashScreen(onFinished: () -> Unit) {
  var visible by remember { mutableStateOf(false) }
  val alpha by animateFloatAsState(
    targetValue = if (visible) 1f else 0f,
    animationSpec = tween(durationMillis = 600),
    label = "splashFade",
  )
  LaunchedEffect(Unit) {
    visible = true
    delay(SPLASH_MS)
    onFinished()
  }
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xFFF5F4F0))
      .clickable(
        indication = null,
        interactionSource = remember { MutableInteractionSource() },
        onClick = onFinished,
      ),
    contentAlignment = Alignment.Center,
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.alpha(alpha)) {
      SuperbookMark(size = 96.dp, ink = Color.Black, onInk = Color.White)
      Spacer(Modifier.height(20.dp))
      Text("Superbook", style = MaterialTheme.typography.headlineMedium, color = Color.Black)
      Spacer(Modifier.height(6.dp))
      Text("超级本", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF6B6B6B))
    }
  }
}