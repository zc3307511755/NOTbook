package app.superbook.notes.domain

object MarkdownTable {
    const val EDIT_NOTICE = "表格可以查看和导出。格子里的文字可以改，暂不能增删行列。"
    const val MAX_COLUMNS = 12
    const val MAX_ROWS = 40

    fun isRow(line: String): Boolean {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || !trimmed.contains('|')) return false
        return splitRow(trimmed).isNotEmpty()
    }

    fun isSeparator(line: String): Boolean {
        val cells = splitRow(line.trim())
        if (cells.isEmpty()) return false
        return cells.all { cell ->
            val token = cell.replace(" ", "")
            token.matches(Regex("""^:?-{3,}:?$"""))
        }
    }

    fun splitRow(line: String): List<String> {
        var text = line.trim()
        if (text.startsWith("|")) text = text.drop(1)
        if (text.endsWith("|") && !text.endsWith("\\|")) text = text.dropLast(1)
        if (text.isBlank() && line.contains('|')) return listOf("")
        val cells = mutableListOf<String>()
        val current = StringBuilder()
        var escaped = false
        text.forEach { ch ->
            when {
                escaped -> {
                    current.append(ch)
                    escaped = false
                }
                ch == '\\' -> escaped = true
                ch == '|' -> {
                    cells += current.toString().trim()
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        if (escaped) current.append('\\')
        cells += current.toString().trim()
        return cells.take(MAX_COLUMNS)
    }

    fun normalize(rows: List<List<String>>): List<List<String>> {
        if (rows.isEmpty()) return listOf(listOf("", ""))
        val width = rows.maxOf { it.size }.coerceIn(1, MAX_COLUMNS)
        return rows.take(MAX_ROWS).map { row ->
            List(width) { index -> row.getOrElse(index) { "" } }
        }
    }

    fun export(rows: List<List<String>>): String {
        val table = normalize(rows)
        val header = table.first()
        val body = table.drop(1)
        val lines = mutableListOf<String>()
        lines += formatRow(header)
        lines += formatRow(List(header.size) { "---" })
        body.forEach { lines += formatRow(it) }
        return lines.joinToString("\n")
    }

    private fun formatRow(cells: List<String>): String =
        cells.joinToString(prefix = "| ", postfix = " |", separator = " | ") { cell ->
            cell.replace("|", "\\|").replace("\n", " ")
        }
}
