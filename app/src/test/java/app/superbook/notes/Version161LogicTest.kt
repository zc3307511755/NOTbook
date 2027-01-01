package app.superbook.notes

import app.superbook.notes.domain.FavoriteSearch
import app.superbook.notes.domain.FavoriteSort
import app.superbook.notes.domain.FavoriteSortNote
import app.superbook.notes.domain.TagNotes
import app.superbook.notes.domain.TemplateNameSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Version161LogicTest {
    @Test
    fun favoriteSearchMatchesTitleAndBodyAndKeepsLiveFavoritesOnly() {
        assertEquals("搜索收藏的标题或正文", FavoriteSearch.PLACEHOLDER)
        assertTrue(FavoriteSearch.EMPTY_TITLE.contains("没有找到"))
        assertTrue(FavoriteSearch.EMPTY_BODY.contains("清除搜索"))
        assertTrue(FavoriteSearch.EMPTY_BODY.contains("不会代替"))
        assertEquals("清除搜索", FavoriteSearch.CLEAR)
        assertTrue(FavoriteSearch.matches("购物清单", "牛奶和面包", "牛奶"))
        assertTrue(FavoriteSearch.matches("Work", "body", "work"))
        assertTrue(FavoriteSearch.matches("日记", "今天很好", "日记"))
        assertFalse(FavoriteSearch.matches("日记", "今天很好", "购物"))
        assertTrue(FavoriteSearch.matches("日记", "今天很好", "  "))
        assertTrue(FavoriteSearch.isLiveFavorite(10, null, null))
        assertFalse(FavoriteSearch.isLiveFavorite(null, null, null))
        assertFalse(FavoriteSearch.isLiveFavorite(10, 1, null))
        assertFalse(FavoriteSearch.isLiveFavorite(10, null, 2))
    }

    @Test
    fun favoriteSortDefaultsToFavoriteTimeAndRemembersChoices() {
        assertEquals(FavoriteSort.DEFAULT, FavoriteSort.normalize(null))
        assertEquals(FavoriteSort.DEFAULT, FavoriteSort.normalize("unknown"))
        assertEquals(FavoriteSort.UPDATED, FavoriteSort.normalize(FavoriteSort.UPDATED))
        assertEquals("收藏时间", FavoriteSort.label(FavoriteSort.DEFAULT))
        assertEquals("更新时间", FavoriteSort.label(FavoriteSort.UPDATED))
        assertEquals("创建时间", FavoriteSort.label(FavoriteSort.CREATED))
        assertEquals("标题", FavoriteSort.label(FavoriteSort.TITLE))

        val olderFavorite = FavoriteSortNote("a", "Zebra", createdAt = 10, updatedAt = 40, favoritedAt = 100)
        val newerFavorite = FavoriteSortNote("b", "Apple", createdAt = 30, updatedAt = 20, favoritedAt = 200)
        val middle = FavoriteSortNote("c", "Diary", createdAt = 20, updatedAt = 50, favoritedAt = 150)
        val notes = listOf(olderFavorite, newerFavorite, middle)

        assertEquals(listOf("b", "c", "a"), FavoriteSort.arrange(notes, FavoriteSort.DEFAULT).map { it.uuid })
        assertEquals(listOf("c", "a", "b"), FavoriteSort.arrange(notes, FavoriteSort.UPDATED).map { it.uuid })
        assertEquals(listOf("b", "c", "a"), FavoriteSort.arrange(notes, FavoriteSort.CREATED).map { it.uuid })
        assertEquals(listOf("b", "c", "a"), FavoriteSort.arrange(notes, FavoriteSort.TITLE).map { it.uuid })
    }

    @Test
    fun tagNotesStayOnLiveNotesAndTemplateSearchMatchesChineseNames() {
        assertTrue(TagNotes.EMPTY_TITLE.contains("没有可见笔记"))
        assertTrue(TagNotes.EMPTY_BODY.contains("锁定"))
        assertTrue(TagNotes.isLive(null, null))
        assertFalse(TagNotes.isLive(1, null))
        assertFalse(TagNotes.isLive(null, 2))
        assertEquals("未分类", TagNotes.notebookLabel(null))
        assertEquals("日记", TagNotes.notebookLabel("日记"))

        assertEquals("搜索模板名称", TemplateNameSearch.PLACEHOLDER)
        assertTrue(TemplateNameSearch.EMPTY_TITLE.contains("没有找到"))
        assertTrue(TemplateNameSearch.EMPTY_BODY.contains("清除搜索"))
        assertEquals("清除搜索", TemplateNameSearch.CLEAR)
        assertTrue(TemplateNameSearch.matches("会议记录", "会议"))
        assertTrue(TemplateNameSearch.matches("Weekly Plan", "weekly"))
        assertFalse(TemplateNameSearch.matches("日记", "购物"))
        assertTrue(TemplateNameSearch.matches("日记", "  "))
        assertEquals(
            listOf("会议记录"),
            TemplateNameSearch.filter(listOf("日记", "会议记录", "购物清单"), "会议") { it },
        )
    }
}
