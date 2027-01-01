package app.superbook.notes.domain

object NotebookColors {
    const val PICK = "颜色"
    const val NONE_LABEL = "无颜色"
    const val HINT = "颜色只是标记，笔记本名称始终显示。未选颜色的笔记本保持原来的样子。"

    val palette: List<TagColorOption> = TagColors.palette

    fun normalize(raw: String?): String? = TagColors.normalize(raw)

    fun option(raw: String?): TagColorOption? = TagColors.option(raw)

    fun isKnown(raw: String?): Boolean = TagColors.isKnown(raw)
}
