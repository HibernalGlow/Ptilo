package org.ptilo.core.domain

/** A verified snapshot of a work's current official bookmark. */
data class BookmarkSyncState(val restrict: String, val registeredTags: List<String>)
