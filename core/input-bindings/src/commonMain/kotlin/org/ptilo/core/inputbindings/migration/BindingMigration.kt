package org.ptilo.core.inputbindings.migration

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.ptilo.core.inputbindings.BindingsException

const val FORMAT = "operation-bindings"
const val CURRENT_VERSION = 2

data class MigrationReport(
    val fromVersion: Int,
    val toVersion: Int,
    val convertedBindingIds: List<String>,
    val createdBindingIds: List<String>,
)

data class MigrationResult(val document: JsonObject, val report: MigrationReport)

/**
 * Ported from Rossi `migration.rs`. Operates on the JsonElement tree so unknown extension
 * fields, action sequences and timing parameters survive the upgrade. Idempotent.
 */
object BindingMigration {

    fun migrate(raw: String, json: Json): MigrationResult {
        val element = json.parseToJsonElement(raw)
        return migrateWithReport(element, json)
    }

    fun migrateWithReport(element: JsonElement, json: Json): MigrationResult {
        val fromVersion = (element as? JsonObject)?.get("format_version")?.asInt() ?: 1
        val oldRows = when (element) {
            is JsonArray -> element
            is JsonObject -> element["bindings"] as? JsonArray ?: JsonArray(emptyList())
            else -> throw BindingsException("Operation bindings must be a document or array")
        }
        val oldIds = oldRows.mapNotNull { (it as? JsonObject)?.get("id")?.asString() }.toSet()
        val converted = if (fromVersion == 1) {
            oldRows.mapNotNull { row ->
                val obj = row as? JsonObject ?: return@mapNotNull null
                if (obj["input"].device() == "area") obj["id"]?.asString() else null
            }
        } else emptyList()

        val document = migrate(element, json)
        val newIds = (document["bindings"] as? JsonArray)?.mapNotNull {
            (it as? JsonObject)?.get("id")?.asString()
        }.orEmpty()
        val created = newIds.filterNot { it in oldIds }
        return MigrationResult(
            document = document,
            report = MigrationReport(
                fromVersion = fromVersion,
                toVersion = CURRENT_VERSION,
                convertedBindingIds = converted,
                createdBindingIds = created,
            ),
        )
    }

    /** Upgrade to v2 and stamp format/version. Does not fully decode/validate — the facade does. */
    fun migrate(element: JsonElement, json: Json): JsonObject {
        val doc: MutableMap<String, JsonElement> = when (element) {
            is JsonArray -> mutableMapOf("bindings" to element)
            is JsonObject -> {
                element["format"]?.asString()?.let {
                    require(it == FORMAT) { "Unknown operation bindings format" }
                }
                val version = element["format_version"]?.asInt() ?: 1
                require(version in 1..CURRENT_VERSION) { "Unsupported operation bindings version: $version" }
                element.toMutableMap()
            }
            else -> throw BindingsException("Operation bindings must be a document or array")
        }
        val version = doc["format_version"]?.asInt() ?: 1
        val bindings = doc["bindings"] as? JsonArray
            ?: throw BindingsException("Operation bindings missing bindings array")
        doc["bindings"] = if (version == 1) JsonArray(migrateV1ToV2(bindings)) else bindings
        doc["format"] = JsonPrimitive(FORMAT)
        doc["format_version"] = JsonPrimitive(CURRENT_VERSION)
        return JsonObject(doc)
    }

    /** v1 `area` input becomes `mouse`; button-0 click also spawns a `touch/tap/fingers:1` row. */
    fun migrateV1ToV2(rows: JsonArray): List<JsonElement> {
        val mouseRows = rows.toMutableList()
        val touchRows = mutableListOf<JsonElement>()
        val ids = rows.mapNotNull { (it as? JsonObject)?.get("id")?.asString() }.toMutableSet()
        for (index in mouseRows.indices) {
            val row = mouseRows[index] as? JsonObject ?: continue
            val input = row["input"] as? JsonObject ?: continue
            if (input.device() != "area") continue
            val button = input["button"]?.asInt()
                ?: throw BindingsException("Legacy area input has invalid mouse button")
            require(button < 3) { "Legacy area mouse button invalid" }
            val updatedInput = input.toMutableMap().apply { this["device"] = JsonPrimitive("mouse") }
            mouseRows[index] = JsonObject(row.toMutableMap().apply { this["input"] = JsonObject(updatedInput) })

            if (button == 0 && input["action"]?.asString() == "click") {
                val baseId = row["id"]?.asString() ?: throw BindingsException("Legacy binding missing id")
                var id = "$baseId-touch"
                var suffix = 2
                while (!ids.add(id)) { id = "$baseId-touch-$suffix"; suffix++ }
                val touchInput = input.toMutableMap().apply {
                    this["device"] = JsonPrimitive("touch")
                    remove("button")
                    remove("action")
                    this["gesture"] = JsonPrimitive("tap")
                    this["fingers"] = JsonPrimitive(1)
                }
                touchRows += JsonObject(row.toMutableMap().apply {
                    this["id"] = JsonPrimitive(id)
                    this["input"] = JsonObject(touchInput)
                })
            }
        }
        return mouseRows + touchRows
    }

    private fun JsonElement?.device(): String? = (this as? JsonObject)?.get("device")?.asString()
    private fun JsonElement.asInt(): Int? = (this as? JsonPrimitive)?.content?.toIntOrNull()
    private fun JsonElement.asString(): String? = (this as? JsonPrimitive)?.content
}
