package com.mytv.feature.library

import com.mytv.library.scraper.TmdbSearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** 搜索结果标题匹配度选择器单元测试（防「胭脂」错配成「胭脂债」类问题）。 */
class TmdbMatchPickerTest {

    private fun tv(id: Int, name: String, original: String = name, year: String = "") =
        TmdbSearchResult(
            tmdbId = id,
            title = name,
            originalTitle = original,
            posterPath = "",
            backdropPath = "",
            overview = "",
            rating = 0.0,
            releaseYear = year,
            isTvShow = true,
        )

    @Test
    fun `胭脂搜索应选胭脂而非热度更高的胭脂债`() {
        // 实测 TMDB zh-CN 返回顺序：胭脂债(2021) 第一、胭脂水粉 第二、胭脂(2016) 第三
        val results = listOf(
            tv(127009, "胭脂债", year = "2021"),
            tv(110029, "胭脂水粉", year = "2005"),
            tv(68033, "胭脂", year = "2016"),
        )
        val best = TmdbMatchPicker.pickBest(results, "胭脂", "")
        assertNotNull(best)
        assertEquals(68033, best?.tmdbId)
        assertEquals(4, TmdbMatchPicker.matchScore(best!!, "胭脂", ""))
    }

    @Test
    fun `精确匹配优先于包含匹配`() {
        val results = listOf(
            tv(1, "繁花似锦", year = "2024"),
            tv(2, "繁花", year = "2023"),
        )
        val best = TmdbMatchPicker.pickBest(results, "繁花", "")
        assertNotNull(best)
        assertEquals(2, best?.tmdbId)
    }

    @Test
    fun `年份一致加分可纠正错配`() {
        // 搜「胭脂」带年份 2016：胭脂(2016) 4+1=5 > 胭脂债(2021) 3
        val results = listOf(
            tv(127009, "胭脂债", year = "2021"),
            tv(68033, "胭脂", year = "2016"),
        )
        val best = TmdbMatchPicker.pickBest(results, "胭脂", "2016")
        assertEquals(68033, best?.tmdbId)
    }

    @Test
    fun `无关结果低于门槛视为无匹配`() {
        val results = listOf(
            tv(1, "绝命毒师", year = "2008"),
            tv(2, "毒师", year = "2010"),
        )
        // 搜「市长先生」所有结果评分 0 -> null（宁可失败留给手动绑定）
        assertNull(TmdbMatchPicker.pickBest(results, "市长先生", ""))
    }

    @Test
    fun `开头匹配算有效匹配`() {
        // 中英混杂目录剥离后「市长先生」应命中 exact=4
        val results = listOf(tv(123456, "市长先生", year = "2021"))
        val best = TmdbMatchPicker.pickBest(results, "市长先生", "2021")
        assertNotNull(best)
        assertEquals(123456, best?.tmdbId)
    }

    @Test
    fun `normalize去除分隔符与括号`() {
        assertEquals("thestoryofminglan", TmdbMatchPicker.normalize("The Story of Ming Lan"))
        assertEquals("旗袍美探", TmdbMatchPicker.normalize("旗袍美探 (2020)"))
        assertEquals("mayorofkingstown", TmdbMatchPicker.normalize("Mayor of Kingstown"))
    }
}
