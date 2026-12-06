package su.voicecaptions.ui.components

class TextValue(private val limit: Int, val secret: Boolean = false, private val changed: () -> Unit = {}) {
    var text = ""
        private set(value) {
            if (field == value) return
            field = value
            changed()
        }
    var selected = false

    fun insert(text: String) {
        val prefix = if (selected) "" else this.text
        val remaining = limit - prefix.length
        if (remaining >= 0) {
            var end = minOf(remaining, text.length)
            if (end > 0 && Character.isHighSurrogate(text[end - 1])) end--
            this.text = prefix + text.substring(0, end)
        }
        selected = false
    }

    fun clear() {
        selected = false
        text = ""
    }

    fun backspace() {
        text = when {
            selected -> ""
            text.isEmpty() -> text
            else -> text.substring(0, text.offsetByCodePoints(text.length, -1))
        }
        selected = false
    }
}
