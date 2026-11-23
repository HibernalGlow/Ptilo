package org.ptilo.mediaai.runtime.cli

import org.ptilo.mediaai.core.task.TaskProgress

object NcnnProgressParser {

    private val PROGRESS_REGEX = Regex("""(\d+\.?\d*)%(?:\s*\[\s*[\d.]+s?\s*/\s*([\d.]+)s?\s*ETA)?""")
    private val TILE_REGEX = Regex("""TILE (\d+)""")

    fun parseLine(
        line: String,
        estimatedTotalTiles: Int = 0,
        onProgress: (TaskProgress) -> Unit
    ) {
        PROGRESS_REGEX.find(line)?.let { match ->
            val pct = match.groupValues[1].toFloatOrNull() ?: return@let
            val eta = match.groupValues.getOrNull(2)?.toFloatOrNull() ?: 0f
            onProgress(
                TaskProgress(
                    current = (pct / 100f).coerceIn(0f, 1f),
                    total = 1f,
                    stage = "Processing...",
                    etaSeconds = eta
                )
            )
            return
        }

        TILE_REGEX.find(line)?.let { match ->
            val done = match.groupValues[1].toIntOrNull() ?: return@let
            if (estimatedTotalTiles > 0) {
                val fraction = (done.toFloat() / estimatedTotalTiles).coerceAtMost(0.99f)
                onProgress(
                    TaskProgress(
                        current = fraction,
                        total = 1f,
                        stage = "Tile $done / $estimatedTotalTiles"
                    )
                )
            }
        }
    }
}
