package app.superbook.notes.domain

object LocalBackupNotice {
    const val TITLE = "笔记只留在这台手机"
    const val BODY = "笔记保存在本机。卸载、换机或手机损坏后，只有事先做好的备份才能找回。可以稍后在设置里创建本地备份。"
    const val DISMISS = "知道了"

    fun shouldShow(dismissed: Boolean): Boolean = !dismissed
}
