package com.mytv.feature.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.mytv.core.model.DEFAULT_PLAYBACK_UA

class TvVideoPlayer(private val context: Context) {

    private var player: ExoPlayer? = null

    /** 固定 UA（design-openlist-115-v1.md §4：换链与 ExoPlayer 必须一致）。 */
    var userAgent: String = DEFAULT_PLAYBACK_UA

    fun initializePlayer(): ExoPlayer {
        val newPlayer = ExoPlayer.Builder(context).build()
        this.player = newPlayer
        return newPlayer
    }

    fun playUrl(url: String, headers: Map<String, String> = emptyMap()) {
        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(userAgent)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(15000)

        val mergedHeaders = headers.toMutableMap().apply {
            if (!containsKey("User-Agent")) put("User-Agent", userAgent)
        }
        httpDataSourceFactory.setDefaultRequestProperties(mergedHeaders)

        val mediaSource = ProgressiveMediaSource.Factory(httpDataSourceFactory)
            .createMediaSource(MediaItem.fromUri(Uri.parse(url)))

        player?.apply {
            setMediaSource(mediaSource)
            prepare()
            playWhenReady = true
        }
    }

    fun pause() {
        player?.pause()
    }

    fun resume() {
        player?.play()
    }

    fun seekTo(positionMs: Long) {
        player?.seekTo(positionMs)
    }

    fun release() {
        player?.release()
        player = null
    }

    fun getPlayer(): ExoPlayer? = player

    // ---- 状态查询（供 Compose 轮询） ----

    fun isPlaying(): Boolean = player?.isPlaying ?: false

    fun currentPositionMs(): Long = player?.currentPosition ?: 0L

    fun durationMs(): Long {
        val d = player?.duration ?: 0L
        return if (d > 0) d else 0L
    }

    fun isBuffering(): Boolean =
        player?.playbackState == Player.STATE_BUFFERING
}
