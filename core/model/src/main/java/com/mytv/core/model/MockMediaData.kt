package com.mytv.core.model

data class EpisodeMock(
    val season: Int,
    val episode: Int,
    val title: String,
    val status: String, // 已看完 / 40% / 未看
    val playPath: String = "",
)

object MockMediaData {
    val sampleMovies = listOf(
        MediaItem(
            id = "mock_1",
            title = "星际穿越",
            originalTitle = "Interstellar",
            mediaType = MediaType.MOVIE,
            tmdbId = 157336,
            posterPath = "https://image.tmdb.org/t/p/w500/gEU2QniE6E77NI6lCU6MxlNBvIx.jpg",
            backdropPath = "https://image.tmdb.org/t/p/w1280/xJHokMbljvjADYdit5fKjVQsXvh.jpg",
            overview = "近未来的地球黄沙遍野，小麦、秋葵等基础农作物相继枯萎...",
            rating = 8.6,
            releaseYear = "2014",
            playPath = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"
        ),
        MediaItem(
            id = "mock_2",
            title = "盗梦空间",
            originalTitle = "Inception",
            mediaType = MediaType.MOVIE,
            tmdbId = 27205,
            posterPath = "https://image.tmdb.org/t/p/w500/oYuLEydvwz1zzUhAcWug5ERjWh.jpg",
            backdropPath = "https://image.tmdb.org/t/p/w1280/8ZTVqvKDQ8emSGUEMjsS4yHAjE9.jpg",
            overview = "道姆·柯布是一名经验丰富的盗贼，在人们精神状态最脆弱的梦境深处...",
            rating = 8.4,
            releaseYear = "2010",
            playPath = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4"
        ),
        MediaItem(
            id = "mock_3",
            title = "奥本海默",
            originalTitle = "Oppenheimer",
            mediaType = MediaType.MOVIE,
            tmdbId = 872585,
            posterPath = "https://image.tmdb.org/t/p/w500/8Gxv8gSFCU0XGDykEGv7zR1n2ua.jpg",
            backdropPath = "https://image.tmdb.org/t/p/w1280/fm6KqXpk3M2HVveHwCrBSSBaO0V.jpg",
            overview = "讲述了美国“曼哈顿计划”的领导者、理论物理学家罗伯特·奥本海默...",
            rating = 8.1,
            releaseYear = "2023",
            playPath = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4"
        )
    )

    val sampleFiles = listOf(
        FileNode("f1", "星际穿越.2014.2160p.WEB-DL.mkv", "/115/电影/星际穿越.mkv", size = 15485760000L, isDirectory = false, type = FileType.VIDEO),
        FileNode("f2", "盗梦空间.2010.1080p.Bluray.mkv", "/115/电影/盗梦空间.mkv", size = 8485760000L, isDirectory = false, type = FileType.VIDEO),
        FileNode("f3", "奥本海默.2023.IMAX.2160p.mkv", "/115/电影/奥本海默.mkv", size = 22485760000L, isDirectory = false, type = FileType.VIDEO)
    )

    val sampleShows = listOf(
        MediaItem(
            id = "mock_show_1",
            title = "三体",
            originalTitle = "Three-Body",
            mediaType = MediaType.TV_SHOW,
            tmdbId = 45720,
            posterPath = "https://image.tmdb.org/t/p/w500/xeM8WwJx5lD6F9JPeERXv5jvJ3L.jpg",
            backdropPath = "https://image.tmdb.org/t/p/w1280/zZlhPZgY4eFAJFY5mW3jI6ZbYcX.jpg",
            overview = "纳米物理学家汪淼与刑警史强共同揭开了地外文明“三体”世界的神秘面纱…",
            rating = 8.1,
            releaseYear = "2023",
            playPath = ""
        ),
        MediaItem(
            id = "mock_show_2",
            title = "漫长的季节",
            originalTitle = "The Long Season",
            mediaType = MediaType.TV_SHOW,
            tmdbId = 0,
            posterPath = "",
            backdropPath = "",
            overview = "桦林小城，三个老伙计追查一桩跨越二十年的悬案。",
            rating = 9.4,
            releaseYear = "2023",
            playPath = ""
        ),
    )

    /** 继续观看：标题带集数，进度条宽度按比例。 */
    val continueWatching = listOf(
        MediaItem(
            id = "mock_cw_1",
            title = "三体 S01E03",
            originalTitle = "",
            mediaType = MediaType.TV_SHOW,
            posterPath = "https://image.tmdb.org/t/p/w500/xeM8WwJx5lD6F9JPeERXv5jvJ3L.jpg",
            rating = 0.0,
            releaseYear = "",
            lastPlayPositionMs = 60000 * 18, // 40%
            durationMs = 60000 * 45,
            playPath = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
            updatedAt = 1,
        ),
        MediaItem(
            id = "mock_cw_2",
            title = "星际穿越",
            originalTitle = "",
            mediaType = MediaType.MOVIE,
            posterPath = "https://image.tmdb.org/t/p/w500/gEU2QniE6E77NI6lCU6MxlNBvIx.jpg",
            rating = 0.0,
            releaseYear = "",
            lastPlayPositionMs = 60000 * 23, // 70%
            durationMs = 60000 * 169,
            playPath = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4",
            updatedAt = 2,
        ),
        MediaItem(
            id = "mock_cw_3",
            title = "奥本海默",
            originalTitle = "",
            mediaType = MediaType.MOVIE,
            posterPath = "https://image.tmdb.org/t/p/w500/8Gxv8gSFCU0XGDykEGv7zR1n2ua.jpg",
            rating = 0.0,
            releaseYear = "",
            lastPlayPositionMs = 60000 * 6, // 20%
            durationMs = 60000 * 180,
            playPath = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
            updatedAt = 3,
        ),
    )

    /** 剧集详情季集（线框 show 屏）。 */
    val sampleEpisodes = listOf(
        EpisodeMock(1, 1, "第一集：宇宙闪烁", "已看完"),
        EpisodeMock(1, 2, "第二集：台球与农场主", "40%"),
        EpisodeMock(1, 3, "第三集：射手与农场主", "未看"),
        EpisodeMock(1, 4, "第四集：三体游戏", "未看"),
        EpisodeMock(2, 1, "第一集（第二季）", "未看"),
        EpisodeMock(2, 2, "第二集（第二季）", "未看"),
    )

    /** 播放器弹幕示例行（线框 player 屏）。 */
    val sampleDanmaku = listOf(
        "这条是网络弹幕示例",
        "自动 match · 可偏移",
        "不读本地 xml",
    )
}

class MockCloudStorage : CloudStorage {
    override suspend fun login(config: StorageConfig): Result<String> {
        return Result.Success("mock_token_123456")
    }

    override suspend fun listFiles(path: String): Result<List<FileNode>> {
        return Result.Success(MockMediaData.sampleFiles)
    }

    override suspend fun getPlayUrl(path: String): Result<String> {
        return Result.Success("https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4")
    }
}
