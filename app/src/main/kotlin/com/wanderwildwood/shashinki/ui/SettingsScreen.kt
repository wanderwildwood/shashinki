package com.wanderwildwood.shashinki.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import com.mudita.mmd.components.buttons.OutlinedButtonMMD
import com.mudita.mmd.components.text.TextMMD
import com.mudita.mmd.components.text_field.TextFieldMMD
import net.sourceforge.opencamera.MainActivity
import net.sourceforge.opencamera.PreferenceKeys
import net.sourceforge.opencamera.R
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester

/**
 * A few of Open Camera's 177 settings, saving to the SD card, and a preview for printers: the ones
 * that change what a photo or a video is, or what taking one is like. The rest keep Open Camera's own defaults, which are good ones.
 *
 * Each row writes the same preference Open Camera's own settings screen wrote, under the same
 * key, so the camera reads it as it always has. Closing this screen asks Open Camera to reread
 * them all, as its own settings did on the way out.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(activity: MainActivity, onClose: () -> Unit) {
    val prefs = remember { Defaults.prefs(activity) }
    // Bumped after every write, so the rows read the preferences again.
    var version by remember { mutableIntStateOf(0) }
    fun changed() { version++ }

    // The answer to the location question arrives while this screen is paused behind Android's
    // dialog; read the settings again when it comes back, so the switch shows what is true.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) changed()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // The page showing, null for the first one. Back goes there before it leaves Settings: this
    // handler is added after the one that closes Settings, so it is asked first.
    var page by rememberSaveable { mutableStateOf<Page?>(null) }
    BackHandler(enabled = page != null) { page = null }
    var aboutOpen by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<Pick?>(null) }
    var folderOpen by remember { mutableStateOf(false) }
    var galleryOpen by remember { mutableStateOf(false) }
    // The phone's "choose a folder" screen (Files when it is installed); a folder comes back, or nothing.
    val pickGalleryFolder = androidx.activity.compose.rememberLauncherForActivityResult(FilesOpenTree()) { tree ->
        if (tree != null) {
            GalleryFolder.choose(activity, tree)
            changed()
        }
    }

    val galleryFolder = remember(version) { GalleryFolder.tree(activity) }
    val galleryAll = remember(version) { GalleryFolder.all(activity) }
    // A chosen folder that can no longer be read says so here, and choosing it picks it again.
    val galleryReadable by androidx.compose.runtime.produceState(true, galleryFolder) {
        value = galleryFolder == null ||
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { GalleryFolder.canRead(activity, galleryFolder) }
    }

    // The camera is closed while this is open, so what it offered is what it offered as it closed.
    val info = CameraLayer.panelInfo
    val app = activity.applicationInterface
    val cameraId = app.cameraIdPref
    val physical = app.cameraIdSPhysicalPref

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBarMMD(
                title = { TextMMD(text = stringResource(page?.title ?: R.string.shashinki_settings)) },
                navigationIcon = {
                    if (page == null) {
                        BarButton(Icons.Close, stringResource(R.string.shashinki_cd_close), onClose)
                    } else {
                        BarButton(Icons.Back, stringResource(R.string.shashinki_cd_back)) { page = null }
                    }
                },
                actions = {
                    if (page == null) BarButton(Icons.Info, stringResource(R.string.shashinki_cd_about)) { aboutOpen = true }
                },
            )
        },
    ) { padding ->
        // Every value is read here, outside the list, after [version]. A row's lambda that read
        // the preferences itself captured nothing that changed, so Compose skipped it and the
        // row went on showing the value from before the press until the screen was reopened.
        @Suppress("UNUSED_EXPRESSION") version
        // A size chosen here is used once the screen closes, so until then the row shows the
        // choice, not the size the camera is still running at.
        val pictureSize = prefs.getString(PreferenceKeys.getResolutionPreferenceKey(cameraId, physical), null)
            ?.split(' ')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 2 }
            ?.let { (w, h) -> w to h }
            ?: info?.currentPicture
        val videoQuality = prefs.getString(PreferenceKeys.getVideoQualityPreferenceKey(cameraId, physical, false), null)
            ?.takeIf { it in info?.videoQualities.orEmpty() }
            ?: info?.currentVideo
        val steady = prefs.getBoolean(PreferenceKeys.VideoStabilizationPreferenceKey, true)
        val quality = prefs.getString(PreferenceKeys.QualityPreferenceKey, "90") ?: "90"
        val timer = prefs.getString(PreferenceKeys.TimerPreferenceKey, "0") ?: "0"
        val shutterSound = prefs.getBoolean(PreferenceKeys.ShutterSoundPreferenceKey, true)
        val location = prefs.getBoolean(PreferenceKeys.LocationPreferenceKey, false)
        val printPreview = PrintPreview.on(activity)
        val grid = prefs.getBoolean(Defaults.GRID, false)
        val tapCapture = prefs.getString(PreferenceKeys.TouchCapturePreferenceKey, "none") == "single"
        val folder = prefs.getString(PreferenceKeys.SaveLocationPreferenceKey, "Camera") ?: "Camera"
        // Shown while a card is in the phone, or while it is on, so it can still be turned off.
        val sdOn = SdCard.on(activity)
        val sdHere = SdCard.here(activity)
        val sdChoice = SdCard.choice(activity)
        val pictureLabel = pictureSize?.let { (w, h) -> sizeLabel(w, h) } ?: stringResource(R.string.shashinki_unknown)
        val videoLabel = videoQuality?.let { info?.videoNames?.get(it) } ?: stringResource(R.string.shashinki_unknown)
        val sdWarning = when (sdChoice.why) {
            SdCard.Fallback.MISSING -> stringResource(R.string.shashinki_sd_card_missing)
            SdCard.Fallback.FULL -> stringResource(R.string.shashinki_sd_card_full)
            SdCard.Fallback.NONE -> null
        }
        val galleryValue = galleryFolder?.let {
            stringResource(
                if (galleryReadable) R.string.shashinki_gallery_folder else R.string.shashinki_gallery_folder_unreadable,
                GalleryFolder.name(it),
            )
        } ?: stringResource(if (galleryAll) R.string.shashinki_gallery_all else R.string.shashinki_gallery_last)
        // What the door to saving says: the folder, unless something there needs looking at.
        val savingValue = listOfNotNull(
            sdWarning,
            galleryValue.takeIf { galleryFolder != null && !galleryReadable },
        ).joinToString("\n").ifEmpty { "DCIM/$folder" }

        // Each page has its own place in its list.
        key(page) {
            PagedColumn(modifier = Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(start = 20.dp, end = 12.dp)) {
                item { Spacer(Modifier.height(8.dp)) }

                when (page) {
                    null -> {
                        item {
                            DoorRow(stringResource(R.string.shashinki_page_photos), pictureLabel) { page = Page.PHOTOS }
                        }
                        item {
                            DoorRow(stringResource(R.string.shashinki_page_video), videoLabel) { page = Page.VIDEO }
                        }
                        item {
                            DoorRow(
                                stringResource(R.string.shashinki_page_shooting),
                                stringResource(R.string.shashinki_page_shooting_note),
                            ) { page = Page.SHOOTING }
                        }
                        item {
                            DoorRow(stringResource(R.string.shashinki_page_saving), savingValue) { page = Page.SAVING }
                        }
                        if (DarkMode.ownSwitch(activity)) item {
                            SwitchRow(stringResource(R.string.settings_dark), DarkMode.on) {
                                DarkMode.set(activity, it)
                            }
                        }
                    }

                    Page.PHOTOS -> {
                        item {
                            ValueRow(stringResource(R.string.shashinki_picture_size), pictureLabel) { picking = Pick.PICTURE }
                        }
                        item {
                            ValueRow(stringResource(R.string.shashinki_quality), stringResource(R.string.shashinki_quality_value, quality)) {
                                val next = QUALITIES[(QUALITIES.indexOf(quality) + 1) % QUALITIES.size]
                                prefs.edit().putString(PreferenceKeys.QualityPreferenceKey, next).apply()
                                changed()
                            }
                        }
                        item {
                            SwitchRow(
                                stringResource(R.string.shashinki_location),
                                location,
                                note = stringResource(R.string.shashinki_location_note),
                            ) { on ->
                                prefs.edit().putBoolean(PreferenceKeys.LocationPreferenceKey, on).apply()
                                // Android asks once; Open Camera starts reading the position when this screen
                                // closes and it rereads its settings.
                                if (on && activity.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                                    ActivityCompat.requestPermissions(
                                        activity,
                                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                                        // The camera's own handler answers this one: it turns the setting back
                                        // off when the answer is no, and the screen reads that on resume.
                                        net.sourceforge.opencamera.PermissionHandler.MY_PERMISSIONS_REQUEST_LOCATION,
                                    )
                                }
                                changed()
                            }
                        }
                        item {
                            SwitchRow(
                                stringResource(R.string.shashinki_print_preview),
                                printPreview,
                                note = stringResource(R.string.shashinki_print_preview_note),
                            ) {
                                PrintPreview.set(activity, it)
                                changed()
                            }
                        }
                    }

                    Page.VIDEO -> {
                        item {
                            ValueRow(stringResource(R.string.shashinki_video_size), videoLabel) { picking = Pick.VIDEO }
                        }
                        if (info?.steady == true) {
                            item {
                                SwitchRow(
                                    stringResource(R.string.shashinki_steady_video),
                                    steady,
                                    note = stringResource(R.string.shashinki_steady_video_note),
                                ) {
                                    prefs.edit().putBoolean(PreferenceKeys.VideoStabilizationPreferenceKey, it).apply()
                                    changed()
                                }
                            }
                        }
                    }

                    Page.SHOOTING -> {
                        item {
                            ValueRow(
                                stringResource(R.string.shashinki_timer),
                                if (timer == "0") stringResource(R.string.shashinki_off) else stringResource(R.string.shashinki_seconds, timer),
                            ) {
                                val next = TIMERS[(TIMERS.indexOf(timer).coerceAtLeast(0) + 1) % TIMERS.size]
                                prefs.edit().putString(PreferenceKeys.TimerPreferenceKey, next).apply()
                                changed()
                            }
                        }
                        item {
                            SwitchRow(stringResource(R.string.shashinki_shutter_sound), shutterSound) {
                                prefs.edit().putBoolean(PreferenceKeys.ShutterSoundPreferenceKey, it).apply()
                                changed()
                            }
                        }
                        item {
                            SwitchRow(
                                stringResource(R.string.shashinki_tap_capture),
                                tapCapture,
                                note = stringResource(R.string.shashinki_tap_capture_note),
                            ) {
                                prefs.edit().putString(PreferenceKeys.TouchCapturePreferenceKey, if (it) "single" else "none").apply()
                                changed()
                            }
                        }
                        item {
                            SwitchRow(stringResource(R.string.shashinki_grid), grid) {
                                prefs.edit().putBoolean(Defaults.GRID, it).apply()
                                changed()
                            }
                        }
                    }

                    Page.SAVING -> {
                        item {
                            ValueRow(stringResource(R.string.shashinki_folder), "DCIM/$folder") { folderOpen = true }
                        }
                        if (sdHere || sdOn) {
                            item {
                                SwitchRow(stringResource(R.string.shashinki_sd_card), sdOn, note = sdWarning) {
                                    SdCard.set(activity, it)
                                    changed()
                                }
                            }
                        }
                        item {
                            ValueRow(stringResource(R.string.shashinki_gallery_button), galleryValue) { galleryOpen = true }
                        }
                    }
                }
            }
        }
    }

    if (aboutOpen) AboutDialog(onDismiss = { aboutOpen = false })

    when (picking) {
        Pick.PICTURE -> {
            val sizes = info?.pictureSizes.orEmpty()
            val current = prefs.getString(PreferenceKeys.getResolutionPreferenceKey(cameraId, physical), null)
                ?.split(' ')?.mapNotNull { it.toIntOrNull() }
                ?: info?.currentPicture?.let { listOf(it.first, it.second) }
            PickDialog(
                title = stringResource(R.string.shashinki_picture_size),
                note = info?.nightMaxMp?.takeIf { it > 0 }?.let { stringResource(R.string.shashinki_night_size_note, it) },
                options = sizes.map { (w, h) -> sizeLabel(w, h) },
                chosen = sizes.indexOfFirst { listOf(it.first, it.second) == current },
                onChoose = { i ->
                    val s = sizes[i]
                    prefs.edit().putString(PreferenceKeys.getResolutionPreferenceKey(cameraId, physical), "${s.first} ${s.second}").apply()
                    // Open Camera applies a new size on reopening; the settings closing does that.
                    picking = null
                    changed()
                },
                onDismiss = { picking = null },
            )
        }
        Pick.VIDEO -> {
            val qualities = info?.videoQualities.orEmpty()
            PickDialog(
                title = stringResource(R.string.shashinki_video_size),
                options = qualities.map { info?.videoNames?.get(it) ?: it },
                chosen = qualities.indexOf(
                    prefs.getString(PreferenceKeys.getVideoQualityPreferenceKey(cameraId, physical, false), null)
                        ?.takeIf { it in qualities } ?: info?.currentVideo,
                ),
                onChoose = { i ->
                    prefs.edit().putString(PreferenceKeys.getVideoQualityPreferenceKey(cameraId, physical, false), qualities[i]).apply()
                    picking = null
                    changed()
                },
                onDismiss = { picking = null },
            )
        }
        null -> Unit
    }

    if (galleryOpen) {
        PickDialog(
            title = stringResource(R.string.shashinki_gallery_button),
            options = listOf(
                stringResource(R.string.shashinki_gallery_last),
                stringResource(R.string.shashinki_gallery_all),
                galleryFolder?.let { GalleryFolder.name(it) } ?: stringResource(R.string.shashinki_gallery_pick),
            ) + if (galleryFolder != null) listOf(stringResource(R.string.shashinki_gallery_pick)) else emptyList(),
            chosen = when {
                galleryFolder != null -> 2
                galleryAll -> 1
                else -> 0
            },
            onChoose = { i ->
                galleryOpen = false
                when {
                    i == 0 -> { GalleryFolder.chooseAll(activity, false); GalleryFolder.choose(activity, null); changed() }
                    i == 1 -> { GalleryFolder.chooseAll(activity, true); changed() }
                    galleryFolder != null && i == 2 && galleryReadable -> Unit // the folder in use: stays
                    else -> pickGalleryFolder.launch(null)
                }
            },
            onDismiss = { galleryOpen = false },
        )
    }

    if (folderOpen) {
        FolderDialog(
            initial = prefs.getString(PreferenceKeys.SaveLocationPreferenceKey, "Camera") ?: "Camera",
            onSave = {
                prefs.edit().putString(PreferenceKeys.SaveLocationPreferenceKey, it).apply()
                changed()
            },
            onDismiss = { folderOpen = false },
        )
    }
}

/** A folder name only: something, with no slashes, and not "." or "..", which leave DCIM. */
internal fun folderNameOk(name: String): Boolean =
    name.isNotEmpty() && name.none { it == '/' || it == '\\' } && name != "." && name != ".."

private enum class Pick { PICTURE, VIDEO }

/** The pages behind the first one, each with the name its title bar says. */
private enum class Page(val title: Int) {
    PHOTOS(R.string.shashinki_page_photos),
    VIDEO(R.string.shashinki_page_video),
    SHOOTING(R.string.shashinki_page_shooting),
    SAVING(R.string.shashinki_page_saving),
}

private val QUALITIES = listOf("85", "90", "95", "100")
private val TIMERS = listOf("0", "3", "5", "10")

/** "3264 × 2448 · 8 MP", the shape Open Camera's own list uses, said plainly. Under one
 *  megapixel it keeps a decimal, and under a tenth two, so a small size does not read as
 *  nothing at all ("176 × 144 · 0.03 MP", not "0.0"). */
private fun sizeLabel(w: Int, h: Int): String {
    val pixels = w.toLong() * h
    val mp = when {
        pixels < 100_000 -> "%.2f".format(pixels / 1_000_000.0)
        pixels < 1_000_000 -> "%.1f".format(pixels / 1_000_000.0)
        else -> ((pixels + 500_000) / 1_000_000).toString()
    }
    return "$w × $h · $mp MP"
}

@Composable
internal fun BarButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Box(Modifier.size(48.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, description, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
    }
}

/** One of a list, the chosen one marked in its own words rather than by a tick. */
@Composable
private fun PickDialog(
    title: String,
    options: List<String>,
    chosen: Int,
    onChoose: (Int) -> Unit,
    onDismiss: () -> Unit,
    note: String? = null,
) {
    EInkDialog(onDismiss = onDismiss) {
        TextMMD(text = title, style = MaterialTheme.typography.bodyLarge)
        if (note != null) TextMMD(text = note, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        // Shorter under a note, so the Close button stays on the screen.
        PagedColumn(modifier = Modifier.fillMaxWidth().height(if (note == null) 300.dp else 240.dp)) {
            items(options.size) { i ->
                TextMMD(
                    text = if (i == chosen) stringResource(R.string.shashinki_in_use, options[i]) else options[i],
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onChoose(i) }.padding(vertical = 12.dp),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButtonMMD(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(48.dp)) {
            TextMMD(text = stringResource(R.string.shashinki_close), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** The folder under DCIM the pictures go to. Done on the keyboard saves it. */
@Composable
private fun FolderDialog(initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    // A name only: no slashes, nothing that leaves DCIM.
    val name = value.text.trim()
    val ok = folderNameOk(name)
    // Saving a name that cannot be used says why and keeps the dialog; a greyed Save only said no.
    var refused by remember { mutableStateOf(false) }
    val field = remember { FocusRequester() }
    val save = {
        if (ok) {
            onSave(name)
            onDismiss()
        } else {
            refused = true
        }
    }
    EInkDialog(onDismiss = onDismiss) {
        TextMMD(text = stringResource(R.string.shashinki_folder), style = MaterialTheme.typography.bodyLarge)
        // The field is what the dialog is for: it takes the focus as it opens and the keyboard
        // comes up. Asked from inside the dialog, a frame after it is drawn: the field lives in
        // the dialog's own window, which a request from the screen beneath does not reach.
        val keyboardNow = LocalSoftwareKeyboardController.current
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { field.requestFocus() }
            keyboardNow?.show()
        }
        Spacer(Modifier.height(6.dp))
        TextMMD(text = stringResource(R.string.shashinki_folder_note), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(12.dp))
        TextFieldMMD(
            value = value,
            onValueChange = { value = it; refused = false },
            modifier = Modifier.fillMaxWidth().focusRequester(field),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onDone = { save() }),
        )
        if (refused) {
            Spacer(Modifier.height(8.dp))
            TextMMD(
                text = stringResource(if (name.isEmpty()) R.string.shashinki_folder_empty else R.string.shashinki_folder_bad),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth()) {
            OutlinedButtonMMD(onClick = onDismiss, modifier = Modifier.weight(1f).height(48.dp)) {
                TextMMD(text = stringResource(R.string.shashinki_cancel), style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.width(10.dp))
            OutlinedButtonMMD(onClick = save, modifier = Modifier.weight(1f).height(48.dp)) {
                TextMMD(text = stringResource(R.string.shashinki_save), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
