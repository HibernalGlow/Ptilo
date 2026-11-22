package org.nsh07.pomodoro.ui.reader

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

/** Local reader changes that should trigger reading sync; account id is the signal value. */
internal val readerSyncRevision = MutableSharedFlow<Long>(extraBufferCapacity = 64)

/** Bumped when the sync host applies imported reader state so open screens can refresh. */
internal val importedReaderRevision = MutableStateFlow(0L)

/** Serializes reader payload/index read-modify-write across store instances. */
internal val readerFileLock = Any()

internal fun noteReaderSyncChange(accountId: Long?) {
    if (accountId != null) readerSyncRevision.tryEmit(accountId)
}
