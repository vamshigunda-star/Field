package com.vamshi.field.ui.athlete

import com.vamshi.field.domain.usecase.testing.AthleteRadarTimeline
import com.vamshi.field.domain.usecase.testing.RadarTimelineSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The dashed comparison polygon drawn under the time-lapse web. */
enum class RadarGhostMode { OFF, START, PREVIOUS }

/**
 * Where the radar time-lapse is: which session is on screen, whether it is playing, and which
 * ghost sits underneath. Pure state with pure transitions, so the playback rules are unit
 * tested without the ViewModel; [AthleteDashboardViewModel] only owns the clock.
 *
 * [index] defaults to the newest session, which is the athlete's live radar.
 */
data class RadarTimelineState(
    val timeline: AthleteRadarTimeline? = null,
    val index: Int = 0,
    val isPlaying: Boolean = false,
    val ghostMode: RadarGhostMode = RadarGhostMode.OFF
) {
    val snapshots: List<RadarTimelineSnapshot> get() = timeline?.snapshots.orEmpty()

    /** Controls are shown only when there is history to play through. */
    val hasHistory: Boolean get() = snapshots.size >= 2

    val current: RadarTimelineSnapshot? get() = snapshots.getOrNull(index)

    val isAtLatest: Boolean get() = index >= snapshots.lastIndex

    /** The snapshot drawn as the ghost, or null when there is nothing earlier to compare with. */
    val ghost: RadarTimelineSnapshot?
        get() = if (index <= 0) null else when (ghostMode) {
            RadarGhostMode.OFF -> null
            RadarGhostMode.START -> snapshots.first()
            RadarGhostMode.PREVIOUS -> snapshots.getOrNull(index - 1)
        }

    /**
     * New data arrived (a result was saved or the screen reloaded). A coach watching the latest
     * session stays on the latest; one looking back in time keeps their place, clamped.
     */
    fun withTimeline(newTimeline: AthleteRadarTimeline?): RadarTimelineState {
        val newLast = (newTimeline?.snapshots?.size ?: 0) - 1
        val newIndex = if (timeline == null || isAtLatest) newLast else index.coerceAtMost(newLast)
        return copy(
            timeline = newTimeline,
            index = newIndex.coerceAtLeast(0),
            isPlaying = isPlaying && newLast >= 1 && newIndex < newLast
        )
    }

    fun scrubTo(target: Int): RadarTimelineState =
        if (snapshots.isEmpty()) this
        else copy(index = target.coerceIn(0, snapshots.lastIndex), isPlaying = false)

    /** Play from where we are; from the last session, replay from the first. */
    fun play(): RadarTimelineState =
        if (!hasHistory) this
        else copy(isPlaying = true, index = if (isAtLatest) 0 else index)

    fun pause(): RadarTimelineState = copy(isPlaying = false)

    /** One playback tick. Playback stops on the last session. */
    fun step(): RadarTimelineState {
        if (!isPlaying) return this
        if (isAtLatest) return copy(isPlaying = false)
        val next = index + 1
        return copy(index = next, isPlaying = next < snapshots.lastIndex)
    }

    fun withGhostMode(mode: RadarGhostMode): RadarTimelineState = copy(ghostMode = mode)
}

/**
 * The playback clock, shared by every screen that shows the athlete radar (the athlete
 * dashboard and the Reports athlete profile), so both play at the same pace by the same rules.
 *
 * [read] and [write] point at the owning ViewModel's state; [update] applies a transition and
 * starts or stops the clock to match [RadarTimelineState.isPlaying].
 */
class RadarTimelinePlayer(
    private val scope: CoroutineScope,
    private val read: () -> RadarTimelineState,
    private val write: ((RadarTimelineState) -> RadarTimelineState) -> Unit
) {
    private var job: Job? = null

    fun update(transform: (RadarTimelineState) -> RadarTimelineState) {
        write(transform)
        sync()
    }

    /** Call after changing the state some other way (new data, another athlete). */
    fun sync() {
        if (!read().isPlaying) {
            job?.cancel()
            job = null
        } else if (job?.isActive != true) {
            job = scope.launch {
                while (read().isPlaying) {
                    delay(stepMillis(read().snapshots.size))
                    write { it.step() }
                }
            }
        }
    }

    companion object {
        /**
         * A whole playback lasts about this long however many sessions there are: at a fixed
         * 1.1 s per session an athlete with 31 sessions took over half a minute.
         */
        const val TARGET_TOTAL_MS = 6_000L

        /** Short histories don't rush: a 3-session athlete still gets a readable beat per step. */
        const val MAX_STEP_MS = 700L

        /** Fastest step, so each frame still registers as a frame rather than a blur. */
        const val MIN_STEP_MS = 120L

        /** Time per step when playing [snapshotCount] sessions (first to last = count − 1 steps). */
        fun stepMillis(snapshotCount: Int): Long {
            val steps = (snapshotCount - 1).coerceAtLeast(1)
            return (TARGET_TOTAL_MS / steps).coerceIn(MIN_STEP_MS, MAX_STEP_MS)
        }
    }
}
