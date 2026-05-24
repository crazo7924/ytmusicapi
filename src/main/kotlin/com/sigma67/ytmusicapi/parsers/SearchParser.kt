package com.sigma67.ytmusicapi.parsers

import com.sigma67.ytmusicapi.*
import com.sigma67.ytmusicapi.NavigationPaths.CARD_SHELF_TITLE
import com.sigma67.ytmusicapi.NavigationPaths.MENU_PLAYLIST_ID
import com.sigma67.ytmusicapi.NavigationPaths.NAVIGATION_BROWSE_ID
import com.sigma67.ytmusicapi.NavigationPaths.NAVIGATION_VIDEO_TYPE
import com.sigma67.ytmusicapi.NavigationPaths.PLAY_BUTTON
import com.sigma67.ytmusicapi.NavigationPaths.SUBTITLE
import com.sigma67.ytmusicapi.NavigationPaths.SUBTITLE2
import com.sigma67.ytmusicapi.NavigationPaths.THUMBNAILS
import com.sigma67.ytmusicapi.NavigationPaths.THUMBNAIL_OVERLAY_NAVIGATION
import com.sigma67.ytmusicapi.NavigationPaths.TITLE_TEXT
import com.sigma67.ytmusicapi.NavigationPaths.WATCH_VIDEO_ID
import com.sigma67.ytmusicapi.parsers.Utils.getItemText
import com.sigma67.ytmusicapi.parsers.Utils.parseArtistsRuns
import com.sigma67.ytmusicapi.parsers.Utils.parseDuration
import com.sigma67.ytmusicapi.parsers.Utils.parseIdName
import com.sigma67.ytmusicapi.parsers.Utils.parseSongRuns
import com.sigma67.ytmusicapi.parsers.Utils.toJsonElement
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlin.collections.emptyList

/**
 * Search parser implementation
 */



object SearchParser {

    val ALL_RESULT_TYPES = listOf(
        "album", "artist", "playlist", "song", "video", "station", "profile", "podcast", "episode"
    )

    val API_RESULT_TYPES = listOf("single", "ep") + ALL_RESULT_TYPES
    fun getSearchResultType(resultTypeLocal: String?, resultTypesLocal: List<String>): String? {
        if (resultTypeLocal.isNullOrBlank()) return null

        val resultType = resultTypeLocal.lowercase()
        return if (resultType in resultTypesLocal) {
            ALL_RESULT_TYPES[resultTypesLocal.indexOf(resultType)]
        } else {
            "album" // default to album
        }
    }

    fun parseTopResult(data: JsonDict, searchResultTypes: List<String>): JsonDict {
        val resultType =
            getSearchResultType(navigatePath(data, SUBTITLE), searchResultTypes)
        val category = navigatePath(data, CARD_SHELF_TITLE, true) ?: "Top result"

        val searchResult = mutableMapOf<String, JsonElement?>(
            "category" to category.toJsonElement(),
            "resultType" to resultType.toJsonElement()
        )

        when (resultType) {
            "artist" -> {
                val subscribers = navigatePath(data, SUBTITLE2, true) as? String
                if (subscribers != null) {
                    searchResult["subscribers"] = subscribers.split(" ")[0].toJsonElement()
                }
                val artistInfo = parseSongRuns(navigatePath(data, listOf("title", "runs")) ?: emptyList())
                searchResult.putAll(artistInfo as Map<String, JsonElement?>)
            }

            "song", "video" -> {
                val onTap = data["onTap"] as? JsonDict
                if (onTap != null) {
                    searchResult["videoId"] = navigatePath(onTap, WATCH_VIDEO_ID)
                    searchResult["videoType"] = navigatePath(onTap, NAVIGATION_VIDEO_TYPE)
                }

                searchResult["title"] = navigatePath(data, TITLE_TEXT)
                val runs =
                    navigatePath(data, listOf("subtitle", "runs")) ?: emptyList()
                val songInfo = parseSongRuns(runs)
                searchResult.putAll(songInfo as Map<String, JsonElement?>)
            }

            "album" -> {
                searchResult["browseId"] = navigatePath(data, TITLE_TEXT + NAVIGATION_BROWSE_ID, true)
                val buttonCommand = navigatePath(
                    data,
                    listOf("buttons", 0, "buttonRenderer", "command"),
                    true
                ) as? JsonDict
                searchResult["playlistId"] =
                    AlbumsParser.parseAlbumPlaylistIdIfExists(buttonCommand)

                searchResult["title"] = navigatePath(data, TITLE_TEXT)
                val runs =
                    navigatePath(data, listOf("subtitle", "runs")) ?: emptyList()
                val albumInfo = parseSongRuns(runs)
                searchResult.putAll(albumInfo as Map<String, JsonElement?>)
            }

            "playlist" -> {
                searchResult["playlistId"] = navigatePath(data, MENU_PLAYLIST_ID)
                searchResult["title"] = navigatePath(data, TITLE_TEXT)
                val runs =
                    navigatePath(data, listOf("subtitle", "runs")) ?: emptyList()
                searchResult["author"] = parseArtistsRuns(runs)
            }

            "episode" -> {
                searchResult["title"] = navigatePath(data, TITLE_TEXT)
                searchResult["videoId"] =
                    navigatePath(data, THUMBNAIL_OVERLAY_NAVIGATION + WATCH_VIDEO_ID)
                searchResult["videoType"] = navigatePath(
                    data,
                    THUMBNAIL_OVERLAY_NAVIGATION + NAVIGATION_VIDEO_TYPE
                )
                val runs =
                    navigatePath(data, listOf("subtitle", "runs")) ?: emptyList()
                if (runs.size > 2) {
                    searchResult["date"] = (runs[0] as? JsonDict)?.get("text")
                    searchResult["podcast"] = parseIdName(runs[2] as? JsonDict ?: emptyMap())
                }
            }
        }

        searchResult["thumbnails"] = navigatePath(data, THUMBNAILS, true)
        return searchResult as JsonDict
    }

    fun parseSearchResult(data: JsonArray, resultType: String?, category: String?): JsonDict {
        val defaultOffset = if (resultType == null || resultType == "album") 2 else 0
        val searchResult = mutableMapOf<String, JsonElement?>("category" to category.toJsonElement())

        val videoType = navigatePath(
            data,
            listOf(PLAY_BUTTON, "playNavigationEndpoint", NAVIGATION_VIDEO_TYPE),
            true
        )

        // Determine result type based on browseId if not provided
        val browseId = navigatePath(data, NAVIGATION_BROWSE_ID, true)?.jsonPrimitive?.contentOrNull
        val finalResultType = resultType ?: when {
            browseId?.startsWith("VM") == true -> "playlist"
            browseId?.startsWith("RD") == true -> "playlist"
            browseId?.startsWith("VL") == true -> "playlist"
            browseId?.startsWith("MPLA") == true -> "artist"
            browseId?.startsWith("MPRE") == true -> "album"
            else -> null
        }

        searchResult["resultType"] = finalResultType.toJsonElement()

        // Parse based on result type
        when (finalResultType) {
            "song", "video" -> {
                searchResult["videoId"] =
                    navigatePath(data, listOf("playlistItemData", WATCH_VIDEO_ID), true)
                        ?: navigatePath(data, WATCH_VIDEO_ID, true)
                searchResult["videoType"] = videoType
                searchResult["title"] = getItemText(data, 0).toJsonElement()
                searchResult["artists"] = SongsParser.parseSongArtists(data, 1).toJsonElement()
                searchResult["album"] = SongsParser.parseSongAlbum(data, 2).toJsonElement()
                val durationText = getItemText(data, 3)
                searchResult["duration"] = durationText.toJsonElement()
                searchResult["duration_seconds"] = parseDuration(durationText).toJsonElement()
            }

            "album" -> {
                searchResult["browseId"] = navigatePath(data as JsonDict, NAVIGATION_BROWSE_ID, true)
                searchResult["title"] = getItemText(data, 0).toJsonElement()
                searchResult["type"] = getItemText(data, 1).toJsonElement()
                searchResult["artist"] = getItemText(data, 2).toJsonElement()
                searchResult["year"] = getItemText(data, 3).toJsonElement()
                searchResult["playlistId"] = navigatePath(
                    data as JsonDict,
                    listOf(
                        "overlay",
                        "musicItemThumbnailOverlayRenderer",
                        "content",
                        "musicPlayButtonRenderer",
                        "playNavigationEndpoint",
                        "watchPlaylistEndpoint",
                        "playlistId"
                    ),
                    true
                )
            }

            "playlist" -> {
                searchResult["browseId"] = navigatePath(data as JsonDict, NAVIGATION_BROWSE_ID, true)
                searchResult["title"] = getItemText(data, 0).toJsonElement()
                searchResult["author"] = getItemText(data, 1).toJsonElement()
                searchResult["itemCount"] = getItemText(data, 2).toJsonElement()
                searchResult["playlistId"] = navigatePath(
                    data as JsonDict,
                    listOf(
                        "overlay",
                        "musicItemThumbnailOverlayRenderer",
                        "content",
                        "musicPlayButtonRenderer",
                        "playNavigationEndpoint",
                        "watchPlaylistEndpoint",
                        "playlistId"
                    ),
                    true
                )
            }

            "artist" -> {
                searchResult["browseId"] = navigatePath(data as JsonDict, NAVIGATION_BROWSE_ID, true)
                searchResult["artist"] = getItemText(data, 0).toJsonElement()
                searchResult["subscribers"] = getItemText(data, 1).toJsonElement()
            }
        }

        searchResult["thumbnails"] = navigatePath(data as JsonDict, THUMBNAILS, true)
        return searchResult as JsonDict
    }

    fun parseSearchResults(data: JsonArray): JsonArray  {
        return buildJsonArray {
            data.forEach { item ->
                try {
                    val itemDict = item.jsonArray
                    add(parseSearchResult(itemDict, null, null).toJsonElement())
                } catch (_: Exception) {
                    // Skip invalid items
                }
            }
        }
    }
}
