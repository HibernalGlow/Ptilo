package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.network.PixivNetworkMode
import org.ptilo.core.domain.network.PixivNetworkTarget
import org.ptilo.infrastructure.network.PixivNetworkFactory

@Composable
internal fun PtiloNetworkModeSettings(settings: PtiloSettings, onUpdate: (PtiloSettings) -> Unit) {
    Column {
        Text("按请求目标选择传输", style = MaterialTheme.typography.titleSmall)
        Text("自动模式遵循直连开关；兼容直连始终验证 HTTPS 证书。", style = MaterialTheme.typography.bodySmall)
        PixivNetworkTarget.entries.forEach { target ->
            var expanded by remember(target) { mutableStateOf(false) }
            val selected = settings.pixivNetworkPolicy.modeFor(target)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(target.displayName, modifier = Modifier.align(Alignment.CenterVertically))
                Box {
                    TextButton(onClick = { expanded = true }) { Text(selected.displayName) }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        PixivNetworkMode.entries.forEach { mode ->
                            val unavailable = when {
                                mode == PixivNetworkMode.ENHANCED && !PixivNetworkFactory.supportsEnhanced(target) -> "当前目标不可用"
                                mode == PixivNetworkMode.QUIC && target == PixivNetworkTarget.IMAGE -> "图片不支持"
                                else -> null
                            }
                            DropdownMenuItem(
                                text = { Text(unavailable?.let { "${mode.displayName}（$it）" } ?: mode.displayName) },
                                enabled = unavailable == null,
                                onClick = {
                                    expanded = false
                                    onUpdate(settings.copy(pixivNetworkPolicy = settings.pixivNetworkPolicy.withMode(target, mode)))
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
