package com.mytv.library.scraper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilenameParserTest {

    // ---- 原有测试 ----

    @Test
    fun testMovieFilenameParsing() {
        val filename = "阿凡达 Avatar.2009.2160p.WEB-DL.x265.mkv"
        val info = FilenameParser.parse(filename)

        assertEquals("阿凡达 Avatar", info.cleanTitle)
        assertEquals("2009", info.year)
        assertEquals(0, info.season)
        assertEquals(0, info.episode)
    }

    @Test
    fun testTvShowFilenameParsing() {
        val filename = "[BD-Rip] 权力的游戏 Game.of.Thrones.S01E02.1080p.mkv"
        val info = FilenameParser.parse(filename)

        assertEquals("[BD-Rip] 权力的游戏 Game of Thrones", info.cleanTitle)
        assertEquals(1, info.season)
        assertEquals(2, info.episode)
    }

    // ---- 边界用例 ----

    @Test
    fun testPureChineseMovie() {
        val info = FilenameParser.parse("流浪地球2.mp4")
        assertEquals("流浪地球2", info.cleanTitle)
        assertFalse(info.isTvShow)
        assertEquals(0, info.season)
    }

    @Test
    fun testTvShowDoubleDigitSeason() {
        val info = FilenameParser.parse("Some.Show.S10E05.mkv")
        assertEquals(10, info.season)
        assertEquals(5, info.episode)
        assertTrue(info.isTvShow)
    }

    @Test
    fun testUnderscoreSeparator() {
        val info = FilenameParser.parse("The_Dark_Knight_2008_1080p.mkv")
        assertEquals("The Dark Knight", info.cleanTitle)
        assertEquals("2008", info.year)
    }

    @Test
    fun testNoExtension() {
        val info = FilenameParser.parse("SomeMovie")
        assertEquals("SomeMovie", info.cleanTitle)
    }

    @Test
    fun testEmptyString() {
        val info = FilenameParser.parse("")
        assertEquals("", info.cleanTitle)
        assertFalse(info.isTvShow)
    }

    @Test
    fun testYearOnlyNoSeason() {
        val info = FilenameParser.parse("Movie.2023.mkv")
        assertEquals("Movie", info.cleanTitle)
        assertEquals("2023", info.year)
        assertFalse(info.isTvShow)
    }

    @Test
    fun testSeasonEpisodeWithYear() {
        val info = FilenameParser.parse("Show.2020.S02E03.mkv")
        assertTrue(info.isTvShow)
        assertEquals(2, info.season)
        assertEquals(3, info.episode)
        // 年份在有 SxxExx 时仍保留在 cleanTitle 中（设计行为）
        assertEquals("Show", info.cleanTitle)
    }

    // ---- 无季号只带集号（E61）----

    @Test
    fun testEpisodeOnlyWithoutSeason() {
        // The.Story.of.Ming.Lan 系列：无 Sxx，直接 E61 → 默认第一季
        val info = FilenameParser.parse(
            "The.Story.of.Ming.Lan.2018.E61.2160p.WEB-DL.H265.AAC-FLTTH.mp4",
        )
        assertTrue(info.isTvShow)
        assertEquals(1, info.season)
        assertEquals(61, info.episode)
        assertEquals("The Story of Ming Lan", info.cleanTitle)
        assertEquals("2018", info.year)
    }

    @Test
    fun testEpisodeOnlyAtStart() {
        // E 块在开头的命名（E01.Title...）与 SxxExx 在开头的现有行为一致：标题截断为空
        val info = FilenameParser.parse("E01.Title.1080p.mkv")
        assertTrue(info.isTvShow)
        assertEquals(1, info.season)
        assertEquals(1, info.episode)
    }

    @Test
    fun testEpisodeOnlyThreeDigits() {
        val info = FilenameParser.parse("Long.Show.E100.1080p.mkv")
        assertTrue(info.isTvShow)
        assertEquals(100, info.episode)
    }

    @Test
    fun testEpisodeWithEPPrefix() {
        // EP 前缀（EP34）同样识别为第一季
        val info = FilenameParser.parse("旗袍美探.2020.EP34.HD1080P.X264.AAC.Mandarin.CHS.mp4")
        assertTrue(info.isTvShow)
        assertEquals(1, info.season)
        assertEquals(34, info.episode)
        assertEquals("旗袍美探", info.cleanTitle)
        assertEquals("2020", info.year)
    }

    @Test
    fun testWordEmbeddedEIsNotEpisode() {
        // 单词内的 E 后非数字（English / HEVC / EAC3）不误判为集号
        val info = FilenameParser.parse("English.Title.2020.HEVC.EAC3.mkv")
        assertFalse(info.isTvShow)
        assertEquals(0, info.episode)
        assertEquals("English Title", info.cleanTitle)
    }

    @Test
    fun testCodecLabelNotEpisode() {
        // 年份段后紧跟数字的 E（如 E2018 字样）不因无边界而误判
        val info = FilenameParser.parse("Movie.2018.E2018.1080p.mkv")
        assertFalse(info.isTvShow)
        assertEquals(0, info.episode)
    }

    // ---- 文件夹优先解析（扫描智能化匹配） ----

    @Test
    fun testParseWithFolderPrefersFolderTitle() {
        // 文件名无片名（纯数字），标题取目录名
        val info = FilenameParser.parseWithFolder("01.mp4", "繁花")
        assertEquals("繁花", info.cleanTitle)
        assertFalse(info.isTvShow)
        assertEquals(0, info.episode)
        assertEquals(1, FilenameParser.numericEpisodeOf("01.mp4"))
    }

    @Test
    fun testParseWithFolderCleanYear() {
        // 目录名带 (2020)，清理为片名且提取年份
        val info = FilenameParser.parseWithFolder("旗袍美探.2020.EP34.HD1080P.X264.mp4", "旗袍美探(2020)")
        assertEquals("旗袍美探", info.cleanTitle)
        assertEquals("2020", info.year)
        assertTrue(info.isTvShow)
        assertEquals(34, info.episode)
    }

    @Test
    fun testParseWithFolderChineseEpisode() {
        // 中文集号：第3集 -> S01E03，标题取目录名
        val info = FilenameParser.parseWithFolder("第3集.mp4", "狂飙")
        assertEquals("狂飙", info.cleanTitle)
        assertTrue(info.isTvShow)
        assertEquals(1, info.season)
        assertEquals(3, info.episode)
    }

    @Test
    fun testParseWithFolderCategoryFallback() {
        // 父目录是分类词（/电视剧/ 根目录），回退文件名标题
        val info = FilenameParser.parseWithFolder("权力的游戏.S01E02.1080p.mkv", "电视剧")
        assertEquals("权力的游戏", info.cleanTitle)
        assertTrue(info.isTvShow)
        assertEquals(2, info.episode)
    }

    @Test
    fun testCleanFolderTitle() {
        assertEquals("旗袍美探", FilenameParser.cleanFolderTitle("旗袍美探(2020)"))
        assertEquals("The Story of Ming Lan", FilenameParser.cleanFolderTitle("The.Story.of.Ming.Lan.2018"))
        assertEquals("狂飙", FilenameParser.cleanFolderTitle("狂飙 [2023]"))
        // IMDb ID 清洗 + 尾部年份剥离：市长先生 第3季_Mayor of Kingstown Season 3（2024_tt29313279）
        assertEquals(
            "市长先生 第3季 Mayor of Kingstown Season 3",
            FilenameParser.cleanFolderTitle("市长先生 第3季_Mayor of Kingstown Season 3（2024_tt29313279）"),
        )
        assertEquals(
            "市长先生 第4季 Mayor of Kingstown Season 4",
            FilenameParser.cleanFolderTitle("市长先生 第4季_Mayor of Kingstown Season 4（2025_tt35052751）"),
        )
    }

    @Test
    fun testStripAsciiTokens() {
        assertEquals("市长先生 第3季", FilenameParser.stripAsciiTokens("市长先生 第3季 Mayor of Kingstown Season 3"))
        assertEquals("", FilenameParser.stripAsciiTokens("Sherlock S04 Disc01"))
        assertEquals("繁花", FilenameParser.stripAsciiTokens("繁花"))
    }

    @Test
    fun testStripSeasonMarker() {
        assertEquals("市长先生", FilenameParser.stripSeasonMarker("市长先生 第3季"))
        assertEquals("狂飙", FilenameParser.stripSeasonMarker("狂飙 第1集"))
        assertEquals("繁花", FilenameParser.stripSeasonMarker("繁花"))
    }

    @Test
    fun testStripJunkTokens() {
        assertEquals("Sherlock", FilenameParser.stripJunkTokens("Sherlock S04 Disc01"))
        assertEquals("神探夏洛克", FilenameParser.stripJunkTokens("神探夏洛克 S01E03"))
        assertEquals("繁花", FilenameParser.stripJunkTokens("繁花"))
    }

    @Test
    fun testYearFromText() {
        assertEquals("2020", FilenameParser.yearFromText("旗袍美探(2020)"))
        assertEquals("1994", FilenameParser.yearFromText("肖申克的救赎.1994"))
        assertEquals("", FilenameParser.yearFromText("繁花"))
    }

    @Test
    fun testNumericEpisodeOnly() {
        assertEquals(1, FilenameParser.numericEpisodeOf("01.mp4"))
        assertEquals(23, FilenameParser.numericEpisodeOf("23.mkv"))
        assertEquals(0, FilenameParser.numericEpisodeOf("2024.mp4")) // 4 位年份不算集号
        assertEquals(0, FilenameParser.numericEpisodeOf("HD.mp4"))
        assertEquals(0, FilenameParser.numericEpisodeOf("S01E01.mp4"))
    }

    @Test
    fun testIsCategoryWord() {
        assertTrue(FilenameParser.isCategoryWord("电视剧"))
        assertTrue(FilenameParser.isCategoryWord("movies"))
        assertFalse(FilenameParser.isCategoryWord("繁花"))
        assertFalse(FilenameParser.isCategoryWord("旗袍美探"))
    }
}
