package org.nsh07.pomodoro.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.ptilo.core.contracts.UserDetailDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

class PtiloSocialArtistProfilesTest {
    private val sample = UserDetailDto(1L, "Artist", "artist", "avatar", "Ink and color")

    @Test
    fun repeatedAuthorsShareAnInFlightRequestAndTheCachedProfile() = runBlocking {
        val requestStarted = CompletableDeferred<Unit>()
        val response = CompletableDeferred<UserDetailDto>()
        val requests = mutableListOf<Long>()
        val profiles = SocialArtistProfiles(this) { id ->
            requests += id
            requestStarted.complete(Unit)
            response.await()
        }
        val first = async { profiles.get(1L) }
        requestStarted.await()
        val second = async(start = CoroutineStart.UNDISPATCHED) { profiles.get(1L) }
        response.complete(sample)

        assertSame(sample, first.await())
        assertSame(sample, second.await())
        assertSame(sample, profiles.get(1L))
        assertEquals(listOf(1L), requests)
    }

    @Test
    fun blankOrMissingProfilesFallBackWithoutRepeatedRequests() = runBlocking {
        val requests = mutableListOf<Long>()
        val profiles = SocialArtistProfiles(this) { id ->
            requests += id
            if (id == 1L) sample else null
        }
        assertNull(profiles.get(0L))
        assertNull(profiles.get(2L))
        assertNull(profiles.get(2L))
        assertEquals("Ink and color", profiles.get(1L)?.comment)
        assertEquals(listOf(2L, 1L), requests)
    }

    @Test
    fun profileFailureDoesNotAffectOtherArtists() = runBlocking {
        val requests = mutableListOf<Long>()
        val profiles = SocialArtistProfiles(this) { id ->
            requests += id
            if (id == 1L) sample else error("Profile unavailable")
        }
        assertNull(profiles.get(2L))
        assertNull(profiles.get(2L))
        assertSame(sample, profiles.get(1L))
        assertEquals(listOf(2L, 1L), requests)
    }

    @Test
    fun cancelledFetchIsNotCached() = runBlocking {
        var attempts = 0
        val profiles = SocialArtistProfiles(this) {
            if (++attempts == 1) throw CancellationException("Cancelled fetch")
            sample
        }
        assertFailsWith<CancellationException> { profiles.get(1L) }
        assertSame(sample, profiles.get(1L))
    }

    @Test
    fun biographiesCollapseWhitespaceAndPreserveCjkAndEmoji() {
        assertEquals("画海边的日常 🌊 晚霞", compactArtistBio("  画海边的日常\n🌊\u3000晚霞   "))
        assertEquals("", compactArtistBio("\r\n\t"))
    }
}
