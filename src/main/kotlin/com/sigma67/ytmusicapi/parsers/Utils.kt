package com.sigma67.ytmusicapi.parsers

import com.sigma67.ytmusicapi.JsonDict
import com.sigma67.ytmusicapi.NavigationPaths.ICON_TYPE
import com.sigma67.ytmusicapi.NavigationPaths.MENU_ITEMS
import com.sigma67.ytmusicapi.NavigationPaths.MNIR
import com.sigma67.ytmusicapi.NavigationPaths.NAVIGATION_BROWSE_ID
import com.sigma67.ytmusicapi.navigatePath
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.regex.Pattern

/**
 * Parser utility functions
 */

internal object Utils {
    val DOT_SEPARATOR_RUN = mapOf("text" to " • ")

    fun parseMenuPlaylists(data: JsonDict, result: MutableMap<String, Any?>) {
        val menuItems = navigatePath(data, MENU_ITEMS, true) as? JsonElement ?: return

        val watchMenu = menuItems.filter { item ->
            item.containsKey(MNIR)
        }

        for (item in watchMenu) {
            val itemMap = item as Map<*, *>
            val mnirData = itemMap[MNIR] as? JsonDict
            val icon = navigatePath(mnirData ?: emptyMap(), ICON_TYPE, true) as? String

            val watchKey = when (icon) {
                "MUSIC_SHUFFLE" -> "shuffleId"
                "MIX" -> "radioId"
                else -> continue
            }

            val watchId = navigatePath(
                mnirData ?: emptyMap(),
                listOf("navigationEndpoint", "watchPlaylistEndpoint", "playlistId"), true
            ) as? String
                ?: navigatePath(
                    mnirData ?: emptyMap(),
                    listOf("navigationEndpoint", "watchEndpoint", "playlistId"), true
                ) as? String

            if (watchId != null) {
                result[watchKey] = watchId
            }
        }
    }

    fun getItemText(
        item: JsonElement?,
        index: Int,
        runIndex: Int = 0,
        noneIfAbsent: Boolean = false,
    ): String? {
        val column = getFlexColumnItem(item, index) ?: return null

        val runs = column["text"] ?: return null
        val runsList = runs["runs"] as? List<*> ?: return null

        if (noneIfAbsent && runsList.size < runIndex + 1) return null

        val run = runsList[runIndex] as? Map<*, *>
        return run?.get("text") as? String
    }

    fun getFlexColumnItem(item: JsonObject, index: Int): JsonArray? {
        val flexColumns = item["flexColumns"]?.jsonArray
        flexColumns?.size?.let { if (it <= index) return null }

        val column = flexColumns?.get(index)?.jsonObject
        val renderer = column?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonArray
        val text = renderer?.jsonObject?.get("text")?.jsonObject
        if (text?.get("runs") !is List<*>) {
            return null
        }

        return renderer
    }

    fun getFixedColumnItem(item: JsonObject, index: Int): JsonElement? {
        val fixedColumns = item["fixedColumns"]?.jsonArray ?: return null
        if (fixedColumns.size <= index) return null

        val column = fixedColumns[index].jsonObject
        val renderer = column["musicResponsiveListItemFixedColumnRenderer"]?.jsonObject
        val text = renderer?.get("text")?.jsonObject
        if (text?.get("runs") !is List<*>) return null

        return renderer
    }

    fun getDotSeparatorIndex(runs: JsonArray): Int {
        return runs.indexOf(DOT_SEPARATOR_RUN).takeIf { it >= 0 } ?: runs.size
    }

    fun parseDuration(duration: String?): Int? {
        if (duration.isNullOrBlank()) return null

        val durationSplit = duration.trim().split(":")
        if (durationSplit.any { !it.matches(Regex("\\d+")) }) return null

        val multipliers = listOf(1, 60, 3600)
        return durationSplit.reversed().zip(multipliers).sumOf { (time, multiplier) ->
            multiplier * time.toInt()
        }
    }

    fun parseLikeStatus(service: JsonDict): String {
        val status = navigatePath(service, listOf("likeEndpoint", "status"), true) as? String
        return status ?: "INDIFFERENT"
    }

    fun parseIdName(data: JsonDict): Map<String, String?> {
        return mapOf(
            "name" to (data["text"] as? String),
            "id" to (navigatePath(data, NAVIGATION_BROWSE_ID, true) as? String)
        )
    }

    fun findObjectByKey(items: List<Any?>, key: String): Map<String, Any?>? {
        return items.filterIsInstance<Map<String, Any?>>().find { it.containsKey(key) }
    }

    fun parseArtistsRuns(runs: JsonArray): JsonArray {
        return runs.mapNotNull { run ->
            val text = run.jsonObject["text"]?.jsonPrimitive?.contentOrNull
            val browseId = navigatePath(run.jsonObject, NAVIGATION_BROWSE_ID, true)

            if (text != null) {
                buildJsonArray {
                    addJsonObject { "name" to text }
                    addJsonObject { "id" to browseId }
                }
            } else null
        } as JsonArray
    }

    fun parseSongRuns(runs: JsonArray, skipTypeSpec: Boolean = false): JsonObject {
        val parsed: JsonObject = buildJsonObject {  }
        var processedRuns = runs.jsonArray

        // Skip type specifier if requested
        if (skipTypeSpec && processedRuns.size > 2) {
            val firstRun = parseSongRun(processedRuns[0].jsonObject)
            val secondRun = processedRuns[1]
            val thirdRun = parseSongRun(processedRuns[2].jsonObject)

            if (firstRun["type"]?.jsonPrimitive?.contentOrNull == "artist" &&
                secondRun == DOT_SEPARATOR_RUN &&
                thirdRun["type"]?.jsonPrimitive?.contentOrNull == "artist"
            ) {
                processedRuns = JsonArray(runs.drop(2))
            }
        }

        processedRuns.forEachIndexed { i, run ->
            if (i % 2 == 1) return@forEachIndexed // Skip separators

            val parsedRun = parseSongRun(run.jsonObject)
            val data = parsedRun["data"]
            val type = parsedRun["type"] as String

            // TODO figure out a way to build json object `parsed` based on following logic
            when (type) {
                "album" -> parsed["album"] = data
                "artist" -> {
                    val artists =
                        parsed["artists"]?.jsonArray
                    artists.add(data)
                }

                "views" -> parsed["views"] = data
                "duration" -> {
                    parsed["duration"] = data
                    parsed["duration_seconds"] = parseDuration(data as String)
                }

                "year" -> parsed["year"] = data
            }
        }

        return parsed
    }

    fun parseSongRun(run: JsonObject): JsonObject {
        val text = run["text"] ?: return buildJsonObject {
            "type" to JsonPrimitive("unknown")
            "data" to null
        }

        if (run.containsKey("navigationEndpoint")) {
            val item = buildJsonObject {
                "name" to text
                "id" to navigatePath(run, NAVIGATION_BROWSE_ID, true)
            }

            val id = item["id"]?.jsonPrimitive?.contentOrNull
            return if (id?.startsWith("MPRE") == true || id?.contains("release_detail") == true) {
                buildJsonObject {
                    "type" to "album"
                    "data" to item
                }
            } else {
                buildJsonObject {
                    "type" to JsonPrimitive("artist")
                    "data" to item
                }
            }
        } else {
            // Parse other types
            val textContent = text.jsonPrimitive.contentOrNull
            return when {
                Pattern.matches("^\\d([^ ])* [^ ]*$", textContent) -> {
                    buildJsonObject {
                        "type" to "views"
                        "data" to JsonPrimitive(textContent?.split(" ")[0])
                    }
                }

                Pattern.matches("^(\\d+:)*\\d+:\\d+$", textContent) -> {
                        buildJsonObject {
                            "type" to "duration"
                            "data" to text
                        }
                    }

                Pattern.matches("^\\d{4}$", textContent) -> {
                        buildJsonObject {
                            "type" to JsonPrimitive("year")
                            "data" to text
                        }
                    }

                else -> {
                    buildJsonObject {
                        "type" to JsonPrimitive("artist")
                        "data" to mapOf("name" to text, "id" to null)
                        }
                }
            }
        }
    }

    fun Any?.toJsonElement(): JsonElement = when (this) {
        null -> JsonNull
        is Number -> JsonPrimitive(this)
        is Boolean -> JsonPrimitive(this)
        is String -> JsonPrimitive(this)
        is Iterable<*> -> JsonArray(this.map { it.toJsonElement() })
        is Map<*, *> -> JsonObject(this.map { it.key.toString() to it.value.toJsonElement() }
            .toMap())
        else -> JsonPrimitive(this.toString()) // Fallback
    }

}
