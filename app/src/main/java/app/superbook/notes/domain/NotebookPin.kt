package app.superbook.notes.domain

object NotebookPin {
    const val ACTION = "置顶笔记本"
    const val CANCEL = "取消置顶"
    const val MARK = "已置顶"

    fun label(pinned: Boolean): String = if (pinned) CANCEL else ACTION
}
