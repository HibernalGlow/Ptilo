package dev.gestureengine.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class HybridGestureRecognizerTest {

    private val recognizer = HybridGestureRecognizer()

    @Test
    fun distinguishesOrientedChevronsAndV() {
        val rightChevron = BuiltInGestureTemplates.polylineStroke(10f to 10f, 120f to 75f, 12f to 140f)
        val leftChevron = BuiltInGestureTemplates.polylineStroke(120f to 10f, 10f to 75f, 120f to 140f)
        val caretUp = BuiltInGestureTemplates.polylineStroke(10f to 130f, 75f to 10f, 140f to 130f)
        val vDown = BuiltInGestureTemplates.polylineStroke(10f to 10f, 75f to 130f, 140f to 10f)

        assertMatched(BuiltInGestureTemplates.ID_CHEVRON_RIGHT, recognizer.recognize(rightChevron))
        assertMatched(BuiltInGestureTemplates.ID_CHEVRON_LEFT, recognizer.recognize(leftChevron))
        assertMatched(BuiltInGestureTemplates.ID_CARET_UP, recognizer.recognize(caretUp))
        assertMatched(BuiltInGestureTemplates.ID_V_DOWN, recognizer.recognize(vDown))
    }

    @Test
    fun distinguishesCheckMarkFromV() {
        val check = BuiltInGestureTemplates.polylineStroke(20f to 90f, 60f to 140f, 175f to 15f)
        assertMatched(BuiltInGestureTemplates.ID_CHECK, recognizer.recognize(check))
    }

    @Test
    fun distinguishesFourCardinalSwipes() {
        val left = BuiltInGestureTemplates.polylineStroke(200f to 50f, 20f to 54f)
        val right = BuiltInGestureTemplates.polylineStroke(20f to 50f, 200f to 48f)
        val up = BuiltInGestureTemplates.polylineStroke(50f to 200f, 52f to 20f)
        val down = BuiltInGestureTemplates.polylineStroke(50f to 20f, 48f to 200f)

        assertMatched(BuiltInGestureTemplates.ID_SWIPE_LEFT, recognizer.recognize(left))
        assertMatched(BuiltInGestureTemplates.ID_SWIPE_RIGHT, recognizer.recognize(right))
        assertMatched(BuiltInGestureTemplates.ID_SWIPE_UP, recognizer.recognize(up))
        assertMatched(BuiltInGestureTemplates.ID_SWIPE_DOWN, recognizer.recognize(down))
    }

    @Test
    fun distinguishesClockwiseAndCounterClockwiseCircles() {
        val cw = BuiltInGestureTemplates.circleStroke(clockwise = true, startAngleDeg = -80.0, radius = 80f)
        val ccw = BuiltInGestureTemplates.circleStroke(clockwise = false, startAngleDeg = -100.0, radius = 80f)

        assertMatched(BuiltInGestureTemplates.ID_CIRCLE_CW, recognizer.recognize(cw))
        assertMatched(BuiltInGestureTemplates.ID_CIRCLE_CCW, recognizer.recognize(ccw))
    }

    @Test
    fun distinguishesLShapesAndZShape() {
        val lDownRight = BuiltInGestureTemplates.polylineStroke(20f to 20f, 22f to 150f, 160f to 152f)
        val lUpRight = BuiltInGestureTemplates.polylineStroke(20f to 150f, 20f to 20f, 160f to 22f)
        val zShape = BuiltInGestureTemplates.polylineStroke(20f to 20f, 150f to 22f, 25f to 150f, 155f to 152f)

        assertMatched(BuiltInGestureTemplates.ID_L_DOWN_RIGHT, recognizer.recognize(lDownRight))
        assertMatched(BuiltInGestureTemplates.ID_L_UP_RIGHT, recognizer.recognize(lUpRight))
        assertMatched(BuiltInGestureTemplates.ID_Z_SHAPE, recognizer.recognize(zShape))
    }

    @Test
    fun rejectsShortJitterAndOpenArcForCircle() {
        val tinyJitter = GestureStroke(
            listOf(
                GesturePoint(10f, 10f),
                GesturePoint(12f, 11f),
                GesturePoint(14f, 12f),
                GesturePoint(15f, 11f),
                GesturePoint(16f, 12f),
            ),
        )
        val jitterResult = recognizer.recognize(tinyJitter)
        assertIs<GestureRecognitionResult.NoMatch>(jitterResult)
        assertEquals(RejectionReason.PathTooShort, jitterResult.reason)

        // Half-circle open arc should NOT match closed-only circle templates.
        val halfArc = GestureStroke(
            List(24) { i ->
                val rad = (-90.0 + 180.0 * i / 23) * PI / 180.0
                GesturePoint((80.0 + 60.0 * cos(rad)).toFloat(), (80.0 + 60.0 * sin(rad)).toFloat())
            },
        )
        val arcResult = recognizer.recognize(halfArc)
        if (arcResult is GestureRecognitionResult.Matched) {
            assertTrue(
                arcResult.templateId != BuiltInGestureTemplates.ID_CIRCLE_CW &&
                    arcResult.templateId != BuiltInGestureTemplates.ID_CIRCLE_CCW,
                "Open arc must not match closed-only circle templates",
            )
        }
    }

    @Test
    fun supportsCustomTemplatesScopeOverridesAndJsonRoundTrip() {
        val customStroke = BuiltInGestureTemplates.polylineStroke(
            0f to 100f,
            40f to 0f,
            80f to 100f,
            120f to 0f,
        )
        val customTemplate = GestureTemplate(
            id = "custom.w_wave",
            displayName = "Wave M",
            symbol = "M",
            stroke = customStroke,
            orientationMode = OrientationMode.Sensitive(25f),
            closureRequirement = ClosureRequirement.OpenOnly,
        )

        val initialConfig = GestureEngineConfig(
            customTemplates = listOf(customTemplate),
            bindings = listOf(
                GestureCommandBinding(
                    id = "b_global_circle",
                    gestureId = BuiltInGestureTemplates.ID_CIRCLE_CW,
                    actionId = "global.bookmark",
                    scope = GestureCommandBinding.SCOPE_GLOBAL,
                    label = "Bookmark",
                ),
                GestureCommandBinding(
                    id = "b_reader_circle",
                    gestureId = BuiltInGestureTemplates.ID_CIRCLE_CW,
                    actionId = "reader.add_bookmark",
                    scope = "reader",
                    label = "Add Reader Bookmark",
                ),
                GestureCommandBinding(
                    id = "b_custom_wave",
                    gestureId = "custom.w_wave",
                    actionId = "gallery.shuffle",
                    scope = GestureCommandBinding.SCOPE_GLOBAL,
                    label = "Shuffle",
                ),
            ),
        )

        val encoded = GestureEngineCodec.encodeConfig(initialConfig)
        val decoded = GestureEngineCodec.decodeConfig(encoded)
        assertEquals(initialConfig.bindings.size, decoded.bindings.size)
        assertEquals(1, decoded.customTemplates.size)

        val dispatched = mutableListOf<String>()
        val engine = GestureCommandEngine(
            initialConfig = decoded,
            onDispatchAction = { actionId, _ ->
                dispatched.add(actionId)
                true
            },
        )

        // Scope override: reader scope wins over global scope.
        val cw = BuiltInGestureTemplates.circleStroke(clockwise = true, radius = 70f)
        val readerResult = engine.recognizeAndDispatch(cw, activeScopes = listOf("reader"))
        assertIs<GestureDispatchResult.Executed>(readerResult)
        assertEquals("reader.add_bookmark", readerResult.binding.actionId)

        // Fallback to global when scope has no override.
        val galleryResult = engine.recognizeAndDispatch(cw, activeScopes = listOf("gallery"))
        assertIs<GestureDispatchResult.Executed>(galleryResult)
        assertEquals("global.bookmark", galleryResult.binding.actionId)

        // Custom recorded template matches and dispatches.
        val customResult = engine.recognizeAndDispatch(customStroke)
        assertIs<GestureDispatchResult.Executed>(customResult)
        assertEquals("gallery.shuffle", customResult.binding.actionId)
        assertEquals(listOf("reader.add_bookmark", "global.bookmark", "gallery.shuffle"), dispatched)
    }

    private fun assertMatched(expectedId: String, result: GestureRecognitionResult) {
        val matched = assertIs<GestureRecognitionResult.Matched>(
            result,
            "Expected $expectedId to match, got $result",
        )
        assertEquals(expectedId, matched.templateId, "Score=${matched.score}, chain=${matched.directionChain}")
        assertTrue(matched.score >= 0.78f, "Score ${matched.score} below threshold for $expectedId")
    }
}
