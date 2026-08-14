package com.mytv.library.scraper

import java.util.regex.Pattern

data class ParsedMediaInfo(
    val rawName: String,
    val cleanTitle: String,
    val year: String = "",
    val season: Int = 0,
    val episode: Int = 0,
    val isTvShow: Boolean = false
)

object FilenameParser {

    private val SEASON_EPISODE_PATTERN = Pattern.compile("(?i)S(\\d{1,2})E(\\d{1,2})")
    // 无季号只带集号（如 The.Story.of.Ming.Lan.2018.E61 / 旗袍美探.2020.EP34）：默认第一季。
    // 带边界（E 前后须为分隔符/开头/结尾），避免把单词内的 E+数字（如编码标签）误判为集号。
    private val EPISODE_ONLY_PATTERN = Pattern.compile("(?i)(?:^|[._\\-\\s])EP?(\\d{1,3})(?:[._\\-\\s]|$)")
    // 中文集号：第1集 / 第 03 话 / 第2回。
    private val CN_EPISODE_PATTERN = Pattern.compile("第\\s*(\\d{1,3})\\s*[集话回]")
    private val YEAR_PATTERN = Pattern.compile("(19\\d{2}|20\\d{2})")

    /** 分类目录词（如 /电视剧/、/电影/），不当作剧名/片名候选。 */
    private val CATEGORY_WORDS = setOf(
        "电影", "电视剧", "剧集", "综艺", "动漫", "动画", "纪录片", "电影库", "电视剧库",
        "movies", "movie", "tv", "tvshows", "tvshow", "series", "shows", "drama", "films", "film",
        "video", "videos", "media", "合集",
    )

    fun parse(filename: String): ParsedMediaInfo {
        var cleanTitle = filename.substringBeforeLast(".")
        var season = 0
        var episode = 0
        var isTvShow = false
        var year = ""

        val seMatcher = SEASON_EPISODE_PATTERN.matcher(cleanTitle)
        if (seMatcher.find()) {
            isTvShow = true
            season = seMatcher.group(1)?.toIntOrNull() ?: 0
            episode = seMatcher.group(2)?.toIntOrNull() ?: 0
            cleanTitle = cleanTitle.substring(0, seMatcher.start()).trim()
        } else {
            // 无季号只带集号（E61 / E071 / EP34）：默认归为第一季
            val eMatcher = EPISODE_ONLY_PATTERN.matcher(cleanTitle)
            if (eMatcher.find()) {
                isTvShow = true
                season = 1
                episode = eMatcher.group(1)?.toIntOrNull() ?: 0
                cleanTitle = cleanTitle.substring(0, eMatcher.start()).trim()
            } else {
                // 中文集号：第1集 / 第03话
                val cnMatcher = CN_EPISODE_PATTERN.matcher(cleanTitle)
                if (cnMatcher.find()) {
                    isTvShow = true
                    season = 1
                    episode = cnMatcher.group(1)?.toIntOrNull() ?: 0
                    cleanTitle = cleanTitle.substring(0, cnMatcher.start()).trim()
                }
            }
        }

        val yearMatcher = YEAR_PATTERN.matcher(cleanTitle)
        if (yearMatcher.find()) {
            year = yearMatcher.group(1) ?: ""
            cleanTitle = cleanTitle.substring(0, yearMatcher.start()).trim()
        }

        cleanTitle = cleanTitle.replace(".", " ").replace("_", " ").trim()

        return ParsedMediaInfo(
            rawName = filename,
            cleanTitle = cleanTitle,
            year = year,
            season = season,
            episode = episode,
            isTvShow = isTvShow
        )
    }

    /** 从任意文本提取年份（如目录名里的 (2020) / .2020）。 */
    fun yearFromText(text: String): String {
        val m = YEAR_PATTERN.matcher(text)
        return if (m.find()) m.group(1) ?: "" else ""
    }

    /**
     * 目录名清理为标题候选：去掉 (2020)/[2020]/.2020 年份与分隔符/括号。
     * 例：旗袍美探(2020) -> 旗袍美探；The.Story.of.Ming.Lan.2018 -> The Story of Ming Lan。
     */
    fun cleanFolderTitle(folderName: String?): String? {
        if (folderName.isNullOrBlank()) return null
        var t = folderName.trim()
        // 去掉 IMDb ID：xxx_tt29313279 /（2024_tt35052751）
        t = t.replace(Regex("_?tt\\d{7,10}"), " ")
        // 去掉全部括号/书名号符号：()（）[]【】《》〈〉「」『』
        t = t.replace(Regex("[()（）\\[\\]【】《》〈〉「」『』]"), " ")
        // 去掉括号内年份：片名(2020) / [2020] / （2020）
        t = t.replace(Regex("[（(【\\[]\\s*(19\\d{2}|20\\d{2})\\s*[)）】\\]]"), " ")
        // 去掉状态/集数后缀：片名（完结）/片名（全73集）/片名【更新中】
        t = t.replace(Regex("[（(【\\[]\\s*(完结|更新中|连载中|全\\d{1,3}集|共\\d{1,3}集)\\s*[)）】\\]]"), " ")
        // 去掉尾部状态词：片名.完结 / 片名 - 更新中
        t = t.replace(Regex("[._\\-\\s]*(完结|更新中|连载中)\\s*$"), " ")
        // 去掉尾部年份：片名.2020 / 片名 - 2020
        t = t.replace(Regex("[._\\-\\s]+(19\\d{2}|20\\d{2})\\s*$"), " ")
        t = t.replace(Regex("[.\\-_]"), " ")
        return t.replace(Regex("\\s+"), " ").trim()
    }

    /** 标题候选：剥离纯英文 token 与数字开头的混合 token（Mayor of Kingstown / Season 3 / 4K / 119G / 1080p），
     *  但保护中文集号（第3季的 3 / 全73集的 73 不剥），用于中英混杂目录名。 */
    fun stripAsciiTokens(title: String): String =
        title.replace(Regex("[A-Za-z][A-Za-z0-9]*|(?<![\\p{L}\\p{N}_])\\d+[A-Za-z]*"), " ")
            .replace(Regex("\\s+"), " ").trim()

    /** 标题候选：剥离季/集标记（第3季 / 第1集 / 全73集 / 共26集）。 */
    fun stripSeasonMarker(title: String): String =
        title.replace(Regex("(?:第|全|共|总)?\\s*\\d{1,3}\\s*[季集话回]"), " ")
            .replace(Regex("\\s+"), " ").trim()

    /** 标题候选：剥离季/集/Disc 标签 token（S04 / S01E03 / Disc01 / EP12），用于从文件名提取纯剧名。 */
    fun stripJunkTokens(title: String): String =
        title.replace(Regex("(?i)\\b(s\\d{1,2}(?:e\\d{1,3})?|disc\\d{1,3}|ep\\d{1,3}|e\\d{1,3}|dvd\\d?)\\b"), " ")
            .replace(Regex("\\s+"), " ").trim()

    /** 是否为分类目录词（电影/电视剧/movies 等），不作为标题。 */
    fun isCategoryWord(title: String): Boolean {
        val t = title.trim().lowercase()
        return t in CATEGORY_WORDS
    }

    /**
     * 文件夹优先解析：标题优先取【父目录名】（剧集/电影目录名往往规范），
     * 目录名缺失或为分类词时回退文件名；集数仍从文件名解析；年份回退取目录名里的年份。
     */
    fun parseWithFolder(fileName: String, folderName: String?): ParsedMediaInfo {
        val fromFile = parse(fileName)
        val folder = cleanFolderTitle(folderName)
        val finalTitle = if (folder != null && folder.isNotBlank() && !isCategoryWord(folder)) {
            folder
        } else {
            fromFile.cleanTitle
        }
        val finalYear = fromFile.year.ifBlank { yearFromText(folderName ?: "") }
        return fromFile.copy(cleanTitle = finalTitle, year = finalYear)
    }

    /** 纯数字文件名 -> 集号（如 01.mp4 -> 1）；非纯数字返回 0。用于确认是剧集后补集号。 */
    fun numericEpisodeOf(fileName: String): Int {
        val name = fileName.substringBeforeLast(".")
        return if (name.matches(Regex("\\d{1,3}"))) name.toIntOrNull() ?: 0 else 0
    }
}
