package app.superbook.notes

import app.superbook.notes.data.crypto.CryptoEngine
import app.superbook.notes.domain.MarkdownCodec
import app.superbook.notes.domain.RecoveryKeys
import app.superbook.notes.domain.SettingsSearch
import app.superbook.notes.domain.SettingsSearchTarget
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Version142LogicTest {
    @Test
    fun markdownRoundTripKeepsPlainTextTodosAndHeadings() {
        val original = NoteDocument(
            listOf(
                NoteBlock.Paragraph(text = "会议纪要", heading = true),
                NoteBlock.Paragraph(text = "今天讨论发布计划"),
                NoteBlock.Todo(text = "核对清单", checked = false),
                NoteBlock.Todo(text = "发出通知", checked = true),
            ),
        )
        val markdown = MarkdownCodec.exportDocument(original)
        val imported = MarkdownCodec.importAsNewDocument(markdown)
        assertEquals("会议纪要", (imported.blocks[0] as NoteBlock.Paragraph).text)
        assertTrue((imported.blocks[0] as NoteBlock.Paragraph).heading)
        assertEquals("今天讨论发布计划", (imported.blocks[1] as NoteBlock.Paragraph).text)
        assertEquals("核对清单", (imported.blocks[2] as NoteBlock.Todo).text)
        assertFalse((imported.blocks[2] as NoteBlock.Todo).checked)
        assertEquals("发出通知", (imported.blocks[3] as NoteBlock.Todo).text)
        assertTrue((imported.blocks[3] as NoteBlock.Todo).checked)
        assertTrue(MarkdownCodec.PRIVACY_NOTICE.contains("不是加密备份"))
        assertTrue(MarkdownCodec.IMPORT_NOTICE.contains("不会覆盖"))
    }

    @Test
    fun oldJsonNotesStillOpenAndQuoteCodeStayReversible() {
        val old = """{"blocks":[{"type":"paragraph","id":"p1","text":"旧笔记","firstLineIndent":false,"heading":false,"bold":false,"italic":false}]}"""
        val parsed = NoteDocument.parse(old)
        assertEquals("旧笔记", parsed.blocks.single().plainText())
        val rich = NoteDocument(
            listOf(
                NoteBlock.Quote(text = "先保存再离开"),
                NoteBlock.Code(text = "fun main() {}"),
            ),
        )
        val roundTrip = MarkdownCodec.importAsNewDocument(MarkdownCodec.exportDocument(rich))
        assertEquals("先保存再离开", (roundTrip.blocks[0] as NoteBlock.Quote).text)
        assertEquals("fun main() {}", (roundTrip.blocks[1] as NoteBlock.Code).text)
    }

    @Test
    fun recoveryKeyVerifierUsesWrappedKeyNotPlaintext() {
        val raw = RecoveryKeys.generateRaw()
        val display = RecoveryKeys.format(raw)
        val parsed = RecoveryKeys.parse(display)
        assertTrue(parsed != null && parsed.contentEquals(raw))
        val dek = CryptoEngine.newDek()
        val salt = CryptoEngine.newSalt()
        val wrapped = CryptoEngine.wrapKey(dek, RecoveryKeys.derive(raw, salt))
        assertFalse(wrapped.contentEquals(raw))
        assertFalse(String(wrapped, Charsets.ISO_8859_1).contains(display.replace("-", "")))
        val unwrapped = CryptoEngine.unwrapKey(wrapped, RecoveryKeys.derive(parsed!!, salt))
        assertTrue(unwrapped.encoded.contentEquals(dek))
        val wrong = RecoveryKeys.generateRaw()
        val failed = runCatching { CryptoEngine.unwrapKey(wrapped, RecoveryKeys.derive(wrong, salt)) }
        assertTrue(failed.isFailure)
        assertNotEquals(display, RecoveryKeys.format(wrong))
    }

    @Test
    fun settingsSearchFindsRequiredItems() {
        assertTrue(SettingsSearch.search("提醒").any { it.target == SettingsSearchTarget.REMINDERS })
        assertTrue(SettingsSearch.search("备份").any { it.target == SettingsSearchTarget.BACKUP })
        assertTrue(SettingsSearch.search("密码").any { it.target == SettingsSearchTarget.PASSWORD })
        assertTrue(SettingsSearch.search("主题").any { it.target == SettingsSearchTarget.THEME })
        assertTrue(SettingsSearch.search("账号").any { it.target == SettingsSearchTarget.ACCOUNT })
    }
}
