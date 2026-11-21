package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.globe
import tomato.shared.generated.resources.open_in_browser
import tomato.shared.generated.resources.settings

/**
 * 跨平台外部程序打开桥接：
 * - Desktop (JVM): 支持调用系统默认程序 (`Desktop.open` / `browse`) 或用户指定的应用程序/可执行文件；
 * - Android: 通过 `FileProvider` + `ACTION_VIEW` 调用系统默认程序或系统应用选择器 (`Intent.createChooser`)。
 */
internal interface PtiloExternalOpener {
    val supportsCustomProgramPath: Boolean
    suspend fun pickProgram(title: String): String?
    suspend fun openFile(
        fileName: String,
        bytes: ByteArray,
        mimeType: String,
        programPath: String? = null
    ): Result<Unit>

    suspend fun openUrl(
        url: String,
        programPath: String? = null
    ): Result<Unit>
}

@Composable
internal expect fun rememberPtiloExternalOpener(): PtiloExternalOpener

internal const val ANDROID_CHOOSER_PROGRAM_MARKER = "__PTILO_ANDROID_CHOOSER__"

internal fun externalProgramDisplayName(programPath: String): String {
    val trimmed = programPath.trim().trimEnd('/', '\\')
    if (trimmed.isBlank()) return ""
    val fileName = trimmed.substringAfterLast('/').substringAfterLast('\\')
    return fileName
        .removeSuffix(".app")
        .removeSuffix(".exe")
        .ifBlank { trimmed }
}

internal fun sanitizeExternalFileName(raw: String, fallback: String): String {
    val cleaned = raw
        .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]+"), "_")
        .trim()
        .trim('.')
    return cleaned.ifBlank { fallback }.take(80)
}

internal fun detectImageExtensionAndMime(bytes: ByteArray, fallbackUrl: String = ""): Pair<String, String> {
    if (bytes.size >= 8 &&
        bytes[0] == 0x89.toByte() &&
        bytes[1] == 0x50.toByte() &&
        bytes[2] == 0x4E.toByte() &&
        bytes[3] == 0x47.toByte()
    ) {
        return "png" to "image/png"
    }
    if (bytes.size >= 3 &&
        bytes[0] == 0xFF.toByte() &&
        bytes[1] == 0xD8.toByte() &&
        bytes[2] == 0xFF.toByte()
    ) {
        return "jpg" to "image/jpeg"
    }
    if (bytes.size >= 6) {
        val header6 = bytes.copyOfRange(0, 6).decodeToString()
        if (header6 == "GIF87a" || header6 == "GIF89a") {
            return "gif" to "image/gif"
        }
    }
    if (bytes.size >= 12) {
        val riff = bytes.copyOfRange(0, 4).decodeToString()
        val webp = bytes.copyOfRange(8, 12).decodeToString()
        if (riff == "RIFF" && webp == "WEBP") {
            return "webp" to "image/webp"
        }
    }
    val lowerUrl = fallbackUrl.lowercase().substringBefore('?')
    return when {
        lowerUrl.endsWith(".png") -> "png" to "image/png"
        lowerUrl.endsWith(".webp") -> "webp" to "image/webp"
        lowerUrl.endsWith(".gif") -> "gif" to "image/gif"
        else -> "jpg" to "image/jpeg"
    }
}

/**
 * 详情页共用的「系统默认程序 / 指定程序打开」Expressive 菜单按钮（图片与小说详情页均适用）。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DetailExternalOpenMenuButton(
    contentLabel: String,
    pixivUrl: String,
    savedProgramPath: String,
    onSaveProgramPath: (String) -> Unit,
    onOpenFileWithProgram: suspend (programPath: String?) -> Result<Unit>,
    onMessage: (String?) -> Unit,
    additionalActions: (@Composable (dismiss: () -> Unit) -> Unit)? = null
) {
    val opener = rememberPtiloExternalOpener()
    val scope = rememberCoroutineScope()
    var menuExpanded by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    fun launchFileOpen(programPath: String?) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val res = onOpenFileWithProgram(programPath)
                if (res.isFailure) {
                    onMessage(res.exceptionOrNull()?.message ?: "外部程序打开失败")
                }
            } finally {
                busy = false
            }
        }
    }

    fun launchUrlOpen(programPath: String?) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val res = opener.openUrl(pixivUrl, programPath)
                if (res.isFailure) {
                    onMessage(res.exceptionOrNull()?.message ?: "无法在外部浏览器打开")
                }
            } finally {
                busy = false
            }
        }
    }

    Box {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
            tooltip = { PlainTooltip { Text(if (additionalActions == null) "使用系统默认或指定程序打开" else "更多操作") } },
            state = rememberTooltipState()
        ) {
            FilledTonalIconButton(
                onClick = { if (!busy) menuExpanded = true },
                enabled = !busy,
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = colorScheme.surfaceContainerHigh,
                    contentColor = colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.size(44.dp)
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        painterResource(Res.drawable.open_in_browser),
                        contentDescription = if (additionalActions == null) "外部程序打开" else "更多操作",
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            shape = shapes.largeIncreased
        ) {
            if (additionalActions != null) {
                additionalActions { menuExpanded = false }
                HorizontalDivider()
            }
            DropdownMenuItem(
                text = { Text("用系统默认程序打开$contentLabel") },
                leadingIcon = {
                    Icon(painterResource(Res.drawable.open_in_browser), contentDescription = null, modifier = Modifier.size(18.dp))
                },
                onClick = {
                    menuExpanded = false
                    launchFileOpen(null)
                }
            )

            if (opener.supportsCustomProgramPath) {
                if (savedProgramPath.isNotBlank()) {
                    val appName = externalProgramDisplayName(savedProgramPath)
                    DropdownMenuItem(
                        text = { Text("用指定程序打开 ($appName)") },
                        leadingIcon = {
                            Icon(painterResource(Res.drawable.settings), contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        onClick = {
                            menuExpanded = false
                            launchFileOpen(savedProgramPath)
                        }
                    )
                }
                DropdownMenuItem(
                    text = {
                        Text(if (savedProgramPath.isNotBlank()) "更换指定程序并打开…" else "选择指定程序打开…")
                    },
                    leadingIcon = {
                        Icon(painterResource(Res.drawable.folder), contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    onClick = {
                        menuExpanded = false
                        scope.launch {
                            val picked = opener.pickProgram("选择用于打开$contentLabel 的程序")
                            if (!picked.isNullOrBlank()) {
                                onSaveProgramPath(picked)
                                launchFileOpen(picked)
                            }
                        }
                    }
                )
                if (savedProgramPath.isNotBlank()) {
                    DropdownMenuItem(
                        text = { Text("清除已记住的指定程序", color = colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                painterResource(Res.drawable.clear),
                                contentDescription = null,
                                tint = colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onSaveProgramPath("")
                            onMessage("已清除指定的外部程序")
                        }
                    )
                }
            } else {
                DropdownMenuItem(
                    text = { Text("选择其他程序打开$contentLabel…") },
                    leadingIcon = {
                        Icon(painterResource(Res.drawable.folder), contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    onClick = {
                        menuExpanded = false
                        launchFileOpen(ANDROID_CHOOSER_PROGRAM_MARKER)
                    }
                )
            }

            HorizontalDivider()

            DropdownMenuItem(
                text = { Text("在系统默认浏览器中打开原网页") },
                leadingIcon = {
                    Icon(painterResource(Res.drawable.globe), contentDescription = null, modifier = Modifier.size(18.dp))
                },
                onClick = {
                    menuExpanded = false
                    launchUrlOpen(null)
                }
            )
            if (opener.supportsCustomProgramPath && savedProgramPath.isNotBlank()) {
                val appName = externalProgramDisplayName(savedProgramPath)
                DropdownMenuItem(
                    text = { Text("用指定程序打开原网页 ($appName)") },
                    leadingIcon = {
                        Icon(painterResource(Res.drawable.globe), contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    onClick = {
                        menuExpanded = false
                        launchUrlOpen(savedProgramPath)
                    }
                )
            }
        }
    }
}
