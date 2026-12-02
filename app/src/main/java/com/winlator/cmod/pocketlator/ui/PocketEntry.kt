package com.winlator.cmod.pocketlator.ui

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.winlator.cmod.R
import com.winlator.cmod.container.Shortcut

/** Shortcut of the game detail page, provided by GameDetailComposeHost (PocketLator hook). */
val LocalPocketShortcut = staticCompositionLocalOf<Shortcut?> { null }

/** "Optimise" button on the game detail page. */
@Composable
fun PocketOptimizeButton(modifier: Modifier = Modifier) {
    val shortcut = LocalPocketShortcut.current ?: return
    val context = LocalContext.current
    FilledTonalButton(
        onClick = {
            context.startActivity(Intent(context, PocketGameActivity::class.java)
                .putExtra("container_id", shortcut.container.id)
                .putExtra("shortcut_path", shortcut.file.path))
        },
        modifier = modifier.fillMaxWidth().heightIn(min = 44.dp)
    ) {
        Icon(Icons.Outlined.Tune, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.pl_optimize_button))
    }
}
