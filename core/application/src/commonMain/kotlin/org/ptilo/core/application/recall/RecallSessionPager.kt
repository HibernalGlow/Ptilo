package org.ptilo.core.application.recall

import kotlinx.serialization.Serializable

import org.ptilo.core.domain.recall.RecallItem
import org.ptilo.core.domain.recall.RecallItemKey
import org.ptilo.core.domain.recall.RecallSession
import org.ptilo.core.domain.recall.RecallSessionRequest

@Serializable
data class RecallPagerCheckpoint(
    val session: RecallSession?,
    val pending: List<RecallItem>,
    val delivered: Set<RecallItemKey>,
    val exhausted: Boolean
)

/** Carries the unused tail of each source page across batch changes and host moves. */
class RecallSessionPager(private val request: RecallSessionRequest) {
    var session: RecallSession? = null
        private set
    private val pending = ArrayDeque<RecallItem>()
    private val delivered = mutableSetOf<RecallItemKey>()
    private var exhausted = false
    val hasMore: Boolean get() = pending.isNotEmpty() || !exhausted

    fun restart() {
        session = null
        pending.clear()
        delivered.clear()
        exhausted = false
    }

    fun checkpoint() = RecallPagerCheckpoint(session, pending.toList(), delivered.toSet(), exhausted)

    fun restore(checkpoint: RecallPagerCheckpoint): Boolean {
        val saved = checkpoint.session ?: return false
        if (saved.accountId != request.accountId || saved.sourceId != request.sourceId ||
            saved.parameters != request.parameters || saved.readScope != request.readScope
        ) return false
        restart()
        session = saved
        delivered.addAll(checkpoint.delivered)
        pending.addAll(checkpoint.pending.filterNot { it.key in delivered })
        exhausted = checkpoint.exhausted
        return true
    }

    suspend fun nextBatch(
        engine: RecallEngine,
        limit: Int,
        maxPages: Int = 8,
        accepts: suspend (List<RecallItem>) -> Set<RecallItemKey>
    ): List<RecallItem> {
        require(limit > 0 && maxPages > 0)
        val items = linkedMapOf<RecallItemKey, RecallItem>()
        var pagesRead = 0
        var inspected = 0
        while (items.size < limit) {
            if (inspected == pending.size) {
                if (exhausted || pagesRead >= maxPages) break
                val current = session ?: engine.createOrRestoreSession(request).also { session = it }
                val (next, page) = engine.loadNextPage(current)
                session = next
                exhausted = !page.hasMore || next.cursor == null || next.cursor == current.cursor
                pending.addAll(page.items)
                pagesRead++
                continue
            }
            val candidates = pending.asSequence().drop(inspected).take(128).toList()
            val matching = accepts(candidates)
            for (item in candidates) {
                inspected++
                if (item.key in matching && item.key !in delivered) items.putIfAbsent(item.key, item)
                if (items.size >= limit) break
            }
        }
        // Leave the buffer untouched if a request or a read-state query fails mid-batch.
        repeat(inspected) { pending.removeFirst() }
        delivered.addAll(items.keys)
        return items.values.toList()
    }
}
