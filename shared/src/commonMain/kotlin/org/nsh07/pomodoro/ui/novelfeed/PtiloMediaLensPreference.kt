package org.nsh07.pomodoro.ui.novelfeed

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import org.ptilo.core.domain.FeedMediaFilter
import org.ptilo.core.domain.FeedMediaFilterRepository
import org.ptilo.core.domain.FeedMediaSurface

internal val LocalFeedMediaFilters = staticCompositionLocalOf<FeedMediaFilterRepository?> { null }

@Composable
internal fun ptiloMediaLensPreference(surface: FeedMediaSurface): Pair<PtiloMediaLens, (PtiloMediaLens) -> Unit> {
    val repository = LocalFeedMediaFilters.current
    val selected = if (repository != null) {
        remember(repository, surface) { mutableStateOf(PtiloMediaLens.valueOf(repository.load(surface).name)) }
    } else {
        // Standalone pages and previews do not need a database.
        rememberSaveable(surface) { mutableStateOf(PtiloMediaLens.valueOf(surface.defaultFilter.name)) }
    }
    return selected.value to { lens ->
        val filter = FeedMediaFilter.valueOf(lens.name)
        if (surface.accepts(filter) && lens != selected.value) {
            repository?.save(surface, filter)
            selected.value = lens
        }
    }
}
