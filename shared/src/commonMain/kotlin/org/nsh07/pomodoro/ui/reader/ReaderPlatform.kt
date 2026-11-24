package org.nsh07.pomodoro.ui.reader

import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.StateFlow
import org.ptilo.core.domain.reader.ReaderPreferences
import org.ptilo.core.domain.reader.ReaderUtterance

internal data class ReaderImportedText(val identity: String, val title: String, val text: String)
internal data class ReaderSpeechState(
    val status: String = "idle",
    val offset: Int? = null,
    val endOffset: Int? = null,
    val error: String? = null
)
internal interface ReaderPlatform {
    val speech: StateFlow<ReaderSpeechState>
    val speechAvailable: Boolean
    val supportsBrightness: Boolean
    val supportsFullscreen: Boolean
    val supportsKeepScreen: Boolean
    suspend fun importTxt(): ReaderImportedText?
    fun speak(segments: List<ReaderUtterance>, preferences: ReaderPreferences)
    fun pause()
    fun resume()
    fun skipPrevious() {}
    fun skipNext() {}
    fun updateSpeechPreferences(preferences: ReaderPreferences) {}
    fun stop()
    fun dispose()
    fun openTtsSettings() {}
}
@Composable
internal expect fun rememberReaderPlatform(): ReaderPlatform
@Composable
internal expect fun ReaderWindowEffect(platform: ReaderPlatform, preferences: ReaderPreferences, chromeVisible: Boolean)
