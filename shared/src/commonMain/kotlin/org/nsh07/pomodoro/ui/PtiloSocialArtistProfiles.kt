package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalInspectionMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.novelfeed.LocalFeedMediaFilters
import org.nsh07.pomodoro.ui.novelfeed.NovelNavigation
import org.nsh07.pomodoro.ui.quickreview.LocalNovelReadMarks
import org.nsh07.pomodoro.ui.quickreview.QuickReviewMedia
import org.nsh07.pomodoro.ui.quickreview.rememberReviewMarks
import org.ptilo.core.contracts.UserDetailDto
import org.ptilo.core.domain.FeedMediaFilterRepository
import org.ptilo.core.domain.FeedLayoutMode
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource

internal val LocalSocialArtistProfiles = staticCompositionLocalOf<SocialArtistProfiles?> { null }
internal val LocalSocialArtistPreviewProfiles = staticCompositionLocalOf<Map<Long, UserDetailDto>> { emptyMap() }
internal val LocalPtiloUpdateSettings = staticCompositionLocalOf<((org.ptilo.core.domain.PtiloSettings) -> Unit)?> { null }

@Composable
internal fun ProvidePtiloFeedLocals(
    navigation: NovelNavigation,
    openArtist: (Long, String) -> Unit,
    feedMediaFilters: FeedMediaFilterRepository,
    updateFeedLayout: (FeedLayoutDestination, FeedLayoutMode) -> Unit,
    updateTabOrder: (String, List<String>) -> Unit = { _, _ -> },
    updateSettings: ((org.ptilo.core.domain.PtiloSettings) -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val useCases = navigation.pixiv
    val accountId = navigation.accountId
    val profiles = if (accountId == null) null else key(useCases, accountId) {
        val scope = rememberCoroutineScope()
        remember { SocialArtistProfiles(scope) { useCases.getUserProfile(it).data } }
    }
    val scrollToTopDispatcher = remember { PtiloScrollToTopDispatcher() }
    CompositionLocalProvider(
        LocalNovelNavigation provides navigation,
        LocalNovelReadMarks provides rememberReviewMarks(accountId, QuickReviewMedia.NOVELS),
        LocalPtiloOpenArtist provides openArtist,
        LocalFeedMediaFilters provides feedMediaFilters,
        LocalPtiloUpdateFeedLayout provides updateFeedLayout,
        LocalPtiloUpdateTabOrder provides updateTabOrder,
        LocalPtiloUpdateSettings provides updateSettings,
        LocalScrollToTopDispatcher provides scrollToTopDispatcher,
        LocalSocialArtistProfiles provides profiles,
        content = content
    )
}

@Composable
internal fun socialArtistProfile(authorId: Long, enabled: Boolean): UserDetailDto? {
    if (!enabled || authorId <= 0) return null
    if (LocalInspectionMode.current) return LocalSocialArtistPreviewProfiles.current[authorId]
    val profiles = LocalSocialArtistProfiles.current ?: return null
    return key(profiles, authorId) {
        produceState<UserDetailDto?>(initialValue = null) { value = profiles.get(authorId) }.value
    }
}

/** This account-scoped cache shares requests between visible tiles, without blocking the feed. */
internal class SocialArtistProfiles(
    private val scope: CoroutineScope,
    private val fetch: suspend (Long) -> UserDetailDto?
) {
    private data class Cached(val profile: UserDetailDto?, val loadedAt: TimeMark) {
        val fresh: Boolean get() = loadedAt.elapsedNow() < if (profile == null) 1.minutes else 20.minutes
    }

    private val mutex = Mutex()
    private val permits = Semaphore(3)
    private val cache = LinkedHashMap<Long, Cached>()
    private val inFlight = mutableMapOf<Long, Deferred<UserDetailDto?>>()

    suspend fun get(authorId: Long): UserDetailDto? {
        if (authorId <= 0) return null
        val request = mutex.withLock {
            cache.remove(authorId)?.takeIf { it.fresh }?.let {
                cache[authorId] = it
                return it.profile
            }
            inFlight[authorId] ?: scope.async(start = CoroutineStart.LAZY) {
                val profile = try {
                    permits.withPermit { fetch(authorId) }.also { currentCoroutineContext().ensureActive() }
                } catch (cancelled: CancellationException) {
                    withContext(NonCancellable) { mutex.withLock { inFlight.remove(authorId) } }
                    throw cancelled
                } catch (_: Exception) {
                    // A missing profile must not cancel other tiles or the main screen scope.
                    null
                }
                mutex.withLock {
                    inFlight.remove(authorId)
                    cache[authorId] = Cached(profile, TimeSource.Monotonic.markNow())
                    if (cache.size > 192) cache.remove(cache.keys.first())
                }
                profile
            }.also { inFlight[authorId] = it }
        }
        return request.await()
    }
}

internal fun compactArtistBio(comment: String): String =
    comment.trim().replace(Regex("[\\s\\p{Z}]+"), " ")
