package com.example.resolver.data.innertube

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

fun JsonElement?.at(vararg path: Any): JsonElement? {
    var node: JsonElement? = this
    for (step in path) {
        node = when {
            node is JsonObject && step is String -> node[step]
            node is JsonArray && step is Int -> node.getOrNull(step)
            else -> null
        } ?: return null
    }
    return node
}

val JsonElement?.obj: JsonObject? get() = this as? JsonObject
val JsonElement?.arr: JsonArray? get() = this as? JsonArray
val JsonElement?.str: String? get() = (this as? JsonPrimitive)?.contentOrNull

val JsonElement?.text: String?
    get() {
        val runs = at("runs").arr
        if (runs != null) return runs.joinToString("") { it.at("text").str.orEmpty() }.ifBlank { null }
        return at("simpleText").str
    }

fun JsonElement?.find(key: String): JsonElement? {
    when (this) {
        is JsonObject -> {
            this[key]?.let { return it }
            for (value in values) value.find(key)?.let { return it }
        }
        is JsonArray -> for (value in this) value.find(key)?.let { return it }
        else -> Unit
    }
    return null
}

fun JsonElement?.findAll(key: String, into: MutableList<JsonElement> = mutableListOf()): List<JsonElement> {
    when (this) {
        is JsonObject -> for ((k, value) in this) {
            if (k == key) into += value else value.findAll(key, into)
        }
        is JsonArray -> for (value in this) value.findAll(key, into)
        else -> Unit
    }
    return into
}
