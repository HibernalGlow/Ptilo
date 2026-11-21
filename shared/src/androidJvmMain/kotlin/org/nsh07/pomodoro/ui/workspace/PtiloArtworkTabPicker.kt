package org.nsh07.pomodoro.ui.workspace

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear

@Composable
internal fun ArtworkTabPicker(
    tabs: List<IllustSummaryDto>,
    activeId: Long,
    onSelect: (IllustSummaryDto) -> Unit,
    onClose: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val active = tabs.firstOrNull { it.id == activeId } ?: return
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        FilledTonalButton(
            onClick = { expanded = true },
            modifier = Modifier.heightIn(min = 48.dp).semantics {
                contentDescription = "作品标签页，${tabs.size} 个，当前：${active.tabTitle}"
            },
            contentPadding = PaddingValues(horizontal = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(active.tabTitle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text("${tabs.size}", style = MaterialTheme.typography.labelSmall)
                Icon(painterResource(Res.drawable.arrow_down), contentDescription = null, modifier = Modifier.size(14.dp))
            }
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }, modifier = Modifier.widthIn(max = 360.dp)) {
            tabs.forEach { tab ->
                key(tab.id) {
                    val isActive = tab.id == activeId
                    DropdownMenuItem(
                        modifier = Modifier.semantics { selected = isActive },
                        text = { Text(tab.tabTitle, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = if (isActive) {
                            { Icon(painterResource(Res.drawable.check), contentDescription = null) }
                        } else null,
                        trailingIcon = {
                            IconButton(onClick = {
                                expanded = false
                                onClose(tab.id)
                            }) {
                                Icon(painterResource(Res.drawable.clear), "关闭标签页：${tab.tabTitle}")
                            }
                        },
                        onClick = {
                            expanded = false
                            onSelect(tab)
                        }
                    )
                }
            }
        }
    }
}

private val IllustSummaryDto.tabTitle: String
    get() = title.ifBlank { "作品 #$id" }
