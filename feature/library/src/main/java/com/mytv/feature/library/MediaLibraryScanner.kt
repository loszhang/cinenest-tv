package com.mytv.feature.library

import com.mytv.core.database.MediaDao
import com.mytv.core.database.MediaEntity
import com.mytv.core.model.CloudStorage
import com.mytv.core.model.FileNode
import com.mytv.core.model.MediaType
import com.mytv.core.model.Result
import com.mytv.core.model.ScanProgress
import com.mytv.core.model.StorageConfig
import com.mytv.library.scraper.FilenameParser
import com.mytv.library.scraper.ParsedMediaInfo
import com.mytv.library.scraper.TmdbScraper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

/** 扫描进度（UI 观察）。-- 使用 core:model.ScanProgress */

/**
 * 媒体库扫描器（Phase 3.2）：
 * 1. 递归遍历 OpenList 根路径
 * 2. FilenameParser 解析片名/类型/集数
 * 3. TmdbScraper 搜索匹配（电影按年份、剧集按片名）
 * 4. 写入 Room；上报进度
 */
class MediaLibraryScanner(
    private val cloudStorage: CloudStorage = com.mytv.storage.openlist.OpenListStorage(),
    private val scraper: TmdbScraper = TmdbScraper(),
    private val dao: MediaDao,
) {
    private val _progress = MutableStateFlow(ScanProgress())
    val progress: StateFlow<ScanProgress> = _progress.asStateFlow()

    private val videoExtensions = setOf(
        "mkv", "mp4", "avi", "mov", "wmv", "flv", "ts", "m4v", "webm", "rmvb", "rm", "iso",
    )

    /** 停止扫描标志：UI 线程写、扫描协程读，需跨线程可见。 */
    @Volatile
    private var cancelled = false

    /** 匹配阶段并发 worker 数：TMDB 免费 key 限流内，网络 IO 并行收益最大。 */
    private val MATCH_CONCURRENCY = 4

    /** 收集阶段并发 listFiles 数：避免过多并发请求压垮 OpenList 服务器。 */
    private val COLLECT_CONCURRENCY = 8

    /**
     * TMDB 全局限速：免费 key 约 50 req/10s（≈5/s），
     * 并发 6 曾触发 429 导致后半段大批“搜索失败”。
     * 全局串行化请求间隔 200ms ≈ 5 req/s，429 兜底在 TmdbScraper 内退避重试。
     */
    private val tmdbRateMutex = Mutex()
    @Volatile
    private var lastTmdbRequestAt = 0L
    private val TMDB_MIN_INTERVAL_MS = 200L

    private suspend fun rateLimitTmdb() {
        tmdbRateMutex.withLock {
            val now = System.currentTimeMillis()
            val wait = lastTmdbRequestAt + TMDB_MIN_INTERVAL_MS - now
            if (wait > 0) delay(wait)
            lastTmdbRequestAt = System.currentTimeMillis()
        }
    }

    /** 请求停止当前扫描/重扫；在下一个文件处理前生效，已完成的文件保留。 */
    fun stopScan() {
        cancelled = true
    }

    suspend fun scan(
        config: StorageConfig,
        rootPath: String,
        tmdbApiKey: String,
        forceRescan: Boolean = false,
        matcherUrl: String = "",
    ) {
        cancelled = false
        _progress.value = ScanProgress(isScanning = true)

        // 1. 登录
        val loginResult = withContext(Dispatchers.IO) { cloudStorage.login(config) }
        if (loginResult is Result.Error) {
            _progress.value = ScanProgress(isScanning = false)
            return
        }

        // 2. 并行递归收集视频文件（目录遍历并发，信号量限制 listFiles 并发数）
        val allFiles = mutableListOf<FileNode>()
        val collectSemaphore = Semaphore(COLLECT_CONCURRENCY)
        coroutineScope {
            launch { walk(config, rootPath, allFiles, collectSemaphore) }
        }

        // 收集阶段被停止：直接结束，不进入匹配
        if (cancelled) {
            _progress.value = _progress.value.copy(isScanning = false)
            return
        }

        _progress.value = _progress.value.copy(total = allFiles.size)

        // 2.5 幂等：普通扫描跳过所有已匹配（tmdbId>0）的文件；
        //     强制重扫（forceRescan）只保护【手动绑定】的（matchedBy='manual'），
        //     自动刮削的重新按当前（更智能的）规则匹配，用于纠正旧的不正确匹配。
        val protectedPaths = if (forceRescan) {
            withContext(Dispatchers.IO) { dao.getManualMatchedPlayPaths() }.toSet()
        } else {
            withContext(Dispatchers.IO) { dao.getMatchedPlayPaths() }.toSet()
        }

        // 2.7 MediaMatcher 批量识别：把未保护文件的【原始路径】发给刮削服务，
        //     由服务端（正则 / 后续 AI 模型）利用路径层级综合识别；
        //     命中的直接用服务端结果，未命中/不可达的回退本地候选链。
        //     按父目录去重：同目录文件共享一次匹配结果（如知否 73 集只发 1 条请求）。
        val matcherResults: Map<String, MediaMatcherClient.MatchResult> = if (matcherUrl.isNotBlank()) {
            val toMatch = allFiles.filter { it.path !in protectedPaths }
            if (toMatch.isNotEmpty()) {
                val dirToFiles = toMatch.groupBy { it.path.substringBeforeLast('/') }
                val repPaths = dirToFiles.map { (dir, files) ->
                    "$dir/${files.firstOrNull()?.name ?: ""}"
                }
                val matcherClient = MediaMatcherClient()
                _progress.value = _progress.value.copy(
                    currentFile = "刮削服务识别中… 0/${repPaths.size}",
                )
                val batchResults = matcherClient.batchMatch(
                    baseUrl = matcherUrl,
                    names = repPaths,
                    onBatchComplete = { completed, total ->
                        _progress.value = _progress.value.copy(
                            currentFile = "刮削服务识别中… $completed/$total",
                        )
                    },
                    shouldCancel = { cancelled },
                )
                // 停止请求后不进入下一阶段，避免把“已停止”误报为扫描完成，
                // 同时避免清理本次尚未完整收集/匹配的数据。
                if (cancelled) {
                    _progress.value = _progress.value.copy(
                        isScanning = false,
                        currentFile = "",
                    )
                    return
                }
                val expanded = mutableMapOf<String, MediaMatcherClient.MatchResult>()
                dirToFiles.forEach { (dir, files) ->
                    val repPath = "$dir/${files.firstOrNull()?.name ?: ""}"
                    batchResults[repPath]?.let { result ->
                        files.forEach { file -> expanded[file.path] = result }
                    }
                }
                expanded
            } else {
                emptyMap()
            }
        } else {
            emptyMap()
        }

        // 3. 并行匹配：MediaMatcher 未命中的文件回退本地候选链 + TmdbScraper。
        val scraper = if (tmdbApiKey.isNotBlank()) TmdbScraper(tmdbApiKey) else null
        val matched = AtomicInteger()
        val failed = AtomicInteger()
        val skippedMatched = AtomicInteger()
        val preserved = AtomicInteger()
        val processed = AtomicInteger()
        val nextIndex = AtomicInteger()

        coroutineScope {
            repeat(MATCH_CONCURRENCY) {
                launch(Dispatchers.IO) {
                    while (true) {
                        if (cancelled) break
                        val i = nextIndex.getAndIncrement()
                        if (i >= allFiles.size) break
                        processFile(
                            allFiles[i], forceRescan, protectedPaths, scraper,
                            matcherResults,
                            processed, matched, failed, skippedMatched, preserved,
                        )
                    }
                }
            }
        }

        // 4. 失效清理：删除 DB 中本次扫描未收集到的记录（文件已被删除 / 移出 rootPath）。
        //    保留手动绑定（用户特意维护的匹配），避免清理误伤；取消扫描时不清理。
        if (!cancelled) {
            val dbPaths = withContext(Dispatchers.IO) { dao.getAllPlayPaths() }
            val validSet = allFiles.map { it.path }.toSet()
            val stale = dbPaths.filterNot { it in validSet }
            if (stale.isNotEmpty()) {
                val staleManual = withContext(Dispatchers.IO) { dao.getManualMatchedPlayPaths() }.toSet()
                val toDelete = stale.filterNot { it in staleManual }
                if (toDelete.isNotEmpty()) {
                    withContext(Dispatchers.IO) { dao.deleteByPaths(toDelete) }
                    com.mytv.core.network.AppLog.i(
                        "MediaLibraryScanner",
                        "失效清理: 删除 ${toDelete.size} 条不在扫描范围的旧记录（保留 ${stale.size - toDelete.size} 条手动绑定）",
                    )
                }
            }
        }

        _progress.value = _progress.value.copy(isScanning = false, currentFile = "")
    }

    /** 单文件处理：幂等跳过 -> 解析 -> 候选搜索 -> 入库；计数器与进度由调用方并发更新。 */
    private suspend fun processFile(
        file: FileNode,
        forceRescan: Boolean,
        protectedPaths: Set<String>,
        scraper: TmdbScraper?,
        matcherResults: Map<String, MediaMatcherClient.MatchResult>,
        processed: AtomicInteger,
        matched: AtomicInteger,
        failed: AtomicInteger,
        skippedMatched: AtomicInteger,
        preserved: AtomicInteger,
    ) {
        // 受保护（普通扫描=已匹配；强制重扫=手动绑定）：跳过搜索与写库，保留原数据
        if (file.path in protectedPaths) {
            skippedMatched.incrementAndGet()
            _progress.value = _progress.value.copy(
                scanned = processed.incrementAndGet(),
                skippedMatched = skippedMatched.get(),
                currentFile = file.name,
            )
            return
        }

        // 重扫时需要旧实体：保留播放进度；搜索失败时保留旧匹配（避免降级成未匹配）
        val existing = if (forceRescan) {
            dao.getById(file.path)
        } else {
            null
        }

        // 标题优先取父目录名（剧集/电影目录名往往规范），集数从文件名解析
        // Find non-season parent folder
        val pathParts = file.path.split('/').filter { it.isNotBlank() }
        val rawParent = if (pathParts.size >= 2) pathParts[pathParts.size - 2] else null
        val seasonFolderRegex = Regex("^(season\\s*\\d+|s\\d+|specials|bd|4k|1080p|第\\s*\\d{1,2}\\s*季.*)", RegexOption.IGNORE_CASE)
        var parentIdx = pathParts.size - 2
        while (parentIdx >= 0 && seasonFolderRegex.containsMatchIn(pathParts[parentIdx])) {
            parentIdx--
        }
        val folderName = if (parentIdx >= 0) pathParts[parentIdx] else rawParent

        val categoryFolderRegex = Regex("^(美剧|韩剧|日剧|港剧|台剧|大陆电蛆剧|国产剧|纪录片|动漫|电影|Documentary|TV\\s*Shows)$", RegexOption.IGNORE_CASE)
        val effectiveFolderName = if (folderName != null && categoryFolderRegex.matches(folderName.trim())) {
            null
        } else folderName
        val parsed = FilenameParser.parseWithFolder(file.name, effectiveFolderName)
        val matcherHit = matcherResults[file.path]
        val entity = if (matcherHit != null) {
            // MediaMatcher 命中：用服务端识别结果构建 entity，集号从文件名补
            matched.incrementAndGet()
            val effectiveParsed = if (matcherHit.isTv) {
                val ep = if (parsed.episode > 0) parsed.episode else FilenameParser.numericEpisodeOf(file.name)
                val season = if (matcherHit.season > 0) matcherHit.season
                    else if (parsed.season > 0) parsed.season else 1
                if (ep > 0) parsed.copy(season = season, episode = ep, isTvShow = true)
                else parsed.copy(season = season, isTvShow = true)
            } else {
                parsed.copy(isTvShow = false)
            }
            val displayTitle = matcherHit.title.ifBlank { matcherHit.originalTitle }
            val posterFull = toTmdbImageUrl(matcherHit.posterPath, "w500")
            val backdropFull = toTmdbImageUrl(matcherHit.backdropPath, "w1280")
                .ifBlank { posterFull }
            val newEntity = buildEntity(
                file, effectiveParsed, matcherHit.isTv,
                matcherHit.tmdbId, displayTitle,
                posterFull, backdropFull,
                matcherHit.overview, matcherHit.rating, matcherHit.year,
            )
            if (existing != null) {
                newEntity.copy(
                    lastPlayPositionMs = existing.lastPlayPositionMs,
                    durationMs = existing.durationMs,
                )
            } else {
                newEntity
            }
        } else if (scraper != null) {
            try {
                // 搜索标题候选链：目录名优先（剧名/片名常在目录名）；中英混杂或含 IMDb ID 时
                // 逐步剥离英文与集数标记；仍搜不到再回退文件名解析出的标题。
                val fileParsed = FilenameParser.parse(file.name)
                val candidates = buildSearchCandidates(parsed, fileParsed)
                var best: com.mytv.library.scraper.TmdbSearchResult? = null
                var bestInfo = parsed
                for (candidate in candidates) {
                    rateLimitTmdb()
                    // 有季集号视为剧集：只搜 TV；无季集号优先搜 Movie（电影目录/正片.mp4 等），
                    // 电影搜不到再回退 TV——避免「痴迷」目录被先搜 TV 命中同名剧「痴迷丑闻故事」。
                    val picked = if (candidate.info.isTvShow) {
                        TmdbMatchPicker.pickBest(
                            scraper.searchTvShow(candidate.title),
                            candidate.title, candidate.info.year,
                        )
                    } else {
                        TmdbMatchPicker.pickBest(
                            scraper.searchMovie(candidate.title, candidate.info.year),
                            candidate.title, candidate.info.year,
                        ) ?: TmdbMatchPicker.pickBest(
                            scraper.searchTvShow(candidate.title),
                            candidate.title, candidate.info.year,
                        )
                    }
                    if (picked != null) {
                        best = picked
                        bestInfo = candidate.info
                        break
                    }
                }
                if (best != null) {
                    matched.incrementAndGet()
                    // 命中剧集但文件名无集号（如 01.mp4 / 正片.mp4）：纯数字文件名补集号，否则留 0 待级联/手动
                    val effectiveParsed = if (best.isTvShow && bestInfo.episode == 0) {
                        val n = FilenameParser.numericEpisodeOf(file.name)
                        if (n > 0) bestInfo.copy(season = 1, episode = n) else bestInfo
                    } else {
                        bestInfo
                    }
                    val newEntity = buildEntity(
                        file, effectiveParsed, best.isTvShow,
                        best.tmdbId, best.title, best.posterPath,
                        best.backdropPath, best.overview, best.rating, best.releaseYear,
                    )
                    // 重扫覆盖元数据时保留原播放进度
                    if (existing != null) {
                        newEntity.copy(
                            lastPlayPositionMs = existing.lastPlayPositionMs,
                            durationMs = existing.durationMs,
                        )
                    } else {
                        newEntity
                    }
                } else {
                    // 搜索失败：旧自动匹配保留原数据（不降级成未匹配）；全新文件记为失败
                    if (existing?.tmdbId ?: 0 > 0) {
                        preserved.incrementAndGet()
                        existing!!
                    } else {
                        failed.incrementAndGet()
                        buildUnmatchedEntity(file, parsed)
                    }
                }
            } catch (e: Exception) {
                // 记录失败原因（网络/解析等），便于定位批量失败（如 429 限流、服务器不可达）
                com.mytv.core.network.AppLog.e(
                    "MediaLibraryScanner",
                    "匹配失败: ${com.mytv.core.network.LogRedaction.redactPath(file.path)} 原因=${e.javaClass.simpleName}",
                )
                if (existing?.tmdbId ?: 0 > 0) {
                    preserved.incrementAndGet()
                    existing!!
                } else {
                    failed.incrementAndGet()
                    buildUnmatchedEntity(file, parsed)
                }
            }
        } else {
            // 无 API Key -> 直接入库为未匹配
            buildUnmatchedEntity(file, parsed)
        }

        dao.upsert(entity)
        _progress.value = _progress.value.copy(
            scanned = processed.incrementAndGet(),
            matched = matched.get(),
            failed = failed.get(),
            skippedMatched = skippedMatched.get(),
            preserved = preserved.get(),
            currentFile = file.name,
        )
    }

    /** 目录并行遍历（DFS）：每个子目录一个协程，信号量限制并发 listFiles 数。 */
    private suspend fun walk(
        config: StorageConfig,
        path: String,
        results: MutableList<FileNode>,
        semaphore: Semaphore,
    ) {
        if (cancelled) return
        val result = semaphore.withPermit { cloudStorage.listFiles(path) }
        if (result is Result.Error) return
        val items = (result as Result.Success).data
        coroutineScope {
            for (item in items) {
                if (cancelled) break
                if (item.isDirectory) {
                    launch { walk(config, item.path, results, semaphore) }
                } else if (isVideoFile(item.name)) {
                    synchronized(results) { results.add(item) }
                }
            }
        }
    }

    private fun isVideoFile(name: String): Boolean {
        val ext = name.substringAfterLast(".", "").lowercase()
        return ext in videoExtensions
    }

    /** 单个搜索候选：标题 + 对应解析信息（季/集号/年份随候选走）。 */
    private data class SearchCandidate(val title: String, val info: ParsedMediaInfo)

    /**
     * 构建搜索标题候选链：目录名优先；中英混杂逐步剥离；目录名搜不到回退文件名。
     * 例：`市长先生 第3季_Mayor of Kingstown Season 3（2024_tt29313279）`
     *   -> 市长先生 第3季 Mayor of Kingstown Season 3 2024
     *   -> 市长先生 第3季 -> 市长先生（最终命中）
     * 例：`S01.英语.简繁中字 DIY.../Sherlock.S04.Disc01.iso`
     *   -> Sherlock S04 Disc01 -> Sherlock（回退文件名命中）
     */
    private fun buildSearchCandidates(
        folderParsed: com.mytv.library.scraper.ParsedMediaInfo,
        fileParsed: com.mytv.library.scraper.ParsedMediaInfo,
    ): List<SearchCandidate> {
        val out = mutableListOf<SearchCandidate>()
        val genericBlacklist = setOf(
            "season 1", "season 2", "season 3", "season 4", "season 5",
            "s01", "s02", "s03", "s04", "s05", "specials", "4k", "1080p", "720p",
            "美剧", "韩剧", "日剧", "港剧", "台剧", "大陆电蛆剧", "国产剧", "纪录片", "动漫", "电影"
        )
        fun add(title: String, info: ParsedMediaInfo) {
            val t = title.trim()
            if (t.isNotBlank() && t.lowercase() !in genericBlacklist && !FilenameParser.isCategoryWord(t) && out.none { it.title == t }) {
                // 纯数字/纯符号标题（如 01.mp4 / 06）无搜索语义，跳过，避免 TMDB 搜 "01" 误配无关剧
                if (Regex("^[0-9\\s.\\-_]+$").matches(t)) return
                out.add(SearchCandidate(t, info))
            }
        }
        // 1. Raw folder name
        add(folderParsed.cleanTitle, folderParsed)
        val folderCleaned = FilenameParser.stripJunkTokens(folderParsed.cleanTitle)
        add(folderCleaned, folderParsed)
        add(FilenameParser.stripSeasonMarker(folderCleaned), folderParsed)
        add(FilenameParser.stripAsciiTokens(folderCleaned), folderParsed)
        add(FilenameParser.stripSeasonMarker(FilenameParser.stripAsciiTokens(folderCleaned)), folderParsed)

        // 2. Raw file name
        add(fileParsed.cleanTitle, fileParsed)
        val fileCleaned = FilenameParser.stripJunkTokens(fileParsed.cleanTitle)
        add(fileCleaned, fileParsed)
        add(FilenameParser.stripAsciiTokens(fileCleaned), fileParsed)
        return out
    }

    private fun toTmdbImageUrl(path: String, size: String): String {
        if (path.isBlank()) return ""
        return if (path.startsWith("http", ignoreCase = true)) {
            path
        } else {
            "https://image.tmdb.org/t/p/$size$path"
        }
    }

    private fun buildEntity(
        file: FileNode,
        parsed: com.mytv.library.scraper.ParsedMediaInfo,
        isTvShow: Boolean,
        tmdbId: Int,
        title: String,
        posterPath: String,
        backdropPath: String,
        overview: String,
        rating: Double,
        releaseYear: String,
    ): MediaEntity {
        return if (isTvShow) {
            MediaEntity(
                id = file.path,
                title = "$title S${"%02d".format(parsed.season)}E${"%02d".format(parsed.episode)}",
                mediaType = MediaType.EPISODE,
                tmdbId = tmdbId,
                matchedBy = "auto",
                posterPath = posterPath,
                backdropPath = backdropPath,
                overview = overview,
                rating = rating,
                releaseYear = releaseYear,
                tvShowTitle = title,
                seasonNumber = parsed.season,
                episodeNumber = parsed.episode,
                playPath = file.path,
            )
        } else {
            MediaEntity(
                id = file.path,
                title = title,
                mediaType = MediaType.MOVIE,
                tmdbId = tmdbId,
                matchedBy = "auto",
                posterPath = posterPath,
                backdropPath = backdropPath,
                overview = overview,
                rating = rating,
                releaseYear = releaseYear,
                playPath = file.path,
            )
        }
    }

    private fun buildUnmatchedEntity(
        file: FileNode,
        parsed: com.mytv.library.scraper.ParsedMediaInfo,
    ): MediaEntity {
        return if (parsed.isTvShow) {
            MediaEntity(
                id = file.path,
                title = "${parsed.cleanTitle} S${"%02d".format(parsed.season)}E${"%02d".format(parsed.episode)}",
                mediaType = MediaType.EPISODE,
                tvShowTitle = parsed.cleanTitle,
                seasonNumber = parsed.season,
                episodeNumber = parsed.episode,
                playPath = file.path,
            )
        } else {
            MediaEntity(
                id = file.path,
                title = parsed.cleanTitle.ifBlank { file.name },
                mediaType = MediaType.MOVIE,
                playPath = file.path,
            )
        }
    }
}
