package com.sigma67.ytmusicapi.parsers

import com.sigma67.ytmusicapi.JsonDict
import com.sigma67.ytmusicapi.NavigationPaths.NAVIGATION_BROWSE_ID
import com.sigma67.ytmusicapi.NavigationPaths.THUMBNAILS
import com.sigma67.ytmusicapi.NavigationPaths.TITLE_TEXT
import com.sigma67.ytmusicapi.navigatePath
import com.sigma67.ytmusicapi.parsers.Utils.toJsonElement
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.collections.mapNotNull

/**
 * Artists parser implementation
 */

object ArtistsParser {
    fun parseArtists(data: JsonArray, uploaded: Boolean = false): JsonArray {
        val results = data.mapNotNull { item ->
            try {
                val artist = mutableMapOf<String, JsonElement?>()

                artist["name"] = navigatePath(item, TITLE_TEXT, true)
                artist["browseId"] = navigatePath(item, NAVIGATION_BROWSE_ID, true)
                artist["thumbnails"] = navigatePath(item, THUMBNAILS, true)

                val subtitleRuns =
                    navigatePath(item, listOf("subtitle", "runs"), true)
                if (!subtitleRuns?.jsonArray.isNullOrEmpty()) {
                    val subscriberText = subtitleRuns.jsonArray[0].jsonObject["text"]?.jsonPrimitive?.content
                    artist["subscribers"] = subscriberText?.split(" ")?.get(0)?.toJsonElement()
                }

                if (uploaded) {
                    artist["songs"] =
                        navigatePath(item, listOf("songs", "runs", 0, "text"), true)
                }

                artist.toJsonElement()
            } catch (_: Exception) {
                null
            }
        }
        return JsonArray(results)
    }

    fun parseArtistsRuns(runs: JsonElement): JsonArray {
        val artists = mutableListOf<JsonElement>()
        val step = 2 // Skip every other run to avoid separators

        for (i in 0 until runs.jsonArray.size step step) {
            try {
                val run = runs.jsonArray[i]
                val artist = mutableMapOf(
                    "name" to run.toJsonElement().let { it.jsonObject["text"] },
                    "id" to navigatePath(run, NAVIGATION_BROWSE_ID, true)
                )
                artists.add(artist.toJsonElement())
            } catch (e: Exception) {
                // Skip invalid runs
            }
        }

        return JsonArray(artists)
    }
}