package com.crowleysimon.calendar.ui.screens.licences

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import com.crowleysimon.calendar.R
import com.crowleysimon.calendar.data.Licenses
import com.crowleysimon.calendar.ui.nav.AppController
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.family.ui.components.ScreenHeader

@Composable
fun LicencesScreen(
    controller: AppController,
    modifier: Modifier = Modifier,
) {
    val owner = remember { Any() }
    DisposableEffect(controller) {
        controller.setKeyOverride(owner) { false }
        onDispose { controller.clearKeyOverride(owner) }
    }

    val items = Licenses.all
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val clamped = selected.coerceIn(0, maxOf(0, items.lastIndex))

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = stringResource(R.string.title_licences))
        DpadList(
            items = items,
            keyOf = { it.groupPrefix },
            selectedIndex = clamped,
            onSelectedIndexChange = { selected = it },
            onConfirm = { /* Read-only licences list */ },
            modifier = Modifier.weight(1f),
        ) { entry, focused ->
            FocusableRow(focused = focused) {
                Text(
                    text = stringResource(entry.nameRes),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(entry.licenceRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        HintBar(emptyList())
    }
}
