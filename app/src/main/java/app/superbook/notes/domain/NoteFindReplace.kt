package app.superbook.notes.domain

import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument

data class NoteMatch(
    val blockId: String,
    val field: String,
    val start: Int,
    val end: Int,
)

data class NoteReplaceResult(
    val document: NoteDocument,
    val replaced: Int,
    val message: String,
)

object NoteFindReplace {
    const val SEARCH_MENU = "搜索正文"
    const val REPLACE = "替换"
    const val REPLACE_ALL = "全部替换"
    const val NEXT = "下一处"
    const val PREVIOUS = "上一处"
    const val FIND_PLACEHOLDER = "在正文中查找"
    const val REPLACE_PLACEHOLDER = "替换为"
    const val LOCKED = "请先解锁后再搜索或替换"
    const val EMPTY_QUERY = "请输入要查找的文字"
    const val NO_MATCH = "没有找到匹配的文字"

    fun refuseIfLocked(locked: Boolean): String? = if (locked) LOCKED else null

    fun matches(document: NoteDocument, query: String): List<NoteMatch> {
        val needle = query.trim()
        if (needle.isEmpty()) return emptyList()
        val found = mutableListOf<NoteMatch>()
        document.blocks.forEach { block ->
            visibleFields(block).forEach { (field, text) ->
                found += matchesIn(block.id, field, text, needle)
            }
        }
        return found
    }

    fun replaceCurrent(
        document: NoteDocument,
        query: String,
        replacement: String,
        currentIndex: Int,
        locked: Boolean = false,
    ): NoteReplaceResult {
        refuseIfLocked(locked)?.let { return NoteReplaceResult(document, 0, it) }
        val needle = query.trim()
        if (needle.isEmpty()) return NoteReplaceResult(document, 0, EMPTY_QUERY)
        val found = matches(document, needle)
        if (found.isEmpty()) return NoteReplaceResult(document, 0, NO_MATCH)
        val index = currentIndex.coerceIn(0, found.lastIndex)
        val next = applyMatches(document, listOf(found[index]), replacement)
        return NoteReplaceResult(next, 1, replacedMessage(1))
    }

    fun replaceAll(
        document: NoteDocument,
        query: String,
        replacement: String,
        locked: Boolean = false,
    ): NoteReplaceResult {
        refuseIfLocked(locked)?.let { return NoteReplaceResult(document, 0, it) }
        val needle = query.trim()
        if (needle.isEmpty()) return NoteReplaceResult(document, 0, EMPTY_QUERY)
        val found = matches(document, needle)
        if (found.isEmpty()) return NoteReplaceResult(document, 0, NO_MATCH)
        val next = applyMatches(document, found, replacement)
        return NoteReplaceResult(next, found.size, replacedMessage(found.size))
    }

    fun replacedMessage(count: Int): String = "已替换 $count 处"

    fun statusMessage(query: String, matchCount: Int, currentIndex: Int): String {
        if (query.trim().isEmpty()) return ""
        if (matchCount <= 0) return NO_MATCH
        val shown = (currentIndex.coerceIn(0, matchCount - 1) + 1)
        return "第 $shown / $matchCount 处"
    }

    private fun matchesIn(blockId: String, field: String, text: String, needle: String): List<NoteMatch> {
        if (text.isEmpty() || needle.isEmpty()) return emptyList()
        val found = mutableListOf<NoteMatch>()
        var from = 0
        while (from <= text.length - needle.length) {
            val at = text.indexOf(needle, startIndex = from, ignoreCase = true)
            if (at < 0) break
            found += NoteMatch(blockId, field, at, at + needle.length)
            from = at + needle.length.coerceAtLeast(1)
        }
        return found
    }

    private fun applyMatches(document: NoteDocument, matches: List<NoteMatch>, replacement: String): NoteDocument {
        val grouped = matches.groupBy { it.blockId }
        val blocks = document.blocks.map { block ->
            val blockMatches = grouped[block.id] ?: return@map block
            rewriteBlock(block, blockMatches, replacement)
        }
        return document.copy(blocks = blocks)
    }

    private fun rewriteBlock(block: NoteBlock, matches: List<NoteMatch>, replacement: String): NoteBlock {
        val byField = matches.groupBy { it.field }
        return when (block) {
            is NoteBlock.Paragraph -> block.copy(text = replaceField(block.text, byField["text"].orEmpty(), replacement))
            is NoteBlock.Todo -> block.copy(text = replaceField(block.text, byField["text"].orEmpty(), replacement))
            is NoteBlock.Bullet -> block.copy(text = replaceField(block.text, byField["text"].orEmpty(), replacement))
            is NoteBlock.Quote -> block.copy(text = replaceField(block.text, byField["text"].orEmpty(), replacement))
            is NoteBlock.Code -> block.copy(text = replaceField(block.text, byField["text"].orEmpty(), replacement))
            is NoteBlock.Attachment -> block.copy(caption = replaceField(block.caption, byField["caption"].orEmpty(), replacement))
            is NoteBlock.Table -> {
                val rows = block.rows.mapIndexed { rowIndex, row ->
                    row.mapIndexed { columnIndex, cell ->
                        replaceField(cell, byField["$rowIndex,$columnIndex"].orEmpty(), replacement)
                    }
                }
                block.copy(rows = rows)
            }
            is NoteBlock.Divider -> block
        }
    }

    private fun replaceField(text: String, matches: List<NoteMatch>, replacement: String): String {
        if (matches.isEmpty()) return text
        val ordered = matches.sortedByDescending { it.start }
        var next = text
        ordered.forEach { match ->
            if (match.start in 0..next.length && match.end in match.start..next.length) {
                next = next.replaceRange(match.start, match.end, replacement)
            }
        }
        return next
    }

    private fun visibleFields(block: NoteBlock): List<Pair<String, String>> = when (block) {
        is NoteBlock.Paragraph -> listOf("text" to block.text)
        is NoteBlock.Todo -> listOf("text" to block.text)
        is NoteBlock.Bullet -> listOf("text" to block.text)
        is NoteBlock.Quote -> listOf("text" to block.text)
        is NoteBlock.Code -> listOf("text" to block.text)
        is NoteBlock.Attachment -> listOf("caption" to block.caption)
        is NoteBlock.Table -> block.rows.flatMapIndexed { rowIndex, row ->
            row.mapIndexed { columnIndex, cell -> "$rowIndex,$columnIndex" to cell }
        }
        is NoteBlock.Divider -> emptyList()
    }
}
