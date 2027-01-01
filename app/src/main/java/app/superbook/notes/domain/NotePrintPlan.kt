package app.superbook.notes.domain

object NotePrintPlan {
    const val MENU = "打印"
    const val PRIVACY_NOTICE = "打印或用系统保存的文件不是加密备份，其中的文字和图片不再受应用内加密保护。打印只在本机进行，不会上传笔记。"
    const val CONFIRM_HINT = "确认后会打开系统打印对话框，可打印或保存为 PDF。原来的导出 PDF 仍然可用。"
    const val UNAVAILABLE = "这台设备无法打印。笔记没有改动。"
    const val LOCKED = "请先解锁笔记本"
    const val FAILED = "无法打印。笔记没有改动。"

    fun refuseIfLocked(appLocked: Boolean, noteLocked: Boolean): String? =
        if (appLocked || noteLocked) LOCKED else null

    fun unavailableMessage(printingAvailable: Boolean): String? =
        if (printingAvailable) null else UNAVAILABLE
}
