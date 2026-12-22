package io.github.hypertoolspro.pet

internal data class PetWidgetFrame(
    val motion: PetMotion,
    val elapsedMs: Long,
)

/**
 * A looping showcase of every available pet motion, using all source frames
 * from the same atlas that the dynamic-island pet uses.
 */
internal object PetWidgetSequence {
    /** Number of frame ImageViews baked into the widget layout. */
    const val CAPACITY = 56

    private val order = listOf(
        PetMotion.Idle,
        PetMotion.Wave,
        PetMotion.Jump,
        PetMotion.Review,
        PetMotion.Wait,
        PetMotion.Eat,
        PetMotion.Sleep,
        PetMotion.Right,
        PetMotion.Left,
        PetMotion.Run,
        PetMotion.WalkRight,
        PetMotion.WalkLeft,
        PetMotion.Failed,
    )

    private fun build(atlas: PetAtlas): List<PetWidgetFrame> {
        val motions = buildList {
            addAll(order)
            PetMotion.entries.forEach { if (it !in order) add(it) }
        }
        val frames = ArrayList<PetWidgetFrame>()
        for (motion in motions) {
            if (!atlas.hasMotion(motion)) continue
            for (elapsed in atlas.frameStarts(motion)) {
                frames += PetWidgetFrame(motion, elapsed)
            }
        }
        return frames
    }

    /**
     * Fit the available motions into the fixed number of frame views. Most
     * pets have exactly this many frames; oversized packs are thinned per
     * motion, and short packs get extra idle frames so no blank item appears.
     */
    fun fitWidgetFrames(frames: List<PetWidgetFrame>, capacity: Int = CAPACITY): List<PetWidgetFrame> {
        if (capacity <= 0 || frames.isEmpty()) return emptyList()
        if (frames.size == capacity) return frames
        if (frames.size < capacity) {
            val idle = frames.filter { it.motion == PetMotion.Idle }
            val padding = if (idle.isNotEmpty()) idle else frames
            return frames + List(capacity - frames.size) { padding[it % padding.size] }
        }

        val groups = frames.groupBy { it.motion }.values.toList()
        if (capacity < groups.size) return frames.take(capacity)

        val allocations = IntArray(groups.size) { 1 }
        var remaining = capacity - groups.size
        while (remaining > 0) {
            var best = -1
            var bestShare = Double.MAX_VALUE
            for (index in groups.indices) {
                val size = groups[index].size
                if (allocations[index] >= size) continue
                val share = allocations[index].toDouble() / size.toDouble()
                if (share < bestShare) {
                    bestShare = share
                    best = index
                }
            }
            if (best < 0) break
            allocations[best]++
            remaining--
        }

        val fitted = ArrayList<PetWidgetFrame>(capacity)
        for (index in groups.indices) {
            val group = groups[index]
            val count = allocations[index]
            if (count >= group.size) {
                fitted.addAll(group)
            } else {
                for (slot in 0 until count) {
                    fitted += group[slot * group.size / count]
                }
            }
        }
        if (fitted.size < capacity) {
            val padding = fitted.ifEmpty { frames }
            fitted.addAll(List(capacity - fitted.size) { padding[it % padding.size] })
        }
        return fitted.take(capacity)
    }

    fun buildForWidget(atlas: PetAtlas): List<PetWidgetFrame> =
        fitWidgetFrames(build(atlas))
}
