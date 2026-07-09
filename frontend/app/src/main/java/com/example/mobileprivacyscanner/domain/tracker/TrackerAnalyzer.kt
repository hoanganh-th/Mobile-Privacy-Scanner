package com.example.mobileprivacyscanner.domain.tracker

import android.content.Context
import com.example.mobileprivacyscanner.data.TrackerInfo
import com.example.mobileprivacyscanner.data.TrackerScanResult
import net.dongliu.apk.parser.ApkFile
import java.io.File


class TrackerAnalyzer(private val context: Context) {

    companion object {
        private const val TAG = "TrackerAnalyzer"
        private const val MIN_MATCH_THRESHOLD = 1
    }

    fun scanPackage(packageName: String): TrackerScanResult {
        val startTime = System.currentTimeMillis()

        // Step 1: Resolve APK path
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

        // Step 2 & 3: Parse DEX and collect class names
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

        // Step 4: Match against tracker database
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


    private fun resolveApkPath(packageName: String): String {
        val appInfo = context.packageManager.getApplicationInfo(packageName, 0)
        val path = appInfo.sourceDir
            ?: throw IllegalStateException("sourceDir is null for $packageName")
        if (!File(path).exists()) {
            throw IllegalStateException("APK file not found at: $path")
        }
        return path
    }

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


    private fun normaliseDescriptor(descriptor: String): String {
        var s = descriptor.trim()
        if (s.startsWith('L')) s = s.drop(1)
        if (s.endsWith(';'))   s = s.dropLast(1)
        return s
    }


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
                // Trả về 10 lớp đầu tiên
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

        // Sort theo category → name để UI hiển thị ổn định
        return found.sortedWith(compareBy({ it.category.displayName }, { it.name }))
    }
}
