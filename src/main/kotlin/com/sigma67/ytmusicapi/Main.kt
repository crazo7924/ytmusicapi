package com.sigma67.ytmusicapi

fun main() {
    // Initialize YTMusic without authentication (unauthorized access)
    val yt = YTMusic()

    println("YTMusic initialized with language: ${yt.language}")

    /*
    // To use with authentication:
    // 1. Copy your cookies from browser as a string
    val authCookie = "PASTE_YOUR_COOKIE_HERE"
    val ytAuth = YTMusic(auth = authCookie)
    println("YTMusic initialized with authentication type: ${ytAuth.authType}")
    */

    // Example of using asMobile context
    yt.asMobile {
        println("Using mobile context...")
        // In a real scenario, you'd call methods here that require mobile headers
        val mobileResults = it.search("Rolling in the Deep")
        mobileResults.forEach { result ->
            println(result)

        }
    }

    // Example of how you would search once implemented
    try {
        println("Searching for 'Rolling in the Deep'...")
        val results = yt.search("Rolling in the Deep")
        results.forEach { result ->
            println(result)
        }
    } catch (e: NotImplementedError) {
        println("Search is not yet implemented: ${e.message}")
    } catch (e: Exception) {
        e.printStackTrace()
    }
}
