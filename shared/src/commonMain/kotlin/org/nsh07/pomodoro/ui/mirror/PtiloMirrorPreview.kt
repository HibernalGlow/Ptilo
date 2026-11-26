package org.nsh07.pomodoro.ui.mirror

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.mirror.BookmarkAuthorFacet
import org.ptilo.core.domain.mirror.BookmarkFilter
import org.ptilo.core.domain.mirror.BookmarkMirrorState
import org.ptilo.core.domain.mirror.BookmarkSort
import org.ptilo.core.domain.mirror.BookmarkTagFacet
import org.ptilo.core.domain.mirror.BookmarkYearFacet
import org.ptilo.core.domain.mirror.MirrorContentType
import org.ptilo.core.domain.mirror.MirrorPhase
import org.ptilo.core.domain.mirror.MirrorRestrict

private fun sampleSyncedState() = BookmarkMirrorState(
    shelfKey = "0:0:12345",
    ownerUid = 12345L,
    contentType = MirrorContentType.ILLUST.code,
    restrictCode = MirrorRestrict.PUBLIC.code,
    phase = MirrorPhase.SYNCED,
    nextUrl = null,
    generation = 1,
    nextBackfillSeq = -1280L,
    headSeqCursor = 0L,
    headBlockCeiling = 0L,
    pagesThisRun = 43,
    itemsThisRun = 1280,
    firstCompletedAt = 1_700_000_000_000L,
    lastSyncedAt = 1_700_000_000_000L,
    lastFullSweepAt = 1_700_000_000_000L,
    lastErrorAt = 0L,
    lastError = null,
    consecutiveFailures = 0,
    cooldownUntil = 0L,
    updatedAt = 1_700_000_000_000L
)

@Preview
@Composable
private fun PtiloMirrorControlBarDesktopPreview() {
    TomatoTheme(darkTheme = false) {
        Surface {
            PtiloMirrorControlBar(
                profile = PtiloMirrorProfile.of(MirrorContentType.ILLUST),
                restrict = MirrorRestrict.PUBLIC,
                filter = BookmarkFilter(
                    shelfKey = "0:0:12345",
                    tagNames = listOf("オリジナル"),
                    sort = BookmarkSort.BOOKMARK_OLDEST
                ),
                shelfState = sampleSyncedState(),
                isActiveSyncing = false,
                totalInShelf = 1280,
                matchedCount = 142,
                onSelectRestrict = {},
                onKeywordChange = {},
                onQuickToggleReverse = {},
                onOpenFilterSheet = {},
                onClearFilter = {},
                onSyncNow = {},
                onRebuildShelf = {},
                onSwitchToOnline = {},
                modifier = Modifier.width(720.dp).padding(12.dp)
            )
        }
    }
}

@Preview
@Composable
private fun PtiloMirrorControlBarPhone360Preview() {
    TomatoTheme(darkTheme = true) {
        Surface {
            PtiloMirrorControlBar(
                profile = PtiloMirrorProfile.of(MirrorContentType.USER),
                restrict = MirrorRestrict.PUBLIC,
                filter = BookmarkFilter(shelfKey = "2:0:12345", keyword = "白面鸮"),
                shelfState = sampleSyncedState().copy(phase = MirrorPhase.BACKFILLING),
                isActiveSyncing = true,
                totalInShelf = 360,
                matchedCount = 12,
                onSelectRestrict = {},
                onKeywordChange = {},
                onQuickToggleReverse = {},
                onOpenFilterSheet = {},
                onClearFilter = {},
                onSyncNow = {},
                onRebuildShelf = {},
                onSwitchToOnline = {},
                modifier = Modifier.width(360.dp).padding(8.dp)
            )
        }
    }
}

@Preview
@Composable
private fun PtiloMirrorFilterSheetPhonePreview() {
    TomatoTheme(darkTheme = false) {
        Surface(modifier = Modifier.width(360.dp)) {
            PtiloMirrorFilterSheetContent(
                profile = PtiloMirrorProfile.of(MirrorContentType.ILLUST),
                draft = BookmarkFilter(
                    shelfKey = "0:0:12345",
                    tagNames = listOf("オリジナル"),
                    sort = BookmarkSort.BOOKMARK_OLDEST
                ),
                hitCount = 142,
                tagFacets = listOf(
                    BookmarkTagFacet("オリジナル", "オリジナル", "原创", 420),
                    BookmarkTagFacet("女の子", "女の子", "女孩子", 310),
                    BookmarkTagFacet("風景", "風景", "风景", 88)
                ),
                authorFacets = listOf(
                    BookmarkAuthorFacet(1001L, "示例画师 A", 28),
                    BookmarkAuthorFacet(1002L, "示例画师 B", 15)
                ),
                yearFacets = listOf(
                    BookmarkYearFacet(2026, 120),
                    BookmarkYearFacet(2025, 480)
                ),
                excludeTagMode = false,
                onDraftChange = {},
                onToggleExcludeTagMode = {},
                onReset = {},
                onApply = {},
                onDismiss = {}
            )
        }
    }
}
