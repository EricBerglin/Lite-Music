package com.bilipure.music.core.network

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Null-safe JSON accessors for kotlinx.serialization that treat JsonNull safely as null
 * instead of throwing IllegalArgumentException.
 */
fun JsonElement?.asObj(): JsonObject? = this as? JsonObject

fun JsonElement?.asArr(): JsonArray? = this as? JsonArray

fun JsonElement?.asPrim(): JsonPrimitive? =
    if (this is JsonPrimitive && this !is JsonNull) this else null

fun JsonObject.str(key: String): String = this[key].asPrim()?.contentOrNull.orEmpty()

fun JsonObject.int(key: String, default: Int = 0): Int = this[key].asPrim()?.intOrNull ?: default

fun JsonObject.long(key: String, default: Long = 0L): Long = this[key].asPrim()?.longOrNull ?: default

fun JsonObject.double(key: String, default: Double = 0.0): Double = this[key].asPrim()?.doubleOrNull ?: default

fun JsonObject.bool(key: String, default: Boolean = false): Boolean = this[key].asPrim()?.booleanOrNull ?: default
