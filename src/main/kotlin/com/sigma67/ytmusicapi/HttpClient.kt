package com.sigma67.ytmusicapi

/**
 * HTTP client interface for making requests
 */
interface HttpClient {
    fun post(
        url: String,
        headers: Map<String, String>,
        body: String,
        cookies: Map<String, String> = emptyMap(),
    ): String

    fun get(
        url: String,
        headers: Map<String, String>,
        params: Map<String, String> = emptyMap(),
        cookies: Map<String, String> = emptyMap(),
    ): String
}