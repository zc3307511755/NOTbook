package app.superbook.notes.domain

data class TagColorOption(
    val id: String,
    val label: String,
    val argb: Long,
)

object TagColors {
    const val NONE = ""
    const val PICK = "颜色"
    const val NONE_LABEL = "无颜色"
    const val HINT = "颜色只是标记，标签名称始终显示。未选颜色的标签保持原来的样子。"

    val palette: List<TagColorOption> = listOf(
        TagColorOption("crimson", "绛红", 0xFFC62828),
        TagColorOption("orange", "橙", 0xFFEF6C00),
        TagColorOption("amber", "琥珀", 0xFFB8860B),
        TagColorOption("green", "绿", 0xFF2E7D32),
        TagColorOption("teal", "青", 0xFF00838F),
        TagColorOption("blue", "蓝", 0xFF1565C0),
        TagColorOption("purple", "紫", 0xFF6A1B9A),
        TagColorOption("rose", "玫红", 0xFFAD1457),
    )

    fun normalize(raw: String?): String? {
        val id = raw?.trim().orEmpty()
        if (id.isEmpty()) return null
        return palette.firstOrNull { it.id == id }?.id
    }

    fun option(raw: String?): TagColorOption? {
        val id = normalize(raw) ?: return null
        return palette.first { it.id == id }
    }

    fun isKnown(raw: String?): Boolean = raw.isNullOrBlank() || option(raw) != null
}
