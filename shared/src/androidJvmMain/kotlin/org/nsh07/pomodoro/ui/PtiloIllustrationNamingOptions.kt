package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.download.OverwritePolicy
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.grid_view

@OptIn(ExperimentalMaterial3Api::class)
internal fun LazyListScope.illustrationNamingOptions(
    settings: PtiloSettings,
    onUpdateSettings: (PtiloSettings) -> Unit,
) {
    item {
        val chinese = LocalPtiloStrings.current.languageCode.startsWith("zh")
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                if (chinese) "插画文件同名时" else "Existing illustration files",
                style = MaterialTheme.typography.titleSmallEmphasized,
            )
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                OverwritePolicy.entries.forEachIndexed { index, policy ->
                    val label = when (policy) {
                        OverwritePolicy.Skip -> if (chinese) "跳过" else "Skip"
                        OverwritePolicy.Replace -> if (chinese) "覆盖" else "Replace"
                        OverwritePolicy.Rename -> if (chinese) "另存" else "Rename"
                    }
                    SegmentedButton(
                        selected = settings.downloadOverwritePolicy == policy,
                        onClick = { onUpdateSettings(settings.copy(download = settings.download.copy(downloadOverwritePolicy = policy))) },
                        shape = SegmentedButtonDefaults.itemShape(index, OverwritePolicy.entries.size),
                        label = { Text(label) },
                    )
                }
            }
        }
    }
    item {
        val chinese = LocalPtiloStrings.current.languageCode.startsWith("zh")
        ExpressiveSwitchItem(
            checked = settings.downloadPageIndexFrom1,
            icon = Res.drawable.grid_view,
            title = if (chinese) "页码从 1 开始" else "Number pages from 1",
            description = "p0 → p1",
            index = 0, count = 2,
            onCheckedChange = { onUpdateSettings(settings.copy(download = settings.download.copy(downloadPageIndexFrom1 = it))) },
        )
    }
    item {
        val chinese = LocalPtiloStrings.current.languageCode.startsWith("zh")
        ExpressiveSwitchItem(
            checked = settings.downloadPadPageNumber,
            icon = Res.drawable.grid_view,
            title = if (chinese) "页码补零" else "Pad page numbers",
            description = "p1 → p01",
            index = 1, count = 2,
            onCheckedChange = { onUpdateSettings(settings.copy(download = settings.download.copy(downloadPadPageNumber = it))) },
        )
    }
}
