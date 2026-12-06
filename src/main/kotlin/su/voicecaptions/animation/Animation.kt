package su.voicecaptions.animation

import java.util.concurrent.TimeUnit

class Animation(initial: Float = 0f, private val durationMillis: Long, private val easing: Easing = Easings.OUT_CUBIC, ) {
    private var start = initial
    private var target = initial
    private var startedAt = 0L
    private var durationNanos = 0L
    private var curve = easing

    fun valueAt(now: Long = System.nanoTime()): Float {
        if (!isRunningAt(now)) return target
        val progress = ((now - startedAt).toDouble() / durationNanos).toFloat().coerceIn(0f, 1f)
        return start + (target - start) * curve(progress)
    }

    fun isRunningAt(now: Long = System.nanoTime()) = durationNanos > 0L && now - startedAt < durationNanos

    fun animateTo(value: Float, now: Long = System.nanoTime(), durationMillis: Long = this.durationMillis, easing: Easing = this.easing): Float {
        val current = valueAt(now)
        if (value == target) return current
        if (durationMillis <= 0 || value == current) return snapTo(value)

        start = current
        target = value
        startedAt = now
        durationNanos = TimeUnit.MILLISECONDS.toNanos(durationMillis)
        curve = easing
        return current
    }

    fun snapTo(value: Float): Float {
        start = value
        target = value
        durationNanos = 0L
        return value
    }
}
