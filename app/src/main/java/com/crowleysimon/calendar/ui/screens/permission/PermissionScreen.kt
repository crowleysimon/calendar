package com.crowleysimon.calendar.ui.screens.permission

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crowleysimon.calendar.R
import com.crowleysimon.calendar.ui.nav.AppController
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.family.ui.components.ScreenHeader
import com.crowleysimon.family.ui.input.numberedSemantics
import com.crowleysimon.family.ui.input.shortcutNumberFor

private enum class PermissionAction { GRANT, SETTINGS, EXIT }

@Composable
fun PermissionScreen(
    denied: Boolean,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
    onExit: () -> Unit,
    controller: AppController,
    modifier: Modifier = Modifier,
) {
    val owner = remember { Any() }
    DisposableEffect(controller) {
        controller.setKeyOverride(owner) { false }
        onDispose { controller.clearKeyOverride(owner) }
    }

    val actions = remember(denied) {
        if (denied) {
            listOf(PermissionAction.SETTINGS, PermissionAction.GRANT, PermissionAction.EXIT)
        } else {
            listOf(PermissionAction.GRANT, PermissionAction.EXIT)
        }
    }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val clamped = selected.coerceIn(0, actions.lastIndex)

    fun trigger(action: PermissionAction) {
        when (action) {
            PermissionAction.GRANT -> onRequest()
            PermissionAction.SETTINGS -> onOpenSettings()
            PermissionAction.EXIT -> onExit()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = stringResource(R.string.title_permission),
            subtitle = stringResource(R.string.permission_subtitle),
        )
        Text(
            text = stringResource(if (denied) R.string.permission_denied_body else R.string.permission_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
        Spacer(modifier = Modifier.height(4.dp))
        DpadList(
            items = actions,
            keyOf = { it.name },
            selectedIndex = clamped,
            onSelectedIndexChange = { selected = it },
            onConfirm = ::trigger,
            numberedItems = actions.size,
            modifier = Modifier.weight(1f),
        ) { item, focused ->
            val pos = actions.indexOf(item)
            val label = when (item) {
                PermissionAction.GRANT -> stringResource(R.string.permission_grant)
                PermissionAction.SETTINGS -> stringResource(R.string.permission_open_settings)
                PermissionAction.EXIT -> stringResource(R.string.permission_exit)
            }
            val shortcut = shortcutNumberFor(pos)
            FocusableRow(
                focused = focused,
                shortcutNumber = shortcut,
                hideShortcutSemantics = shortcut != null,
                onClick = { trigger(item) },
                modifier = Modifier.numberedSemantics(pos, label),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        HintBar(emptyList())
    }
}
