package dev.mokveld.safari.storage.schema

import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.SerialKind
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Builds JSON Schema for the JSON representation described by a serializer. */
object SchemaFactory {
    fun createDataStores(descriptors: Map<String, SerialDescriptor>): JsonObject {
        val definitions = sortedMapOf<String, JsonElement>()
        val stores =
            descriptors.toSortedMap().mapValues { (_, descriptor) ->
                // StoreSerializer writes serializer.nullable for each store.
                val schema = create(descriptor, nullable = true)
                (schema["definitions"] as? JsonObject)?.forEach { (name, definition) ->
                    val previous = definitions.putIfAbsent(name, definition)
                    check(previous == null || previous == definition) {
                        "Conflicting schema definitions for $name"
                    }
                }
                JsonObject(schema.filterKeys { it != "\$schema" && it != "definitions" })
            }
        return buildJsonObject {
            put("\$schema", "http://json-schema.org/draft-07/schema#")
            put("type", "object")
            put("properties", JsonObject(stores))
            put("additionalProperties", false)
            put("definitions", JsonObject(definitions))
        }
    }

    fun create(descriptor: SerialDescriptor, nullable: Boolean = false): JsonObject {
        val definitions = linkedMapOf<String, JsonElement>()
        val visiting = mutableSetOf<String>()

        fun type(name: String) = buildJsonObject { put("type", name) }

        fun integer(min: Long, max: Long) = buildJsonObject {
            put("type", "integer")
            put("minimum", min)
            put("maximum", max)
        }

        fun schema(value: SerialDescriptor, forceNullable: Boolean = false): JsonObject {
            fun base(): JsonObject =
                when {
                    value.serialName.removeSuffix("?") ==
                        "kotlinx.serialization.json.JsonElement" -> buildJsonObject {}
                    value.serialName.removeSuffix("?") == "kotlinx.serialization.json.JsonObject" ->
                        type("object")
                    value.serialName.removeSuffix("?") == "kotlinx.serialization.json.JsonArray" ->
                        type("array")
                    else ->
                        when (value.kind) {
                            PrimitiveKind.BOOLEAN -> type("boolean")
                            PrimitiveKind.BYTE ->
                                integer(Byte.MIN_VALUE.toLong(), Byte.MAX_VALUE.toLong())
                            PrimitiveKind.SHORT ->
                                integer(Short.MIN_VALUE.toLong(), Short.MAX_VALUE.toLong())
                            PrimitiveKind.INT ->
                                integer(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())
                            PrimitiveKind.LONG -> integer(Long.MIN_VALUE, Long.MAX_VALUE)
                            PrimitiveKind.FLOAT,
                            PrimitiveKind.DOUBLE -> type("number")
                            PrimitiveKind.CHAR ->
                                buildJsonObject {
                                    put("type", "string")
                                    put("minLength", 1)
                                    put("maxLength", 1)
                                }
                            PrimitiveKind.STRING -> type("string")
                            SerialKind.ENUM ->
                                buildJsonObject {
                                    put("type", "string")
                                    put(
                                        "enum",
                                        JsonArray(
                                            (0 until value.elementsCount).map {
                                                JsonPrimitive(value.getElementName(it))
                                            },
                                        ),
                                    )
                                }
                            StructureKind.LIST ->
                                buildJsonObject {
                                    put("type", "array")
                                    put("items", schema(value.getElementDescriptor(0)))
                                }
                            StructureKind.MAP -> {
                                val key = value.getElementDescriptor(0)
                                require(
                                    key.kind == PrimitiveKind.STRING || key.kind == SerialKind.ENUM,
                                ) {
                                    "Unsupported JSON map key: ${key.serialName}"
                                }
                                buildJsonObject {
                                    put("type", "object")
                                    if (key.kind == SerialKind.ENUM)
                                        put("propertyNames", schema(key))
                                    put(
                                        "additionalProperties",
                                        schema(value.getElementDescriptor(1)),
                                    )
                                }
                            }
                            StructureKind.CLASS,
                            StructureKind.OBJECT -> {
                                if (value.isInline) {
                                    schema(value.getElementDescriptor(0))
                                } else {
                                    val name = value.serialName.removeSuffix("?")
                                    if (!definitions.containsKey(name) && visiting.add(name)) {
                                        val definition = buildJsonObject {
                                            put("type", "object")
                                            put(
                                                "properties",
                                                buildJsonObject {
                                                    for (index in 0 until value.elementsCount) {
                                                        put(
                                                            value.getElementName(index),
                                                            schema(
                                                                value.getElementDescriptor(index),
                                                            ),
                                                        )
                                                    }
                                                },
                                            )
                                            val required =
                                                (0 until value.elementsCount).filterNot {
                                                    value.isElementOptional(it)
                                                }
                                            if (required.isNotEmpty()) {
                                                put(
                                                    "required",
                                                    buildJsonArray {
                                                        required.forEach {
                                                            add(
                                                                JsonPrimitive(
                                                                    value.getElementName(it),
                                                                ),
                                                            )
                                                        }
                                                    },
                                                )
                                            }
                                            put("additionalProperties", false)
                                        }
                                        definitions[name] = definition
                                        visiting.remove(name)
                                    }
                                    buildJsonObject {
                                        put(
                                            "\$ref",
                                            "#/definitions/${name.replace("~", "~0").replace("/", "~1")}",
                                        )
                                    }
                                }
                            }
                            else ->
                                error(
                                    "Unsupported JSON descriptor: ${value.serialName} (${value.kind})",
                                )
                        }
                }

            val result = base()
            return if (value.isNullable || forceNullable) {
                buildJsonObject {
                    put("anyOf", JsonArray(listOf(result, buildJsonObject { put("type", "null") })))
                }
            } else {
                result
            }
        }

        val root = schema(descriptor, nullable)
        return buildJsonObject {
            put("\$schema", "http://json-schema.org/draft-07/schema#")
            root.forEach { (key, value) -> put(key, value) }
            if (definitions.isNotEmpty()) {
                put("definitions", JsonObject(definitions.toSortedMap()))
            }
        }
    }
}
