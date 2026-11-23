package org.nsh07.pomodoro.ui.stats

import kotlinx.coroutines.flow.MutableStateFlow

/** Bumped when reading sync imports behavior events so the statistics page recomputes. */
internal val importedStatisticsRevision = MutableStateFlow(0L)
