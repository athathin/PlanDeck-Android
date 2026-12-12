package com.athathin.plandeck.data

/** Checklists in notes: a line starting with ☐ is an item, ☑ a ticked one (the same marks as the PC app). */
object Checklist {
    const val OPEN = '☐'
    const val TICKED = '☑'

    fun isBox(c: Char) = c == OPEN || c == TICKED

    /** The note's text with line [index]'s box ticked or unticked (the text as it was when that line has none). */
    fun toggleLine(text: String, index: Int): String {
        val lines = text.split('\n').toMutableList()
        val line = lines.getOrNull(index) ?: return text
        val at = line.indexOfFirst { !it.isWhitespace() }
        if (at < 0 || !isBox(line[at])) return text
        lines[index] = line.substring(0, at) + (if (line[at] == OPEN) TICKED else OPEN) + line.substring(at + 1)
        return lines.joinToString("\n")
    }

    /** The lines [from]..[to] (by character) become items, or plain lines when they all are items. */
    fun toggleItems(text: String, from: Int, to: Int): Pair<String, Int> {
        val start = text.lastIndexOf('\n', (from - 1).coerceAtLeast(0)).let { if (from == 0) 0 else it + 1 }
        val end = text.indexOf('\n', to).let { if (it < 0) text.length else it }
        val lines = text.substring(start, end).split('\n')
        val all = lines.all { it.trimStart().firstOrNull()?.let(::isBox) == true }
        val changed = lines.joinToString("\n") { l ->
            val t = l.trimStart()
            when {
                all -> t.drop(1).removePrefix(" ")
                t.firstOrNull()?.let(::isBox) == true -> l
                else -> "$OPEN $l"
            }
        }
        return text.substring(0, start) + changed + text.substring(end) to start + changed.length
    }
}
