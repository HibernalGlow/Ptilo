package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.ArtworkDetailSettings
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide

@Preview
@Composable
private fun SearchDetailDockedLeftPreview() = SearchDetailLayoutPreview(640.dp, 480.dp, DetailSidebarSide.LEFT)

@Preview
@Composable
private fun SearchDetailDockedRightPreview() = SearchDetailLayoutPreview(640.dp, 480.dp, DetailSidebarSide.RIGHT, dark = true)

@Preview
@Composable
private fun SearchDetail360dpPreview() = SearchDetailLayoutPreview(360.dp, 890.dp, DetailSidebarSide.RIGHT)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SearchDetailLayoutPreview(width: Dp, height: Dp, side: DetailSidebarSide, dark: Boolean = false) {
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        val settings = ArtworkDetailSettings(detailSidebarSide = side)
        val isPhone = PtiloWindowTier.fromWidth(width) == PtiloWindowTier.PHONE
        val layout = settings.resolveDetailLayout(isPhone)
        val renderDetail: @Composable (DetailPresentationStyle) -> Unit = { style ->
            Surface(Modifier.ptiloDetailPaneSize(style, settings.detailSidebarWidthDp.dp)) {
                Text("作品详情 · 夜航", Modifier.padding(16.dp))
            }
        }
        Box(Modifier.size(width, height)) {
            PtiloDockedDetailRow(layout, motionScheme, detail = { renderDetail(DetailPresentationStyle.SIDE_PANEL) }) { modifier ->
                Surface(modifier.fillMaxSize()) { Text("搜索结果", Modifier.padding(16.dp)) }
            }
            PtiloDetailOverlays(layout, isPhone, motionScheme, onClose = {}) { style, _, _ -> renderDetail(style) }
        }
    }
}
