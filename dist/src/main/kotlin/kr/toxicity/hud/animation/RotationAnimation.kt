package kr.toxicity.hud.animation

import net.kyori.adventure.text.format.TextColor
import kotlin.math.roundToInt

/** Shader settings of an image which is rotated on the client. Sizes are in GUI pixels. */
data class RotationAnimation(
    val halfWidth: Double,
    val halfHeight: Double,
    val duration: Int,
    val easing: EasingType
) : Comparable<RotationAnimation> {
    companion object {
        private val comparator = Comparator.comparingDouble { a: RotationAnimation -> a.halfWidth }
            .thenComparingDouble { a: RotationAnimation -> a.halfHeight }
            .thenComparingInt { a: RotationAnimation -> a.duration }
            .thenComparing { a: RotationAnimation -> a.easing }
    }

    override fun compareTo(other: RotationAnimation): Int = comparator.compare(this, other)
}

/**
 * Remembers the previous and the current angle of one viewer. Both are sent in the text color
 * as (start tick, from, to), and the vertex shader eases between them every frame.
 */
class RotationTracker(
    private val duration: Int,
    private val easing: EasingType
) {
    private var from = 0.0
    private var to = -1
    private var startTick = 0L

    @Synchronized
    fun update(degree: Double, tick: Long): TextColor {
        val target = if (degree.isFinite()) Math.floorMod((degree.mod(360.0) * 256.0 / 360.0).roundToInt(), 256) else 0
        if (to < 0) {
            from = target.toDouble()
            to = target
            startTick = tick
        } else if (target != to) {
            //Start from what is visible now, going the short way around
            val progress = ((tick - startTick).toDouble() / duration).coerceIn(0.0, 1.0)
            val difference = (to - from + 384.0).mod(256.0) - 128.0
            from = (from + difference * easing.ease(progress)).mod(256.0)
            to = target
            startTick = tick
        } else if (tick - startTick >= duration) {
            from = to.toDouble()
        }
        return TextColor.color(Math.floorMod(startTick, 240L).toInt(), from.roundToInt() % 256, to)
    }
}
