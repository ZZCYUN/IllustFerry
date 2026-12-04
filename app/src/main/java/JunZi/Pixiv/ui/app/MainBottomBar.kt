package JunZi.Pixiv.ui.app

import JunZi.Pixiv.AppScreen
import JunZi.Pixiv.ui.motion.PredictiveBackProgressState
import JunZi.Pixiv.ui.motion.sanitizeBackProgress
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

@Composable
internal fun MainBottomBar(
    current: AppScreen,
    onHome: () -> Unit,
    onSpotlight: () -> Unit,
    onSearch: () -> Unit,
    onMe: () -> Unit,
    modifier: Modifier = Modifier,
    predictiveTarget: AppScreen? = null,
    predictiveState: PredictiveBackProgressState? = null,
) {
    val effectiveCurrent by remember(current, predictiveTarget, predictiveState) {
        derivedStateOf {
            val p = predictiveState?.let { if (it.isActive) it.progress else 0f } ?: 0f
            if (predictiveTarget != null && p >= 0.32f) {
                predictiveTarget
            } else {
                current
            }
        }
    }
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = modifier,
    ) {
        NavigationBarItem(
            selected = effectiveCurrent == AppScreen.Home,
            onClick = onHome,
            icon = {
                Icon(
                    imageVector = Icons.Default.Home,
                    contentDescription = null,
                    modifier = if (predictiveTarget == AppScreen.Home && predictiveState != null) {
                        Modifier.graphicsLayer {
                            val p = if (predictiveState.isActive) {
                                sanitizeBackProgress(predictiveState.progress, fallback = 0f)
                            } else {
                                0f
                            }
                            val boost = if (p > 0.02f) 1f + 0.12f * p else 1f
                            scaleX = boost
                            scaleY = boost
                        }
                    } else {
                        Modifier
                    },
                )
            },
            label = { Text("首页") },
        )
        NavigationBarItem(
            selected = effectiveCurrent == AppScreen.Spotlight,
            onClick = onSpotlight,
            icon = { Icon(Icons.Default.Public, contentDescription = null) },
            label = { Text("特辑") },
        )
        NavigationBarItem(
            selected = effectiveCurrent == AppScreen.Search,
            onClick = onSearch,
            icon = { Icon(Icons.Default.Search, contentDescription = null) },
            label = { Text("发现") },
        )
        NavigationBarItem(
            selected = effectiveCurrent == AppScreen.Me || effectiveCurrent == AppScreen.Settings,
            onClick = onMe,
            icon = { Icon(Icons.Default.AccountCircle, contentDescription = null) },
            label = { Text("我的") },
        )
    }
}
