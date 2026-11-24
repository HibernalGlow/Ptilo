package org.ptilo.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview

private val samplePages = listOf(
    ReaderPage("1", 0.72f, Unit),
    ReaderPage("2", 1.55f, Unit),
    ReaderPage("3", 0.68f, Unit),
    ReaderPage("4", 1.6f, Unit),
    ReaderPage("5", 0.75f, Unit),
)

private val sampleColors = listOf(
    Color(0xFF3B6E52),
    Color(0xFF7A5C3E),
    Color(0xFF4A5A7A),
    Color(0xFF6E4A6A),
    Color(0xFF3E6A6E),
)

@Composable
private fun sampleImage(index: Int, modifier: Modifier) {
    Box(
        modifier = modifier.background(sampleColors[index % sampleColors.size]),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = "图 ${index + 1}", color = Color.White)
    }
}

@Preview(showBackground = true, widthDp = 400, heightDp = 720)
@Composable
private fun PtiloReaderPagedPreview() {
    MaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            PtiloReader(
                pages = samplePages,
                onOpenPage = {},
                image = ::sampleImage,
                state = rememberReaderState(initialMode = ReaderMode.Paged),
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 840, heightDp = 620)
@Composable
private fun PtiloReaderAdaptivePreview() {
    MaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            PtiloReader(
                pages = samplePages,
                onOpenPage = {},
                image = ::sampleImage,
                state = rememberReaderState(initialMode = ReaderMode.Adaptive),
            )
        }
    }
}

/*
@Preview(showBackground = true, widthDp = 840, heightDp = 620)
@Composable
private fun PtiloReaderEnginePreview() {
    MaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            PtiloReader(
                pages = samplePages,
                onOpenPage = {},
                image = ::sampleImage,
                state = rememberReaderState(initialMode = ReaderMode.Engine),
            )
        }
    }
}
*/

@Preview(showBackground = true, widthDp = 400, heightDp = 720)
@Composable
private fun PtiloReaderSinglePreview() {
    MaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            PtiloReader(
                pages = samplePages.take(1),
                onOpenPage = {},
                image = ::sampleImage,
                state = rememberReaderState(initialMode = ReaderMode.Adaptive),
            )
        }
    }
}
