package app.superbook.notes.domain

import app.superbook.notes.data.db.NotebookEntity

object DefaultNewNoteNotebook {
    const val UNCATEGORIZED = ""
    const val TITLE = "新建笔记默认笔记本"
    const val UNCATEGORIZED_LABEL = "未分类"
    const val HINT =
        "从主页「新建笔记」创建的笔记会放进这里。默认是未分类。在某个笔记本里新建时，仍放进那个笔记本。日历、模板、分享、打开文件和小部件新建仍按原来的位置规则。选择只留在这台手机。锁定的笔记本要先解锁，才会把新笔记写进去。"
    const val ASK_UNLOCK_TITLE = "解锁默认笔记本"
    const val ASK_UNLOCK_BODY = "默认笔记本已锁定。请先解锁，新笔记才会放进这个笔记本。也可以先放进未分类。"
    const val FALLBACK_UNCATEGORIZED = "默认笔记本尚未解锁，这条笔记已放进未分类。"
    const val USE_UNCATEGORIZED = "放进未分类"
    const val UNLOCK = "解锁"

    sealed class Destination {
        data object Uncategorized : Destination()
        data class Ready(val uuid: String) : Destination()
        data class NeedsUnlock(val uuid: String, val name: String) : Destination()
    }

    fun normalize(raw: String?): String = raw?.trim().orEmpty()

    fun resolve(
        selectedUuid: String?,
        notebooks: List<NotebookEntity>,
        unlockedIds: Set<String>,
    ): Destination {
        val chosen = normalize(selectedUuid)
        if (chosen.isEmpty()) return Destination.Uncategorized
        val notebook = notebooks.firstOrNull { it.uuid == chosen } ?: return Destination.Uncategorized
        if (notebook.deletedAt != null) return Destination.Uncategorized
        if (notebook.encrypted && chosen !in unlockedIds) {
            return Destination.NeedsUnlock(chosen, notebook.name)
        }
        return Destination.Ready(chosen)
    }

    fun notebookUuidOrNull(destination: Destination): String? = when (destination) {
        Destination.Uncategorized -> null
        is Destination.Ready -> destination.uuid
        is Destination.NeedsUnlock -> null
    }

    fun pickerLabel(notebook: NotebookEntity): String {
        val name = notebook.name.ifBlank { "未命名笔记本" }
        return if (notebook.encrypted) "$name · 已加密" else name
    }

    fun selectedChoice(selectedUuid: String?, notebooks: List<NotebookEntity>): String {
        val chosen = normalize(selectedUuid)
        if (chosen.isEmpty()) return UNCATEGORIZED
        val notebook = notebooks.firstOrNull { it.uuid == chosen && it.deletedAt == null }
        return notebook?.uuid ?: UNCATEGORIZED
    }
}
