package org.ptilo.core.inputbindings

import org.ptilo.core.inputbindings.context.ContextDefinition
import org.ptilo.core.inputbindings.migration.BindingMigration
import org.ptilo.core.inputbindings.model.InputBinding
import org.ptilo.core.inputbindings.model.InputDescriptor
import org.ptilo.core.inputbindings.model.PointerAction
import org.ptilo.core.inputbindings.model.TouchGesture
import org.ptilo.core.inputbindings.resolver.conflicts
import org.ptilo.core.inputbindings.resolver.diagnose
import org.ptilo.core.inputbindings.resolver.resolve
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OperationBindingsTest {

    // Golden fixture copied verbatim from Rossi operation_binding_core/examples/canvas_bindings.json
    private val canvasJson = """
    {
      "format": "operation-bindings",
      "format_version": 2,
      "contexts": [
        {"id": "app", "priority": 0, "global": true},
        {"id": "canvas", "priority": 100},
        {"id": "selection", "priority": 150, "parent": "canvas"},
        {"id": "rename", "priority": 300, "parent": "canvas", "isolatesGlobal": true}
      ],
      "bindings": [
        {"id":"canvas-tap", "context":"canvas", "action":"canvas.inspect", "enabled":true,
          "input":{"device":"touch", "gesture":"tap", "fingers":1}},
        {"id":"canvas-tool", "context":"canvas", "action":"canvas.select-tool", "enabled":true,
          "input":{"device":"touch", "gesture":"tap", "fingers":1, "area":"tool-palette"}},
        {"id":"canvas-mouse", "context":"canvas", "action":"canvas.draw", "enabled":true,
          "input":{"device":"mouse", "action":"click", "button":0, "area":"tool-palette"}},
        {"id":"app-open", "context":"app", "action":"app.open", "enabled":true,
          "input":{"device":"keyboard", "code":"KeyO"}}
      ]
    }
    """.trimIndent()

    @Test
    fun decodesRossiV2Fixture() {
        val config = OperationBindings.decode(canvasJson)
        OperationBindings.validate(config)
        assertEquals(2, config.formatVersion)
        assertEquals(4, config.bindings.size)
        assertEquals(
            InputDescriptor.Touch(area = "tool-palette", gesture = TouchGesture.Tap, fingers = 1),
            config.bindings[1].input,
        )
    }

    @Test
    fun areaSpecificBindingBeatsGenericForNamedArea() {
        val config = OperationBindings.decode(canvasJson)
        val event = InputDescriptor.Touch(area = "tool-palette", gesture = TouchGesture.Tap, fingers = 1)
        val winner = resolve(config.bindings, event, config.contexts, listOf("canvas"))
        assertNotNull(winner)
        assertEquals("canvas-tool", winner.id)
    }

    @Test
    fun genericBindingMatchesWhenEventHasNoArea() {
        val config = OperationBindings.decode(canvasJson)
        val event = InputDescriptor.Touch(gesture = TouchGesture.Tap, fingers = 1)
        val winner = resolve(config.bindings, event, config.contexts, listOf("canvas"))
        assertNotNull(winner)
        assertEquals("canvas-tap", winner.id)
    }

    @Test
    fun isolatingGlobalContextHidesGlobalBinding() {
        val config = OperationBindings.decode(canvasJson)
        val event = InputDescriptor.Keyboard("KeyO")
        // A global binding is active even when its context is not in the active list.
        assertEquals("app-open", resolve(config.bindings, event, config.contexts, listOf("canvas"))?.id)
        // rename isolates global (canvas, its parent, is also active but does not isolate).
        assertNull(resolve(config.bindings, event, config.contexts, listOf("rename")))
    }

    @Test
    fun equalPriorityKeepsFirstRegisteredRow() {
        val bindings = listOf(
            InputBinding("first", "a", context = "r", enabled = true,
                input = InputDescriptor.Keyboard("KeyX")),
            InputBinding("second", "b", context = "r", enabled = true,
                input = InputDescriptor.Keyboard("KeyX")),
        )
        val defs = listOf(ContextDefinition("r", 100))
        assertEquals("first", resolve(bindings, InputDescriptor.Keyboard("KeyX"), defs, listOf("r"))?.id)
        assertTrue(conflicts(bindings, OperationBindings::encodeConflictKey).isNotEmpty())
    }

    @Test
    fun diagnoseReportsMatchedAndFilteredCandidates() {
        val config = OperationBindings.decode(canvasJson)
        val event = InputDescriptor.Touch(area = "tool-palette", gesture = TouchGesture.Tap, fingers = 1)
        val diagnostic = diagnose(config.bindings, event, config.contexts, listOf("canvas"))
        assertEquals("canvas-tool", diagnostic.bindingId)
        assertTrue(diagnostic.candidates.any { it.bindingId == "canvas-tap" })
    }

    @Test
    fun v1AreaMigratesToMouseAndTouch() {
        val v1 = """
        [{"id":"turn","context":"reader","action":"reader.next-page","enabled":true,
          "input":{"device":"area","button":0,"action":"click","area":"bottom-center"}}]
        """.trimIndent()
        val result = BindingMigration.migrate(v1, OperationBindings.json)
        val text = result.document.toString()
        assertTrue(text.contains("\"device\":\"mouse\""))
        assertTrue(text.contains("\"device\":\"touch\""))
        assertTrue(text.contains("\"id\":\"turn-touch\""))
        assertEquals(1, result.report.convertedBindingIds.size)
        assertEquals(listOf("turn-touch"), result.report.createdBindingIds)
    }

    @Test
    fun migrationIsIdempotent() {
        val v1 = """
        {"format_version":1,"bindings":[{"id":"turn","context":"reader","action":"reader.next-page",
          "enabled":true,"input":{"device":"area","button":0,"action":"click","area":"bottom-center"}}]}
        """.trimIndent()
        val once = OperationBindings.migrate(v1)
        val twice = OperationBindings.migrate(once)
        assertEquals(once, twice)
    }

    @Test
    fun mouseClickActionUsesKebabCaseWireValue() {
        val binding = InputBinding(
            id = "m", action = "a", context = "r", enabled = true,
            input = InputDescriptor.Mouse(button = 0, action = PointerAction.Click),
        )
        val json = OperationBindings.json.encodeToString(InputDescriptor.serializer(), binding.input)
        assertEquals("{\"device\":\"mouse\",\"button\":0,\"action\":\"click\"}", json)
    }
}
