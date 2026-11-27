package org.ptilo.core.domain

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PtiloFaultRegistryTest {

    @After
    fun tearDown() {
        PtiloFaultRegistry.clearAll()
        PtiloFaultRegistry.onPersistFault = null
    }

    @Test
    fun `recordFault isolates single feature without affecting others and clears cleanly`() {
        val fault = PtiloFaultRegistry.recordFault(
            featureId = "tab:DISCOVER",
            featureTitle = "发现",
            throwable = IllegalArgumentException("Duplicate key 1001"),
            quarantine = true
        )
        assertTrue(PtiloFaultRegistry.isQuarantined("tab:DISCOVER"))
        assertFalse(PtiloFaultRegistry.isQuarantined("tab:RANKING"))
        assertEquals("Duplicate key 1001", fault.message)
        assertNotNull(PtiloFaultRegistry.faultFor("tab:DISCOVER"))

        PtiloFaultRegistry.clearFault("tab:DISCOVER")
        assertFalse(PtiloFaultRegistry.isQuarantined("tab:DISCOVER"))
        assertNull(PtiloFaultRegistry.faultFor("tab:DISCOVER"))
    }

    @Test
    fun `ptiloSafeRun returns fallback and records fault while rethrowing cancellation`() {
        val result = ptiloSafeRun("widget:PIXIVISION", "特辑", fallback = emptyList<String>()) {
            error("unexpected parse failure")
        }
        assertTrue(result.isEmpty())
        assertEquals("unexpected parse failure", PtiloFaultRegistry.faultFor("widget:PIXIVISION")?.message)

        var cancelled = false
        try {
            ptiloSafeRun("widget:PIXIVISION", "特辑", fallback = Unit) {
                throw CancellationException("cancelled")
            }
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
    }

    @Test
    fun `coroutineExceptionHandler catches uncaught coroutine errors without crashing`() = runBlocking {
        var captured: PtiloFeatureFault? = null
        val handler = PtiloFaultRegistry.coroutineExceptionHandler(
            featureId = "discover:shelves",
            featureTitle = "发现货架",
            quarantine = false,
            onError = { captured = it }
        )
        val scope = CoroutineScope(SupervisorJob() + handler)
        val job = scope.launch {
            throw IllegalStateException("boom in background")
        }
        job.join()
        assertNotNull(captured)
        assertEquals("boom in background", captured?.message)
        assertFalse(PtiloFaultRegistry.isQuarantined("discover:shelves"))
    }

    @Test
    fun `restoreFault preserves original causeClass and stackTrace`() {
        val snapshot = PtiloFeatureFault(
            featureId = "tab:FOLLOWING",
            featureTitle = "动态",
            message = "boom",
            causeClass = "java.lang.IllegalArgumentException",
            stackTrace = "at Foo.bar(Foo.kt:42)",
            timestampMs = 123456L,
            quarantined = true,
            hitCount = 1
        )
        PtiloFaultRegistry.restoreFault(snapshot)
        val restored = PtiloFaultRegistry.faultFor("tab:FOLLOWING")
        assertNotNull(restored)
        assertEquals("java.lang.IllegalArgumentException", restored?.causeClass)
        assertEquals("at Foo.bar(Foo.kt:42)", restored?.stackTrace)
        assertTrue(PtiloFaultRegistry.isQuarantined("tab:FOLLOWING"))
    }

    @Test
    fun `buildUniqueLazyKeys disambiguates duplicate ids deterministically`() {
        val keys = buildUniqueLazyKeys(listOf(101L, 202L, 101L, 101L, 303L)) { it }
        assertEquals(5, keys.toSet().size)
        assertEquals(listOf<Any>(101L, 202L, "101#dup1", "101#dup2", 303L), keys)
    }
}
