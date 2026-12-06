package su.voicecaptions.animation

fun interface Easing {
    operator fun invoke(progress: Float): Float
}

object Easings {
    val OUT_QUINT = Easing { progress ->
        val rest = 1f - progress
        val square = rest * rest
        1f - square * square * rest
    }

    val OUT_CUBIC = Easing { progress ->
        val rest = 1f - progress
        1f - rest * rest * rest
    }

    val IN_QUAD = Easing {
        progress -> progress * progress
    }

    val IN_OUT_CUBIC = Easing { progress ->
        if (progress < 0.5f) {
            4f * progress * progress * progress
        } else {
            val rest = 1f - progress
            1f - 4f * rest * rest * rest
        }
    }
}
