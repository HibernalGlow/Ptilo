/*
 * Reusable, low-friction inline translation state for Ptilo surfaces.
 *
 * Mirrors Flare's translation UX conceptually (a single globe toggle with
 * Hidden / Translating / Translated / Failed states and a retry affordance),
 * but stays independent of any network engine so it can be reused and tested
 * on every target. The network bridge lives in androidJvmMain.
 */
package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.TranslateDisplayStyle
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.language

enum class TranslationDisplayState {
    Hidden,
    Translating,
    Translated,
    Failed,
}

data class TranslatableField(val key: String, val text: String)

data class TranslationBatch(
    val fields: List<TranslatableField>,
    val keyToIndex: Map<String, Int>,
)

/** The engine translates joined newline-separated lines, so a stray line break corrupts alignment. */
fun sanitizeTranslationLine(raw: String): String = raw.replace(Regex("\\s+"), " ").trim()

/**
 * Sanitizes, drops blank entries and deduplicates by text. Every original key keeps a pointer to
 * its (possibly shared) batch index so results can be fanned back out to all fields.
 */
fun prepareTranslationBatch(fields: List<TranslatableField>): TranslationBatch {
    val prepared = mutableListOf<TranslatableField>()
    val keyToIndex = HashMap<String, Int>(fields.size)
    for (field in fields) {
        val text = sanitizeTranslationLine(field.text)
        if (text.isEmpty()) continue
        val existing = prepared.indexOfFirst { it.text == text }
        val index = if (existing >= 0) {
            existing
        } else {
            prepared.add(field.copy(text = text))
            prepared.lastIndex
        }
        keyToIndex[field.key] = index
    }
    return TranslationBatch(prepared, keyToIndex)
}

/** Maps batch results back to field keys, tolerating missing or extra result lines. */
fun mapTranslationResults(batch: TranslationBatch, results: List<String>): Map<String, String> {
    val translations = HashMap<String, String>(batch.keyToIndex.size)
    batch.keyToIndex.forEach { (key, index) ->
        val translated = results.getOrNull(index)?.let(::sanitizeTranslationLine)
        if (!translated.isNullOrEmpty()) translations[key] = translated
    }
    return translations
}

/**
 * Formats a translated string according to the user's preferred display style:
 * - [TranslateDisplayStyle.REPLACE]: returns the translation alone.
 * - [TranslateDisplayStyle.BILINGUAL]: shows original + [bilingualSeparator] + translation
 *   (unless original and translation are identical after trimming).
 */
fun formatTranslatedDisplayText(
    original: String,
    translated: String,
    style: TranslateDisplayStyle,
    bilingualSeparator: String = "\n",
): String {
    val cleanTranslated = translated.trim()
    if (cleanTranslated.isEmpty()) return original
    val cleanOriginal = original.trim()
    if (style == TranslateDisplayStyle.BILINGUAL &&
        cleanOriginal.isNotEmpty() &&
        !cleanOriginal.equals(cleanTranslated, ignoreCase = true)
    ) {
        return "$cleanOriginal$bilingualSeparator$cleanTranslated"
    }
    return cleanTranslated
}

fun fieldKeyTitle(illustId: Long): String = "illust:$illustId:title"
fun fieldKeyAuthor(authorId: Long): String = "artist:$authorId:name"
fun fieldKeyCaption(illustId: Long): String = "illust:$illustId:caption"
fun fieldKeyTag(name: String): String = "tag:$name"
fun fieldKeyCommentBody(commentId: Long): String = "comment:$commentId:body"
fun fieldKeyCommentUser(commentId: Long): String = "comment:$commentId:user"

/** All translatable fields of one artwork, in a stable order. Server-provided tag translations are kept. */
fun buildInspectorFields(
    illust: IllustSummaryDto,
    tags: List<WorkTagDto>,
    comments: List<IllustCommentDto>,
    caption: String,
): List<TranslatableField> = buildList {
    add(TranslatableField(fieldKeyTitle(illust.id), illust.title))
    add(TranslatableField(fieldKeyAuthor(illust.authorId), illust.authorName))
    add(TranslatableField(fieldKeyCaption(illust.id), caption))
    tags.filter { it.translatedName.isNullOrBlank() }.forEach { tag ->
        add(TranslatableField(fieldKeyTag(tag.name), tag.name))
    }
    comments.forEach { comment ->
        add(TranslatableField(fieldKeyCommentBody(comment.id), comment.comment))
        add(TranslatableField(fieldKeyCommentUser(comment.id), comment.userName))
    }
}

/**
 * In-memory translation state for one surface. Portable and UI-agnostic: the caller injects the
 * engine as a `backend` lambda, so no API key or settings ever live in this state.
 */
@Stable
class PtiloTextTranslationState internal constructor() {
    private val _state = mutableStateOf(TranslationDisplayState.Hidden)
    val state: TranslationDisplayState get() = _state.value
    private val _translations = mutableStateOf<Map<String, String>>(emptyMap())
    val translations: Map<String, String> get() = _translations.value
    private val _error = mutableStateOf<String?>(null)
    val error: String? get() = _error.value
    private val _targetLang = mutableStateOf("")
    val targetLang: String get() = _targetLang.value

    /** Returns the translated text formatted by [style] when available, otherwise the original. */
    fun translated(
        key: String,
        original: String,
        style: TranslateDisplayStyle = TranslateDisplayStyle.REPLACE,
        bilingualSeparator: String = "\n",
    ): String = when (state) {
        TranslationDisplayState.Hidden, TranslationDisplayState.Failed -> original
        TranslationDisplayState.Translating, TranslationDisplayState.Translated -> {
            val translatedText = translations[key]?.takeIf { it.isNotEmpty() } ?: return original
            formatTranslatedDisplayText(original, translatedText, style, bilingualSeparator)
        }
    }

    suspend fun translate(
        fields: List<TranslatableField>,
        targetLang: String,
        backend: suspend (List<String>) -> Result<List<String>>,
    ): TranslationDisplayState {
        val batch = prepareTranslationBatch(fields)
        if (batch.fields.isEmpty()) {
            restore()
            return state
        }
        _targetLang.value = targetLang
        _state.value = TranslationDisplayState.Translating
        _error.value = null
        try {
            val result = backend(batch.fields.map { it.text })
            result.fold(
                onSuccess = { results ->
                    val mapped = mapTranslationResults(batch, results)
                    if (mapped.isEmpty()) {
                        _error.value = "译文为空"
                        _state.value = TranslationDisplayState.Failed
                    } else {
                        _translations.value = mapped
                        _state.value = TranslationDisplayState.Translated
                    }
                },
                onFailure = { failure ->
                    _error.value = failure.message?.takeIf { it.isNotBlank() } ?: "翻译失败"
                    _state.value = TranslationDisplayState.Failed
                },
            )
        } catch (cancelled: CancellationException) {
            restore()
            throw cancelled
        }
        return state
    }

    /** Instant, offline: restores all originals without touching the network. */
    fun restore() {
        _state.value = TranslationDisplayState.Hidden
        _translations.value = emptyMap()
        _error.value = null
    }
}

@Composable
fun rememberPtiloTextTranslationState(): PtiloTextTranslationState = remember { PtiloTextTranslationState() }

/**
 * A detail surface provides one translate toggle; each layout's existing action row renders it in
 * place. Keeping it in the row (instead of floating over the artwork) avoids covering the image.
 */
val LocalPtiloTranslateAction = compositionLocalOf<(@Composable () -> Unit)?> { null }

@Composable
fun PtiloTranslateActionSlot() {
    LocalPtiloTranslateAction.current?.invoke()
}

fun IllustSummaryDto.withTranslatedText(
    translation: PtiloTextTranslationState,
    style: TranslateDisplayStyle = TranslateDisplayStyle.REPLACE,
): IllustSummaryDto = copy(
    title = translation.translated(fieldKeyTitle(id), title, style, bilingualSeparator = "\n"),
    authorName = translation.translated(fieldKeyAuthor(authorId), authorName, style, bilingualSeparator = " · "),
)

fun WorkTagDto.withTranslatedText(
    translation: PtiloTextTranslationState,
    style: TranslateDisplayStyle = TranslateDisplayStyle.REPLACE,
): WorkTagDto =
    if (!translatedName.isNullOrBlank()) {
        if (style == TranslateDisplayStyle.BILINGUAL &&
            translation.state == TranslationDisplayState.Translated &&
            !name.equals(translatedName, ignoreCase = true)
        ) {
            copy(translatedName = "$name · $translatedName")
        } else {
            this
        }
    } else {
        copy(translatedName = translation.translated(fieldKeyTag(name), name, style, bilingualSeparator = " · "))
    }

fun IllustCommentDto.withTranslatedText(
    translation: PtiloTextTranslationState,
    style: TranslateDisplayStyle = TranslateDisplayStyle.REPLACE,
): IllustCommentDto = copy(
    userName = translation.translated(fieldKeyCommentUser(id), userName, style, bilingualSeparator = " · "),
    comment = translation.translated(fieldKeyCommentBody(id), comment, style, bilingualSeparator = "\n"),
)

/**
 * One compact, icon-only globe toggle. This is the deliberately "简洁标题": no text label,
 * just a globe with a short tooltip and an accessible state description.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloTranslateToggleButton(
    state: TranslationDisplayState,
    onToggle: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val failed = state == TranslationDisplayState.Failed
    val translated = state == TranslationDisplayState.Translated
    val label = when (state) {
        TranslationDisplayState.Hidden -> "翻译"
        TranslationDisplayState.Translating -> "翻译中"
        TranslationDisplayState.Translated -> "显示原文"
        TranslationDisplayState.Failed -> "翻译失败 · 重试"
    }
    val containerColor by animateColorAsState(
        targetValue = if (failed) {
            colorScheme.errorContainer
        } else if (translated) {
            colorScheme.primaryContainer
        } else {
            colorScheme.surfaceContainerHigh
        },
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "translate_toggle_container",
    )
    val contentColor by animateColorAsState(
        targetValue = if (failed) {
            colorScheme.onErrorContainer
        } else if (translated) {
            colorScheme.onPrimaryContainer
        } else {
            colorScheme.onSurfaceVariant
        },
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "translate_toggle_content",
    )

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
        modifier = modifier,
    ) {
        FilledTonalIconToggleButton(
            checked = translated,
            onCheckedChange = { if (failed) onRetry() else onToggle() },
            enabled = state != TranslationDisplayState.Translating,
            shapes = IconButtonDefaults.toggleableShapes(),
            colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                containerColor = containerColor,
                contentColor = contentColor,
                checkedContainerColor = containerColor,
                checkedContentColor = contentColor,
            ),
            modifier = Modifier
                .size(48.dp)
                .semantics { stateDescription = label },
        ) {
            if (state == TranslationDisplayState.Translating) {
                LoadingIndicator(Modifier.size(20.dp))
            } else {
                Icon(
                    painter = painterResource(Res.drawable.language),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}
