package com.example.mobileprivacyscanner.data

import android.graphics.drawable.Drawable

/**
 * Data class representing an installed application
 *
 * @param name Display name of the application
 * @param packageName Unique package identifier
 * @param icon Application icon
 * @param versionName Version name (e.g., "1.0")
 * @param versionCode Version code as integer
 * @param permissions List of declared permissions in the manifest
 */
data class AppInfo(
    val name: String,
    val packageName: String,
    val icon: Drawable?,
    val versionName: String,
    val versionCode: Int,
    val permissions: List<String> = emptyList()
)

