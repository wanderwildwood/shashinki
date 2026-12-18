package com.wanderwildwood.shashinki.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mudita.mmd.components.text.TextMMD
import com.mudita.mmd.components.top_app_bar.TopAppBarMMD
import net.sourceforge.opencamera.R

/**
 * Every mode this camera has, each with a sentence saying what it does; a press picks one and
 * goes back to the viewfinder. The rows are kept short enough that all of them are on one
 * page of a Kompakt.
 *
 * [nightMaxMp] is the largest picture Low light can take, 0 when that is not known or no
 * smaller than any other picture.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ModeList(
    modes: List<CameraMode>,
    current: CameraMode,
    nightMaxMp: Int,
    onPick: (CameraMode) -> Unit,
    onClose: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBarMMD(
                title = { TextMMD(text = stringResource(R.string.shashinki_mode)) },
                navigationIcon = { BarButton(Icons.Close, stringResource(R.string.shashinki_cd_close), onClose) },
            )
        },
    ) { padding ->
        PagedColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 12.dp),
        ) {
            items(modes.size) { i ->
                val mode = modes[i]
                val name = stringResource(mode.title)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.RadioButton) { onPick(mode) }
                        .padding(vertical = 10.dp),
                ) {
                    TextMMD(
                        text = if (mode == current) stringResource(R.string.shashinki_in_use, name) else name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    TextMMD(text = modeNote(mode, nightMaxMp), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

/** The sentence under a mode's name; Low light also says how big its pictures can be. */
@Composable
private fun modeNote(mode: CameraMode, nightMaxMp: Int): String =
    if (mode == CameraMode.NIGHT && nightMaxMp > 0) {
        stringResource(mode.note) + " " + stringResource(R.string.shashinki_mode_night_size, nightMaxMp)
    } else {
        stringResource(mode.note)
    }

/**
 * The help page in settings: the same modes, each with a short paragraph on what it does and
 * when it is the one to use. All of them are described, whichever this camera has, since a
 * page that left one out would not say why.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ModesHelp(nightMaxMp: Int, onClose: () -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBarMMD(
                title = { TextMMD(text = stringResource(R.string.shashinki_modes_help)) },
                navigationIcon = { BarButton(Icons.Close, stringResource(R.string.shashinki_cd_close), onClose) },
            )
        },
    ) { padding ->
        val modes = CameraMode.values()
        PagedColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 12.dp),
        ) {
            item {
                TextMMD(
                    text = stringResource(R.string.shashinki_modes_help_intro),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                )
            }
            items(modes.size) { i ->
                val mode = modes[i]
                Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                    TextMMD(
                        text = stringResource(mode.title),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(2.dp))
                    TextMMD(
                        text = if (mode == CameraMode.NIGHT && nightMaxMp > 0) {
                            stringResource(mode.help) + " " + stringResource(R.string.shashinki_mode_night_size, nightMaxMp)
                        } else {
                            stringResource(mode.help)
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}
