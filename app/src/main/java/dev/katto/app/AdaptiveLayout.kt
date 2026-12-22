package dev.katto.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal val LocalKattoNarrowWindow = staticCompositionLocalOf { false }
internal val LocalKattoShortWindow = staticCompositionLocalOf { false }
internal val kattoTabIcons = mapOf("Resumo" to "dashboard", "Extrato" to "receipt", "Agenda" to "calendar", "Planejar" to "pig")

@Composable
internal fun KattoAdaptiveFrame(
    rail: (@Composable () -> Unit)? = null,
    content: @Composable (usesRail: Boolean) -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        contentAlignment = Alignment.TopCenter,
    ) {
        val short = maxHeight < 480.dp
        val usesRail = rail != null && maxWidth >= 600.dp && maxHeight >= 360.dp && short
        CompositionLocalProvider(
            LocalKattoNarrowWindow provides (maxWidth < 360.dp),
            LocalKattoShortWindow provides short,
        ) {
            Row(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                if (usesRail) rail?.invoke()
                Box(Modifier.weight(1f)) { content(usesRail) }
            }
        }
    }
}

@Composable
internal fun KattoNavigationRail(tabs: List<String>, selected: String, onSelect: (String) -> Unit) {
    NavigationRail(containerColor = MaterialTheme.colorScheme.background) {
        tabs.forEach { tab ->
            NavigationRailItem(
                selected = selected == tab,
                onClick = { onSelect(tab) },
                icon = { Icon(kattoIconVector(kattoTabIcons[tab] ?: "grid"), contentDescription = null) },
                label = { Text(tab, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.kattoFocusRing(CircleShape),
                colors = NavigationRailItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.primary,
                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        }
    }
}
