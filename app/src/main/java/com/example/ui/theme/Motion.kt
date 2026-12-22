package com.example.ui.theme

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

object KuroMotion {
    const val DurationMs = 220
    const val HiddenHintMs = 2200L
}

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}

@Composable
fun AnimatedOverlay(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable AnimatedVisibilityScope.() -> Unit,
) {
    val reduced = rememberReducedMotion()
    val enter: EnterTransition = if (reduced) {
        fadeIn(tween(0))
    } else {
        fadeIn(tween(KuroMotion.DurationMs)) + slideInVertically(tween(KuroMotion.DurationMs)) { -it / 10 }
    }
    val exit: ExitTransition = if (reduced) {
        fadeOut(tween(0))
    } else {
        fadeOut(tween(KuroMotion.DurationMs)) + slideOutVertically(tween(KuroMotion.DurationMs)) { -it / 10 }
    }
    AnimatedVisibility(visible = visible, modifier = modifier, enter = enter, exit = exit, content = content)
}
