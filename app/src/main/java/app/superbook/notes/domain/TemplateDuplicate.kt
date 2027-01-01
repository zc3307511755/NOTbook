package app.superbook.notes.domain

object TemplateDuplicate {
    const val ACTION = "复制模板"
    const val COPY_SUFFIX = "副本"
    const val LOCAL_ONLY = "复制后的模板只留在这台手机。"
    const val ORIGINAL_STAYS = "原来的模板没有改动。"

    fun copyName(name: String): String {
        val trimmed = name.trim().ifBlank { "未命名模板" }
        return trimmed + " $COPY_SUFFIX"
    }

    fun confirmation(copyName: String): String =
        "已复制模板「$copyName」。$ORIGINAL_STAYS $LOCAL_ONLY"
}
