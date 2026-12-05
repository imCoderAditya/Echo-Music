package com.xt.music.playback



import com.xt.music.playback.*
import echo.music.iad1tya.playback.*
import androidx.core.net.toUri
import androidx.media3.datasource.DataSpec
import com.xt.music.utils.InnerTubeXResolver
import com.xt.music.utils.PlayerClient
import com.xt.music.utils.YTPlayerUtils.PlaybackData

internal data class ResolvedStream(
  val url: String,
  val expiresAtMs: Long,
  val headers: Map<String, String>,
  val isFromExtension: Boolean = false,
) {
  fun resolve(dataSpec: DataSpec): DataSpec =
    dataSpec
      .buildUpon()
      .setUri(url.toUri())
      .setHttpRequestHeaders(dataSpec.httpRequestHeaders + headers)
      .build()

  companion object {
    fun from(
      playbackData: PlaybackData,
      nowMs: Long = System.currentTimeMillis(),
      isFromExtension: Boolean = false,
    ): ResolvedStream =
      ResolvedStream(
        url = playbackData.streamUrl,
        expiresAtMs = nowMs + playbackData.streamExpiresInSeconds * 1000L,
        headers =
          playbackData.headers
            ?: InnerTubeXResolver.headersFor(playbackData.streamUrl)
            ?: PlayerClient.forStreamUrl(playbackData.streamUrl).mediaHeaders(),
        isFromExtension = isFromExtension,
      )
  }
}
