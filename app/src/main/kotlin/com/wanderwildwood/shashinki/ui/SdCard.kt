package com.wanderwildwood.shashinki.ui

import android.content.Context
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.MediaStore
import net.sourceforge.opencamera.R

/**
 * Photos and videos on the SD card, when that is turned on in settings and a card is in the
 * phone. They go to the same folder under DCIM there as they would on the phone, through the
 * phone's media collection, so the app still asks for no storage permission and Pictures finds
 * them as it finds the rest.
 *
 * With no card in the phone, or a full one, they go to the phone instead, as they did before the
 * setting was turned on, and the viewfinder says so once. Nothing is lost for want of a card.
 */
object SdCard {

    private const val KEY = "shashinki_sd_card"

    /** The phone's own storage, where everything went before this setting. */
    const val PHONE = MediaStore.VOLUME_EXTERNAL_PRIMARY

    /**
     * Below this much room the card counts as full: a photo is a few MB, and before a video Open
     * Camera keeps 50 MB free and wants room for at least 20 MB of film.
     */
    internal const val MIN_FREE = 100L * 1024 * 1024

    /** Why a photo went to the phone though the card was asked for; NONE when it did not. */
    enum class Fallback { NONE, MISSING, FULL }

    /** Where the next photo or video goes, and why, when that is not where it was asked to go. */
    class Choice(@JvmField val volume: String, @JvmField val why: Fallback) {
        val card: Boolean get() = volume != PHONE
    }

    fun on(context: Context): Boolean = Defaults.prefs(context).getBoolean(KEY, false)

    fun set(context: Context, on: Boolean) {
        Defaults.prefs(context).edit().putBoolean(KEY, on).apply()
        told = null
    }

    /**
     * The choice, from whether the card is wanted and the cards in the phone, each as its volume
     * name and the bytes free on it (-1 when the phone would not say: tried rather than passed
     * over, since a card that is truly full fails the save the way the phone would).
     */
    internal fun choose(wanted: Boolean, cards: List<Pair<String, Long>>, minFree: Long = MIN_FREE): Choice {
        if (!wanted) return Choice(PHONE, Fallback.NONE)
        if (cards.isEmpty()) return Choice(PHONE, Fallback.MISSING)
        val roomy = cards.firstOrNull { (_, free) -> free < 0 || free >= minFree }
            ?: return Choice(PHONE, Fallback.FULL)
        return Choice(roomy.first, Fallback.NONE)
    }

    /**
     * The cards in the phone now: mounted for writing, removable, and known to the media
     * collection, with the bytes free on each. A card being checked or taken out is not one.
     */
    fun cards(context: Context): List<Pair<String, Long>> {
        val storage = context.getSystemService(StorageManager::class.java) ?: return emptyList()
        val known = runCatching { MediaStore.getExternalVolumeNames(context) }.getOrDefault(emptySet())
        return storage.storageVolumes
            .filter { it.isRemovable && !it.isPrimary && it.state == Environment.MEDIA_MOUNTED }
            .mapNotNull { volume ->
                val name = volume.mediaStoreVolumeName?.takeIf { it in known } ?: return@mapNotNull null
                val free = volume.directory?.let { dir -> runCatching { StatFs(dir.path).availableBytes }.getOrNull() } ?: -1L
                name to free
            }
    }

    /** Whether a card is in the phone now; the settings row is only shown then, or while it is on. */
    fun here(context: Context): Boolean = cards(context).isNotEmpty()

    /** The choice for the next photo or video, said in settings under the switch. */
    fun choice(context: Context): Choice = choose(on(context), if (on(context)) cards(context) else emptyList())

    /** The fallback the viewfinder last said, so it is said once and not after every photo. */
    @Volatile
    private var told: Fallback? = null

    /**
     * The media volume the next photo or video is saved to: the card when it is asked for and
     * can take it, the phone otherwise. Going to the phone instead is said in the viewfinder,
     * once until the card is back.
     */
    @JvmStatic
    fun volumeForSaving(context: Context): String {
        val choice = choice(context)
        if (choice.why == Fallback.NONE) {
            told = null
        } else if (told != choice.why) {
            told = choice.why
            CameraLayer.trouble(if (choice.why == Fallback.FULL) R.string.shashinki_sd_full else R.string.shashinki_sd_missing)
        }
        return choice.volume
    }

    /**
     * Megabytes free on the card the next video goes to (-1 when the card would not say), or null
     * when it goes to the phone: Open Camera caps a video's size by the room left, and must ask
     * the card rather than the phone.
     */
    @JvmStatic
    fun freeMegabytes(context: Context): Long? {
        val choice = choice(context)
        if (!choice.card) return null
        val free = cards(context).firstOrNull { it.first == choice.volume }?.second ?: return null
        return if (free < 0) -1 else free / 1048576
    }
}
