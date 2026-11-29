package com.aalyrics

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity

/** Compatibility entry point: settings now live alongside the player. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(Intent(this, PlayerActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("show_settings", true))
        finish()
    }
}
