package app.superbook.notes.domain

enum class SettingsSearchTarget {
    ACCOUNT,
    THEME,
    REMINDERS,
    BACKUP,
    PASSWORD,
    TRASH,
    MIGRATE,
    TAGS,
    TEMPLATES,
    UPDATE,
    WIDGETS,
    EDITOR,
    ARCHIVE,
    UNFINISHED_TODOS,
    EXPORT_ALL_MARKDOWN,
    IMPORT_MARKDOWN_ZIP,
    UPCOMING_REMINDERS,
    EXPORT_COUNTDOWN,
    IMPORT_COUNTDOWN,
    EXPORT_TEMPLATES,
    IMPORT_TEMPLATES,
    EXPORT_TAGS,
    IMPORT_TAGS,
    EXPORT_FAVORITES,
    EXPORT_ARCHIVED,
    EXPORT_UNFINISHED_TODOS,
    EXPORT_UPCOMING_REMINDERS,
    CALENDAR_WEEK_START,
}

data class SettingsSearchItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val keywords: List<String>,
    val target: SettingsSearchTarget,
)

object SettingsSearch {
    val catalog: List<SettingsSearchItem> = listOf(
        SettingsSearchItem("account", "账号", "登录、退出和修改密码。登录不会同步笔记。", listOf("账号", "登录", "注册", "邮箱"), SettingsSearchTarget.ACCOUNT),
        SettingsSearchItem("theme", "主题", "显示模式、列表密度、默认纸张和自定义背景。", listOf("主题", "外观", "深色", "浅色", "纸张", "背景", "密度", "舒适", "紧凑"), SettingsSearchTarget.THEME),
        SettingsSearchItem("list-text-size", "列表文字大小", "笔记列表可选小、标准或大。默认是标准。这项选择只影响时间线和笔记本里的笔记卡片，不改编辑器正文。", listOf("列表文字大小", "列表字号", "文字大小", "字号", "小", "标准", "大", "列表"), SettingsSearchTarget.EDITOR),
        SettingsSearchItem("editor-text-size", "编辑器文字大小", "正文可选小、标准或大。选择只留在这台手机。", listOf("文字大小", "字号", "编辑器", "小", "标准", "大", "正文"), SettingsSearchTarget.EDITOR),
        SettingsSearchItem("editor-line-spacing", "编辑器行距", "正文可选紧凑、标准或宽松。选择只留在这台手机。", listOf("行距", "行间距", "紧凑", "宽松", "编辑器", "正文"), SettingsSearchTarget.EDITOR),
        SettingsSearchItem("keep-screen-on", "写笔记时保持屏幕常亮", "打开后编辑器保持屏幕常亮。默认关闭。离开编辑器后恢复原来的熄屏时间。", listOf("常亮", "屏幕", "写笔记", "熄屏", "编辑器"), SettingsSearchTarget.EDITOR),
        SettingsSearchItem("note-history", "历史版本", "查看、恢复或清除当前笔记保存在本机的历史版本。清除不会改当前标题和正文。", listOf("历史版本", "清除历史版本", "恢复历史", "编辑器"), SettingsSearchTarget.EDITOR),
        SettingsSearchItem("default-new-note-notebook", "新建笔记默认笔记本", "从主页新建笔记时放入未分类或指定笔记本。选择只留在这台手机。", listOf("新建笔记默认笔记本", "默认笔记本", "新建笔记", "未分类", "笔记本"), SettingsSearchTarget.EDITOR),
        SettingsSearchItem("archive", "已归档", "查看归档笔记，或取消归档回到原来的笔记本。可多选后取消归档所选。", listOf("归档", "已归档", "取消归档", "取消归档所选", "全选"), SettingsSearchTarget.ARCHIVE),
        SettingsSearchItem("export-archived", "导出已归档", "把可见已归档笔记的标题和正文写成 Markdown。这不是加密备份。", listOf("导出已归档", "已归档", "归档", "导出", "Markdown"), SettingsSearchTarget.EXPORT_ARCHIVED),
        SettingsSearchItem("favorites", "收藏", "查看收藏笔记。可多选后取消收藏所选。打开收藏笔记仍然可用。", listOf("收藏", "取消收藏", "取消收藏所选", "全选"), SettingsSearchTarget.EDITOR),
        SettingsSearchItem("export-favorites", "导出收藏", "把可见收藏笔记的标题和正文写成 Markdown。这不是加密备份。", listOf("导出收藏", "收藏", "导出", "Markdown"), SettingsSearchTarget.EXPORT_FAVORITES),
        SettingsSearchItem("unfinished-todos", "未完成待办", "查看还有未勾选待办的笔记，并可搜索标题、笔记本名称和未完成待办。锁定笔记本未解锁时不显示标题和待办。", listOf("待办", "未完成", "未完成待办", "勾选", "搜索未完成待办"), SettingsSearchTarget.UNFINISHED_TODOS),
        SettingsSearchItem("export-unfinished-todos", "导出未完成待办", "把可见未完成待办的标题、笔记本名称和未完成待办文字写成 Markdown。这不是加密备份。", listOf("导出未完成待办", "未完成待办", "待办", "导出", "Markdown"), SettingsSearchTarget.EXPORT_UNFINISHED_TODOS),
        SettingsSearchItem("move-completed-todos", "已完成待办移到后面", "打开后，勾选待办并保存时会把这项待办移到未完成待办后面。默认关闭。", listOf("已完成待办移到后面", "已完成待办", "待办", "移到后面", "勾选"), SettingsSearchTarget.EDITOR),
        SettingsSearchItem("export-all-markdown", "导出全部笔记为 Markdown", "把未归档、未删除的笔记导出为 Markdown 压缩包。这不是加密备份。", listOf("导出", "Markdown", "全部笔记", "压缩包", "zip"), SettingsSearchTarget.EXPORT_ALL_MARKDOWN),
        SettingsSearchItem("export-countdown", "导出倒数日", "把本机倒数日的名称、日期、每年重复和置顶状态写成 Markdown。这不是加密备份。", listOf("导出倒数日", "倒数日", "导出", "Markdown"), SettingsSearchTarget.EXPORT_COUNTDOWN),
        SettingsSearchItem("import-countdown", "导入倒数日", "从 Markdown 或文本文件新建倒数日，不会覆盖或删除已有倒数日。导入只留在本机。", listOf("导入倒数日", "倒数日", "导入", "Markdown", "文本"), SettingsSearchTarget.IMPORT_COUNTDOWN),
        SettingsSearchItem("export-templates", "导出模板", "把本机模板的名称和正文写成 Markdown。这不是加密备份。", listOf("导出模板", "模板", "导出", "Markdown"), SettingsSearchTarget.EXPORT_TEMPLATES),
        SettingsSearchItem("import-templates", "导入模板", "从 Markdown 或文本文件新建自定义模板，不会覆盖、重命名或删除已有模板。导入只留在本机。", listOf("导入模板", "模板", "导入", "Markdown", "文本"), SettingsSearchTarget.IMPORT_TEMPLATES),
        SettingsSearchItem("export-tags", "导出标签", "把可见标签的名称、颜色和当前能看到的笔记数量写成 Markdown。这不是加密备份。", listOf("导出标签", "标签", "导出", "Markdown"), SettingsSearchTarget.EXPORT_TAGS),
        SettingsSearchItem("import-tags", "导入标签", "从 Markdown 或文本文件新建标签名称和颜色，不会改已有同名标签，也不会把标签挂到笔记上。导入只留在本机。", listOf("导入标签", "标签", "导入", "Markdown", "文本"), SettingsSearchTarget.IMPORT_TAGS),
        SettingsSearchItem("calendar-week-start", "一周从哪天开始", "日历可以从周一或周日开始。默认仍是周一。这项选择只留在这台手机。", listOf("一周从哪天开始", "一周", "周一", "周日", "日历", "星期"), SettingsSearchTarget.CALENDAR_WEEK_START),
        SettingsSearchItem("import-markdown-zip", "导入 Markdown 压缩包", "从 Markdown 压缩包新建笔记，不会覆盖已有笔记。导入只留在本机。", listOf("导入", "Markdown", "压缩包", "zip", "笔记本"), SettingsSearchTarget.IMPORT_MARKDOWN_ZIP),
        SettingsSearchItem("reminders", "提醒", "每日写作提醒、通知、精确闹钟和稍后提醒。", listOf("提醒", "通知", "闹钟", "每日", "稍后", "推迟", "10分钟", "1小时"), SettingsSearchTarget.REMINDERS),
        SettingsSearchItem("upcoming-reminders", "即将到来的提醒", "查看本机即将到来的笔记提醒和倒数日提醒，并可搜索允许看到的标题和时间。可按提醒时间或标题排序。安排成功不等于保证送达。", listOf("即将到来", "提醒列表", "倒数日提醒", "笔记提醒", "即将到来的提醒", "搜索提醒", "提醒排序", "提醒时间", "标题"), SettingsSearchTarget.UPCOMING_REMINDERS),
        SettingsSearchItem("export-upcoming-reminders", "导出即将到来的提醒", "把即将到来的提醒时间和当前允许看到的标题写成 Markdown。这不是加密备份。", listOf("导出即将到来的提醒", "即将到来的提醒", "提醒", "导出", "Markdown"), SettingsSearchTarget.EXPORT_UPCOMING_REMINDERS),
        SettingsSearchItem("backup", "备份", "本地加密备份与恢复。", listOf("备份", "恢复", "sbk", "自动备份"), SettingsSearchTarget.BACKUP),
        SettingsSearchItem("password", "密码", "应用密码锁。笔记本密码在对应笔记本里设置。", listOf("密码", "应用锁", "锁屏", "指纹", "面容"), SettingsSearchTarget.PASSWORD),
        SettingsSearchItem("account-password", "修改账号密码", "已登录时可修改账号密码。登录不会同步笔记。", listOf("密码", "账号", "修改密码"), SettingsSearchTarget.ACCOUNT),
        SettingsSearchItem("trash", "回收站", "恢复或彻底删除笔记。也可在回收站里搜索标题和正文。", listOf("回收站", "删除", "搜索回收站"), SettingsSearchTarget.TRASH),
        SettingsSearchItem("migrate", "局域网迁移", "在同一网络里迁移加密备份。", listOf("迁移", "局域网", "二维码"), SettingsSearchTarget.MIGRATE),
        SettingsSearchItem("tags", "标签", "管理笔记标签，并可选择标签颜色。可按名称或笔记数量排序。可导出、导入、复制标签，也可删除未使用的标签。标签下的笔记可多选后从所选笔记移除标签，也可导出该标签笔记。", listOf("标签", "颜色", "标签颜色", "标签排序", "笔记数量", "导出标签", "导入标签", "复制标签", "删除未使用的标签", "未使用", "从所选笔记移除标签", "移除标签", "导出该标签笔记"), SettingsSearchTarget.TAGS),
        SettingsSearchItem("templates", "笔记模板", "使用或编辑模板。可按默认顺序或名称排序。可置顶模板，置顶的会排在未置顶的前面。", listOf("模板", "模板排序", "默认顺序", "置顶", "取消置顶"), SettingsSearchTarget.TEMPLATES),
        SettingsSearchItem("update", "软件更新", "检查并安装新版本。", listOf("更新", "版本"), SettingsSearchTarget.UPDATE),
        SettingsSearchItem("widgets", "倒数日小部件", "选择小部件显示的倒数日。不选时优先置顶，再选最近即将到来的日子。", listOf("小部件", "小组件", "倒数日", "桌面"), SettingsSearchTarget.WIDGETS),
        SettingsSearchItem("notes-widget", "笔记小部件", "选择小部件显示的一个笔记本。不选时先显示置顶笔记，再显示最近更新的笔记。", listOf("小部件", "小组件", "笔记", "笔记本", "桌面"), SettingsSearchTarget.WIDGETS),
    )

    fun search(query: String): List<SettingsSearchItem> {
        val needle = query.trim()
        if (needle.isEmpty()) return emptyList()
        return catalog.filter { item ->
            item.title.contains(needle, ignoreCase = true) ||
                item.subtitle.contains(needle, ignoreCase = true) ||
                item.keywords.any { it.contains(needle, ignoreCase = true) || needle.contains(it, ignoreCase = true) }
        }
    }
}
