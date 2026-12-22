package io.github.hypertoolspro.pet

import android.content.Context
import android.graphics.Bitmap

/**
 * The home and negative-screen widget share the same rendered frame set, so
 * both hosts avoid reloading/decoding the atlas and allocating frames again.
 *
 * The static ViewFlipper receives these bitmaps inside the widget RemoteViews
 * instead of binding a RemoteViewsService. This keeps animation entirely in
 * the launcher and avoids the collection-service rebind that caused the pet to
 * blank out and flash.
 */
internal object PetWidgetFrameCache {
    private data class Entry(
        val petId: String,
        val revision: Long,
        val frames: List<Bitmap>,
    )

    private const val FRAME_SIZE = 80

    @Volatile
    private var entry: Entry? = null

    @Synchronized
    fun clear() {
        entry = null
    }

    @Suppress("DEPRECATION")
    @Synchronized
    fun frames(context: Context, petId: String): List<Bitmap> {
        if (!isPetModelId(petId)) return emptyList()
        val store = PetModelStore(context)
        val revision = store.revision(petId)
        val cached = entry
        if (cached != null && cached.petId == petId && cached.revision == revision) {
            return cached.frames
        }
        val atlas = runCatching { store.atlas(petId) }.getOrNull() ?: return emptyList()
        val frames = runCatching {
            PetWidgetSequence.buildForWidget(atlas).map { frame ->
                atlas.previewBitmap(
                    frame.motion,
                    frame.elapsedMs,
                    size = FRAME_SIZE,
                    config = Bitmap.Config.ARGB_4444,
                    fill = true,
                )
            }
        }.getOrElse { emptyList() }
        if (frames.isEmpty()) return emptyList()
        entry = Entry(petId, revision, frames)
        return frames
    }
}
