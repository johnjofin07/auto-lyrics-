package com.aalyrics.source

/** Filter before observing metadata or queues: never fall back to arbitrary media apps. */
object PlayerPrivacy {
    fun allows(packageName: String): Boolean = packageName == "com.google.android.apps.youtube.music"
}
