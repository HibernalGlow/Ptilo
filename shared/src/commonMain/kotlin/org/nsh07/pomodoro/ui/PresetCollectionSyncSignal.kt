package org.nsh07.pomodoro.ui

import kotlinx.coroutines.flow.MutableStateFlow

/** Bumped when cloud sync imports preset collection updates so ranking screens refresh immediately. */
internal val importedCollectionsRevision = MutableStateFlow(0L)
