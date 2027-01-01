package app.superbook.notes.domain

import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument

data class BuiltInTemplate(
    val uuid: String,
    val name: String,
    val document: NoteDocument,
)

object NoteTemplates {
    val builtIns: List<BuiltInTemplate> = listOf(
        BuiltInTemplate("builtin-diary", "日记", document("日记", "今天发生了什么", "心情", "明日计划")),
        BuiltInTemplate("builtin-week", "周计划", document("周计划", "本周重点", "周一", "周二", "周三", "周四", "周五", "周末")),
        BuiltInTemplate("builtin-month", "月计划", document("月计划", "本月目标", "第一周", "第二周", "第三周", "第四周")),
        BuiltInTemplate("builtin-meeting", "会议记录", document("会议记录", "时间与地点", "参与人", "讨论要点", "决议", "待办")),
        BuiltInTemplate("builtin-study", "学习笔记", document("学习笔记", "主题", "要点", "疑问", "复习计划")),
        BuiltInTemplate("builtin-reading", "读书笔记", document("读书笔记", "书名与作者", "摘录", "想法", "行动")),
        BuiltInTemplate("builtin-project", "项目记录", document("项目记录", "目标", "进展", "风险", "下一步")),
        BuiltInTemplate(
            "builtin-shop",
            "购物清单",
            NoteDocument(
                listOf(
                    NoteBlock.Paragraph(text = "购物清单", heading = true, bold = true),
                    NoteBlock.Todo(text = ""),
                    NoteBlock.Todo(text = ""),
                    NoteBlock.Todo(text = ""),
                ),
            ),
        ),
    )

    fun document(title: String, vararg sections: String): NoteDocument {
        val blocks = mutableListOf<NoteBlock>(NoteBlock.Paragraph(text = title, heading = true, bold = true))
        sections.forEach { section ->
            blocks += NoteBlock.Paragraph(text = section, bold = true)
            blocks += NoteBlock.Paragraph(text = "")
        }
        return NoteDocument(blocks)
    }

    fun initializeNewNote(template: NoteDocument): NoteDocument {
        val blocks = template.blocks.ifEmpty { listOf(NoteBlock.Paragraph()) }
        return NoteDocument(blocks)
    }

    fun applyOnlyWhenCreating(existingBodyBlank: Boolean, template: NoteDocument): NoteDocument? {
        if (!existingBodyBlank) return null
        return initializeNewNote(template)
    }
}
