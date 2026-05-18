package com.example.mobileprivacyscanner

import android.content.Context
import android.content.pm.PackageManager
import net.dongliu.apk.parser.ApkFile
import java.io.File

/**
 * Core engine that performs static tracker analysis on an installed APK.
 *
 * Pipeline:
 *  1. Resolve the on-device APK path via [PackageManager]
 *  2. Open the APK with [ApkFile] (apk-parser library) and read DEX class names
 *  3. Normalise class descriptors (e.g. "Lcom/google/firebase/…;") into package paths
 *  4. Match every class against the [TrackerDatabase] signature prefixes
 *  5. Return a [TrackerScanResult] with grouped [TrackerInfo] entries
 *
 * This class is stateless – create one instance and call [scanPackage] as many times as needed.
 */
class TrackerAnalyzer(private val context: Context) {

    companion object {
        private const val TAG = "TrackerAnalyzer"
        /** Minimum number of matched classes required to declare a tracker found. */
        private const val MIN_MATCH_THRESHOLD = 1
    }

    /**
     * Scans the APK of the installed package [packageName] for known tracker SDKs.
     *
     * Must NOT be called on the main thread (file I/O + DEX parsing).
     *
     * @return [TrackerScanResult] – always non-null; check [TrackerScanResult.hasFailed] for errors.
     */
    fun scanPackage(packageName: String): TrackerScanResult {
        val startTime = System.currentTimeMillis()

        // ── Step 1: Resolve APK path ──────────────────────────────────────────
        val apkPath = try {
            resolveApkPath(packageName)
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Failed to resolve APK path for $packageName", e)
            return TrackerScanResult(
                packageName = packageName,
                apkPath = "",
                trackers = emptyList(),
                error = "Cannot locate APK: ${e.message}"
            )
        }

        // ── Step 2 & 3: Parse DEX and collect class names ─────────────────────
        val dexClasses = try {
            extractDexClassNames(apkPath)
        } catch (e: Exception) {
            android.util.Log.e(TAG, "DEX parsing failed for $packageName at $apkPath", e)
            return TrackerScanResult(
                packageName = packageName,
                apkPath = apkPath,
                trackers = emptyList(),
                error = "DEX parse error: ${e.message}"
            )
        }

        android.util.Log.d(TAG, "[$packageName] Found ${dexClasses.size} DEX classes")

        // ── Step 4: Match against tracker database ────────────────────────────
        val trackers = matchTrackers(dexClasses)

        val elapsed = System.currentTimeMillis() - startTime
        android.util.Log.d(TAG, "[$packageName] Scan completed in ${elapsed}ms – ${trackers.size} trackers found")

        return TrackerScanResult(
            packageName = packageName,
            apkPath = apkPath,
            trackers = trackers,
            scanDurationMs = elapsed
        )
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Private helpers
    // ──────────────────────────────────────────────────────────────────────────

    /**
     * Uses [PackageManager] to find the base APK path for [packageName].
     * On split-APK apps, this returns the base split path which still contains the core DEX files.
     */
    private fun resolveApkPath(packageName: String): String {
        val appInfo = context.packageManager.getApplicationInfo(packageName, 0)
        val path = appInfo.sourceDir
            ?: throw IllegalStateException("sourceDir is null for $packageName")
        if (!File(path).exists()) {
            throw IllegalStateException("APK file not found at: $path")
        }
        return path
    }

    /**
     * Opens the APK via [ApkFile] and returns a [Set] of normalised class package paths.
     *
     * DEX descriptors look like "Lcom/google/firebase/analytics/FirebaseAnalytics;"
     * We strip the leading 'L' and trailing ';' then convert '/' separators to get
     * "com/google/firebase/analytics/FirebaseAnalytics".
     */
    private fun extractDexClassNames(apkPath: String): Set<String> {
        val classes = mutableSetOf<String>()

        ApkFile(apkPath).use { apkFile ->
            val dexClasses = apkFile.dexClasses
            for (dexClass in dexClasses) {
                val raw = dexClass.classType ?: continue   // e.g. "Lcom/example/Foo;"
                val normalised = normaliseDescriptor(raw)
                if (normalised.isNotEmpty()) {
                    classes.add(normalised)
                }
            }
        }

        return classes
    }

    /**
     * Normalises a DEX class descriptor to a forward-slash-separated package path.
     *
     * Examples:
     *  - "Lcom/google/firebase/analytics/FirebaseAnalytics;" → "com/google/firebase/analytics/FirebaseAnalytics"
     *  - "Landroid/app/Activity;"                            → "android/app/Activity"
     */
    private fun normaliseDescriptor(descriptor: String): String {
        var s = descriptor.trim()
        if (s.startsWith('L')) s = s.drop(1)
        if (s.endsWith(';'))   s = s.dropLast(1)
        return s
    }

    /**
     * Iterates over all signatures in [TrackerDatabase] and finds classes that match each prefix.
     *
     * A class matches a signature prefix if its path starts with that prefix (case-sensitive).
     */
    private fun matchTrackers(classes: Set<String>): List<TrackerInfo> {
        val found = mutableListOf<TrackerInfo>()

        for (signature in TrackerDatabase.signatures) {
            val matched = mutableSetOf<String>()

            for (prefix in signature.packagePrefixes) {
                for (cls in classes) {
                    if (cls.startsWith(prefix)) {
                        matched.add(cls)
                    }
                }
            }

            if (matched.size >= MIN_MATCH_THRESHOLD) {
                // Return a representative subset (max 10 classes as evidence to keep memory low)
                val evidence = matched.toList().take(10)
                found.add(
                    TrackerInfo(
                        name = signature.name,
                        category = signature.category,
                        packageSignature = signature.packagePrefixes.first(),
                        matchedClasses = evidence,
                        website = signature.website
                    )
                )
            }
        }

        // Sort: by category name then tracker name for a consistent UI order
        return found.sortedWith(compareBy({ it.category.displayName }, { it.name }))
    }
}
