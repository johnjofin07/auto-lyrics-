package com.aalyrics.source

import org.junit.Assert.*
import org.junit.Test

class PlayerPrivacyTest {
    @Test fun permitsOfficialYouTubeMusic() {
        assertTrue(PlayerPrivacy.allows("com.google.android.apps.youtube.music"))
    }
    @Test fun rejectsPersonalVideoPlayersAndLookalikePackages() {
        listOf("org.videolan.vlc", "com.google.android.apps.photos", "com.sec.android.gallery3d",
            "com.google.android.youtube", "com.google.android.apps.youtube.music.fake", "", "app.revanced.android.apps.youtube.music")
            .forEach { assertFalse(it, PlayerPrivacy.allows(it)) }
    }
}
