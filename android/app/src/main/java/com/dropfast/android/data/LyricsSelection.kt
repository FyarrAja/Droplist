package com.dropfast.android.data

import com.dropfast.android.model.LyricsData
import com.dropfast.android.model.LyricsProvider

internal fun selectLyrics(
    provider: LyricsProvider,
    youtube: () -> LyricsData?,
    lrclib: () -> LyricsData?
): LyricsData? {
    if (provider == LyricsProvider.YOUTUBE) return youtube()
    if (provider == LyricsProvider.LRCLIB) return lrclib()
    val yt = runCatching(youtube).getOrNull()
    if (yt != null && yt.synced) return yt
    val lrc = runCatching(lrclib).getOrNull()
    return if (lrc != null && (lrc.synced || yt == null)) lrc else yt
}
