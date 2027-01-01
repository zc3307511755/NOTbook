package app.superbook.notes.domain

object MarkdownTable {
    const val EDIT_NOTICE = "格子里的文字可以改，也可以增删行列。导出和导入会保留改过的表格。"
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

    fun addRow(rows: List<List<String>>): List<List<String>> {
        val table = normalize(rows)
        if (table.size >= MAX_ROWS) return table
        val width = table.first().size
        return table + listOf(List(width) { "" })
    }

    fun removeRow(rows: List<List<String>>, index: Int): List<List<String>> {
        val table = normalize(rows)
        if (table.size <= 1 || index !in table.indices) return table
        return table.filterIndexed { rowIndex, _ -> rowIndex != index }
    }

    fun addColumn(rows: List<List<String>>): List<List<String>> {
        val table = normalize(rows)
        val width = table.first().size
        if (width >= MAX_COLUMNS) return table
        return table.map { row -> row + "" }
    }

    fun removeColumn(rows: List<List<String>>, index: Int): List<List<String>> {
        val table = normalize(rows)
        val width = table.first().size
        if (width <= 1 || index !in 0 until width) return table
        return table.map { row -> row.filterIndexed { columnIndex, _ -> columnIndex != index } }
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
