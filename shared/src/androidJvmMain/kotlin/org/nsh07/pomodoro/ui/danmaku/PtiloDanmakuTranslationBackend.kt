package org.nsh07.pomodoro.ui.danmaku

import org.nsh07.pomodoro.ui.translateInspectorTexts
import org.ptilo.core.domain.PtiloSettings

internal actual suspend fun translateDanmakuTexts(
    texts: List<String>,
    settings: PtiloSettings,
): Result<List<String>> = translateInspectorTexts(texts, settings)
