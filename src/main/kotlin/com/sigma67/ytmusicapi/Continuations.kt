package com.sigma67.ytmusicapi

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonArrayBuilder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Continuation utilities for handling paginated API responses
 */

val CONTINUATION_TOKEN =
    listOf("continuationItemRenderer", "continuationEndpoint", "continuationCommand", "token")
val CONTINUATION_ITEMS =
    listOf("onResponseReceivedActions", 0, "appendContinuationItemsAction", "continuationItems")

/**
 * Retrieve the continuation token from a result list
 */
fun getContinuationToken(results: JsonArray): JsonElement? {
    val lastItem = results.lastOrNull() ?: return null
    return navigatePath(lastItem, CONTINUATION_TOKEN)
}

/**
 * Navigate a path through nested JSON structures
 */
fun navigatePath(data: JsonElement?, path: List<Any>, returnNullIfNotFound: Boolean = false): JsonElement? {
    var current: JsonElement? = data

    for (key in path) {
        when (current) {
            is JsonObject -> if (key is String) {
                current = current[key]
            }

            is JsonArray -> if (key is Int) {
                current = current.getOrNull(key)
            }

            else -> {
                return (if (returnNullIfNotFound) null else current)
            }
        }

        if (current == null) {
            return null
        }
    }

    return current
}

/**
 * Get continuation data from API response
 */
fun getContinuationData(response: JsonElement): JsonElement? {
    return navigatePath(response, CONTINUATION_ITEMS)
}

/**
 * Create continuation request parameters
 */
fun getContinuationParams(results: JsonObject): JsonObject? {
    val path = listOf("continuations", 0, "nextContinuationData", "continuation")
    val token = navigatePath(results, path)?.jsonPrimitive?.content ?: return null
    return JsonObject(mapOf("ctoken" to JsonPrimitive(token)))
}

/**
 * Get reloadable continuation parameters (used for playlists)
 */
fun getReloadableContinuationParams(results: JsonElement?): String {
    val path = listOf(
        "continuations",
        0,
        "reloadContinuationItemRenderer",
        "continuationEndpoint",
        "reloadContinuationCommand",
        "reloadContinuationData",
        "reloadUiTypes"
    )
    val reloadUiTypes = navigatePath(results, path)?.jsonArray

    // Encode as query parameter
    return reloadUiTypes?.joinToString(",") ?: ""
}

/**
 * Flatten a list of continuation results with parsing
 */
fun handleContinuations(
    initialResults: JsonElement,
    continuationType: String,
    limit: Int? = null,
    requestFunc: (JsonElement?) -> JsonElement,
    parseFunc: (JsonElement) -> JsonArray,
    ctokenPath: String = "",
): JsonArray {
    val items = mutableListOf<JsonElement>()
    var results = initialResults

    while (limit == null || items.size < limit) {
        val continuationData = getContinuationData(results) ?: break

        val parsed = parseFunc(continuationData)
        if (parsed.isEmpty()) break
        items.addAll(parsed)

        // Get next continuation token for next iteration
        val token = getContinuationToken(continuationData.jsonArray) ?: break

        // Make next request
        val response = requestFunc(token)
        val continuationContents = response.jsonObject["continuationContents"]?.jsonObject
        if (continuationContents != null) {
            results = continuationContents[continuationType] ?: break
        } else {
            break
        }
    }

    return JsonArray(items)
}

/**
 * Extract the continuation token from a list of items that may contain a continuationItemRenderer
 */
fun getContinuationTokenFromItems(items: JsonArray): String? {
    val lastItem = items.lastOrNull()?.jsonObject ?: return null
    if (lastItem.containsKey("continuationItemRenderer")) {
        return navigatePath(lastItem, CONTINUATION_TOKEN)?.jsonPrimitive?.content
    }
    return null
}