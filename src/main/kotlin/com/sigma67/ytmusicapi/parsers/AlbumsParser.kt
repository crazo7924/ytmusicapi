package com.sigma67.ytmusicapi.parsers

import com.sigma67.ytmusicapi.NavigationPaths.BADGE_LABEL
import com.sigma67.ytmusicapi.NavigationPaths.DESCRIPTION
import com.sigma67.ytmusicapi.NavigationPaths.DESCRIPTION_SHELF
import com.sigma67.ytmusicapi.NavigationPaths.NAVIGATION_BROWSE_ID
import com.sigma67.ytmusicapi.NavigationPaths.RESPONSIVE_HEADER
import com.sigma67.ytmusicapi.NavigationPaths.SECTION_LIST_ITEM
import com.sigma67.ytmusicapi.NavigationPaths.SUBTITLE
import com.sigma67.ytmusicapi.NavigationPaths.SUBTITLE_BADGE_LABEL
import com.sigma67.ytmusicapi.NavigationPaths.TAB_CONTENT
import com.sigma67.ytmusicapi.NavigationPaths.THUMBNAILS
import com.sigma67.ytmusicapi.NavigationPaths.TITLE_TEXT
import com.sigma67.ytmusicapi.NavigationPaths.TWO_COLUMN_RENDERER
import com.sigma67.ytmusicapi.NavigationPaths.WATCH_PID
import com.sigma67.ytmusicapi.NavigationPaths.WATCH_PLAYLIST_ID
import com.sigma67.ytmusicapi.navigatePath
import com.sigma67.ytmusicapi.parsers.Utils.parseArtistsRuns
import com.sigma67.ytmusicapi.parsers.Utils.parseLikeStatus
import com.sigma67.ytmusicapi.parsers.Utils.parseSongRuns
import com.sigma67.ytmusicapi.parsers.Utils.toJsonElement
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Albums parser implementation
 */

object AlbumsParser {
    fun parseAlbum(data: JsonObject): JsonObject {
        val album = mutableMapOf<String, Any?>()

        album["title"] = navigatePath(data, TITLE_TEXT, true)
        album["browseId"] = navigatePath(data, NAVIGATION_BROWSE_ID, true)
        album["thumbnails"] = navigatePath(data, THUMBNAILS, true)

        val subtitleRuns = navigatePath(data, listOf("subtitle", "runs"), true)?.toJsonElement()
        if (subtitleRuns != null) {
            for (run in subtitleRuns.jsonArray) {
                val runMap = run.jsonObject
                val text = runMap["text"]?.jsonPrimitive?.content ?: continue
                if (text.all { it.isDigit() }) {
                    album["year"] = text
                } else if (text.equals("Album", ignoreCase = true) || text.equals("Single", ignoreCase = true) || text.equals("EP", ignoreCase = true)) {
                    album["type"] = text
                }
            }

            // Extract artists from runs that have a navigationEndpoint
            album["artists"] = subtitleRuns.jsonArray.mapNotNull { run ->
                val runObj = run.jsonObject
                if (runObj.containsKey("navigationEndpoint")) {
                    Utils.parseIdName(runObj)
                } else {
                    null
                }
            }
        }

        album["isExplicit"] = navigatePath(data, BADGE_LABEL, true) != null

        return album.toJsonElement().jsonObject
    }

    fun parseAlbumHeader2024(data: JsonObject): JsonObject {
        val header = navigatePath(
            data,
            listOf(TWO_COLUMN_RENDERER, TAB_CONTENT, SECTION_LIST_ITEM, RESPONSIVE_HEADER),
            true
        ) as? JsonObject ?: return JsonObject(emptyMap())

        val album = mutableMapOf(
            "title" to navigatePath(header, TITLE_TEXT, true),
            "type" to navigatePath(header, SUBTITLE, true),
            "thumbnails" to navigatePath(header, THUMBNAILS, true),
            "isExplicit" to (navigatePath(header, SUBTITLE_BADGE_LABEL, true) != null)
        )

        // Description
        album["description"] =
            navigatePath(header, listOf("description", DESCRIPTION_SHELF, DESCRIPTION), true)

        // Album info from subtitle runs
        val subtitleRuns = navigatePath(header, listOf("subtitle", "runs"), true)?.jsonArray
        if (subtitleRuns != null && subtitleRuns.size >= 3) {
            val albumInfo = parseSongRuns(JsonArray(subtitleRuns.drop(2)))
            album.putAll(albumInfo)
        }

        // Artists from strapline
        val straplineRuns =
            navigatePath(header, listOf("straplineTextOne", "runs"), true)?.jsonArray
        album["artists"] = if (straplineRuns != null) parseArtistsRuns(straplineRuns) else null

        // Track count and duration from second subtitle
        val secondSubtitleRuns =
            navigatePath(header, listOf("secondSubtitle", "runs"), true)?.jsonArray
        if (secondSubtitleRuns != null && secondSubtitleRuns.size > 1) {
            album["trackCount"] = secondSubtitleRuns[0].jsonObject["text"]?.jsonPrimitive?.content
            album["duration"] = secondSubtitleRuns[2].jsonObject["text"]?.jsonPrimitive?.content
        } else if (secondSubtitleRuns != null && secondSubtitleRuns.size == 1) {
            album["duration"] = secondSubtitleRuns[0].jsonObject["text"]?.jsonPrimitive?.content
        }

        // Audio playlist ID and like status
        val buttons = navigatePath(header, listOf("buttons"), true)?.jsonArray
        if (buttons != null) {
            val playButton = buttons.find { button ->
                navigatePath(button, listOf("musicPlayButtonRenderer"), true) != null
            }

            if (playButton != null) {
                album["audioPlaylistId"] = navigatePath(
                    playButton,
                    listOf("musicPlayButtonRenderer", "playNavigationEndpoint", WATCH_PID),
                    true
                )
                    ?: navigatePath(
                        playButton,
                        listOf(
                            "musicPlayButtonRenderer",
                            "playNavigationEndpoint",
                            WATCH_PLAYLIST_ID
                        ),
                        true
                    )
            }

            val toggleButton = buttons.find { button ->
                navigatePath(button, listOf("toggleButtonRenderer"), true) != null
            }

            if (toggleButton != null) {
                val service = navigatePath(
                    toggleButton,
                    listOf("toggleButtonRenderer", "defaultServiceEndpoint"),
                    true
                )
                album["likeStatus"] =
                    if (service != null) parseLikeStatus(service) else "INDIFFERENT"
            } else {
                album["likeStatus"] = "INDIFFERENT"
            }
        }

        return album.toJsonElement().jsonObject
    }

    fun parseAlbums(data: JsonElement): JsonElement {
        return JsonArray(data.jsonArray.mapNotNull { item ->
            try {
                parseAlbum(item.jsonObject)
            } catch (_: Exception) {
                null
            }
        })
    }

    fun parseAlbumPlaylistIdIfExists(data: JsonArray?): JsonElement? {
        if (data == null) return null
        return navigatePath(data, WATCH_PID, true)
            ?: navigatePath(data, WATCH_PLAYLIST_ID, true)
    }
}