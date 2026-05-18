package com.example.mobileprivacyscanner

/**
 * Embedded tracker signature database.
 *
 * Each entry maps a well-known tracker SDK to one or more DEX package prefixes
 * that uniquely identify it in compiled bytecode.  The list is based on the
 * Exodus Privacy tracker database and other public intelligence.
 *
 * Format: TrackerSignature(name, category, packagePrefixes, website)
 */
object TrackerDatabase {

    data class TrackerSignature(
        val name: String,
        val category: TrackerCategory,
        /** DEX class-name prefixes (with '/' as separator, as found in dex class descriptors) */
        val packagePrefixes: List<String>,
        val website: String = ""
    )

    val signatures: List<TrackerSignature> = listOf(

        // ── Analytics ─────────────────────────────────────────────────────────
        TrackerSignature(
            name = "Firebase Analytics",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf(
                "com/google/firebase/analytics",
                "com/google/android/gms/measurement"
            ),
            website = "https://firebase.google.com/products/analytics"
        ),
        TrackerSignature(
            name = "Google Analytics",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf(
                "com/google/analytics",
                "com/google/android/gms/analytics"
            ),
            website = "https://analytics.google.com"
        ),
        TrackerSignature(
            name = "Mixpanel",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf("com/mixpanel/android"),
            website = "https://mixpanel.com"
        ),
        TrackerSignature(
            name = "Amplitude",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf("com/amplitude/api", "com/amplitude/analytics"),
            website = "https://amplitude.com"
        ),
        TrackerSignature(
            name = "Segment",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf("com/segment/analytics"),
            website = "https://segment.com"
        ),
        TrackerSignature(
            name = "Flurry Analytics",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf("com/flurry/android"),
            website = "https://developer.yahoo.com/flurry"
        ),
        TrackerSignature(
            name = "AppsFlyer",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf("com/appsflyer"),
            website = "https://appsflyer.com"
        ),
        TrackerSignature(
            name = "Adjust",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf("com/adjust/sdk"),
            website = "https://adjust.com"
        ),
        TrackerSignature(
            name = "Branch",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf("io/branch/referral"),
            website = "https://branch.io"
        ),
        TrackerSignature(
            name = "CleverTap",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf("com/clevertap/android"),
            website = "https://clevertap.com"
        ),
        TrackerSignature(
            name = "Singular",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf("com/singular/sdk"),
            website = "https://singular.net"
        ),
        TrackerSignature(
            name = "Kochava",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf("com/kochava/base"),
            website = "https://kochava.com"
        ),
        TrackerSignature(
            name = "Countly",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf("ly/count/android/sdk"),
            website = "https://count.ly"
        ),
        TrackerSignature(
            name = "Heap",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf("io/heap/android"),
            website = "https://heap.io"
        ),
        TrackerSignature(
            name = "Fullstory",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf("com/fullstory"),
            website = "https://fullstory.com"
        ),
        TrackerSignature(
            name = "Intercom",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf("io/intercom/android"),
            website = "https://intercom.com"
        ),
        TrackerSignature(
            name = "Braze (Appboy)",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf("com/appboy", "com/braze"),
            website = "https://braze.com"
        ),
        TrackerSignature(
            name = "Localytics",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf("com/localytics/android"),
            website = "https://localytics.com"
        ),
        TrackerSignature(
            name = "MoEngage",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf("com/moengage/core"),
            website = "https://moengage.com"
        ),
        TrackerSignature(
            name = "Leanplum",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf("com/leanplum"),
            website = "https://leanplum.com"
        ),
        TrackerSignature(
            name = "Iterable",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf("com/iterable/iterableapi"),
            website = "https://iterable.com"
        ),
        TrackerSignature(
            name = "Urban Airship",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf("com/urbanairship"),
            website = "https://urbanairship.com"
        ),
        TrackerSignature(
            name = "Taplytics",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf("com/taplytics/sdk"),
            website = "https://taplytics.com"
        ),
        TrackerSignature(
            name = "Smartlook",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf("com/smartlook/sdk"),
            website = "https://smartlook.com"
        ),
        TrackerSignature(
            name = "New Relic",
            category = TrackerCategory.ANALYTICS,
            packagePrefixes = listOf("com/newrelic/agent/android"),
            website = "https://newrelic.com"
        ),

        // ── Advertising ───────────────────────────────────────────────────────
        TrackerSignature(
            name = "Google AdMob",
            category = TrackerCategory.ADVERTISING,
            packagePrefixes = listOf(
                "com/google/android/gms/ads",
                "com/google/ads"
            ),
            website = "https://admob.google.com"
        ),
        TrackerSignature(
            name = "Facebook Ads",
            category = TrackerCategory.ADVERTISING,
            packagePrefixes = listOf("com/facebook/ads"),
            website = "https://www.facebook.com/business/ads"
        ),
        TrackerSignature(
            name = "Facebook Audience Network",
            category = TrackerCategory.ADVERTISING,
            packagePrefixes = listOf("com/facebook/audience"),
            website = "https://developers.facebook.com/products/audience-network"
        ),
        TrackerSignature(
            name = "MoPub",
            category = TrackerCategory.ADVERTISING,
            packagePrefixes = listOf("com/mopub/mobileads"),
            website = "https://www.mopub.com"
        ),
        TrackerSignature(
            name = "AppLovin",
            category = TrackerCategory.ADVERTISING,
            packagePrefixes = listOf("com/applovin"),
            website = "https://applovin.com"
        ),
        TrackerSignature(
            name = "IronSource",
            category = TrackerCategory.ADVERTISING,
            packagePrefixes = listOf("com/ironsource/mediationsdk"),
            website = "https://ironsource.com"
        ),
        TrackerSignature(
            name = "Unity Ads",
            category = TrackerCategory.ADVERTISING,
            packagePrefixes = listOf("com/unity3d/ads", "com/unity3d/services/ads"),
            website = "https://unity.com/solutions/unity-ads"
        ),
        TrackerSignature(
            name = "Vungle",
            category = TrackerCategory.ADVERTISING,
            packagePrefixes = listOf("com/vungle/warren"),
            website = "https://vungle.com"
        ),
        TrackerSignature(
            name = "InMobi",
            category = TrackerCategory.ADVERTISING,
            packagePrefixes = listOf("com/inmobi/ads"),
            website = "https://inmobi.com"
        ),
        TrackerSignature(
            name = "Chartboost",
            category = TrackerCategory.ADVERTISING,
            packagePrefixes = listOf("com/chartboost/sdk"),
            website = "https://chartboost.com"
        ),
        TrackerSignature(
            name = "AdColony",
            category = TrackerCategory.ADVERTISING,
            packagePrefixes = listOf("com/jirbo/adcolony", "com/adcolony/sdk"),
            website = "https://adcolony.com"
        ),
        TrackerSignature(
            name = "Tapjoy",
            category = TrackerCategory.ADVERTISING,
            packagePrefixes = listOf("com/tapjoy"),
            website = "https://tapjoy.com"
        ),
        TrackerSignature(
            name = "Smaato",
            category = TrackerCategory.ADVERTISING,
            packagePrefixes = listOf("com/smaato/soma"),
            website = "https://smaato.com"
        ),
        TrackerSignature(
            name = "StartApp",
            category = TrackerCategory.ADVERTISING,
            packagePrefixes = listOf("com/startapp/sdk"),
            website = "https://startapp.com"
        ),
        TrackerSignature(
            name = "Yandex Ads",
            category = TrackerCategory.ADVERTISING,
            packagePrefixes = listOf("com/yandex/mobile/ads"),
            website = "https://yandex.com/dev/mobile-ads"
        ),
        TrackerSignature(
            name = "Digital Turbine (Loopme)",
            category = TrackerCategory.ADVERTISING,
            packagePrefixes = listOf("com/loopme"),
            website = "https://www.digitalturbine.com"
        ),
        TrackerSignature(
            name = "Criteo",
            category = TrackerCategory.ADVERTISING,
            packagePrefixes = listOf("com/criteo/publisher"),
            website = "https://criteo.com"
        ),

        // ── Crash Reporting ───────────────────────────────────────────────────
        TrackerSignature(
            name = "Firebase Crashlytics",
            category = TrackerCategory.CRASH_REPORTING,
            packagePrefixes = listOf(
                "com/google/firebase/crashlytics",
                "com/crashlytics/android"
            ),
            website = "https://firebase.google.com/products/crashlytics"
        ),
        TrackerSignature(
            name = "Sentry",
            category = TrackerCategory.CRASH_REPORTING,
            packagePrefixes = listOf("io/sentry/android"),
            website = "https://sentry.io"
        ),
        TrackerSignature(
            name = "Bugsnag",
            category = TrackerCategory.CRASH_REPORTING,
            packagePrefixes = listOf("com/bugsnag/android"),
            website = "https://bugsnag.com"
        ),
        TrackerSignature(
            name = "Rollbar",
            category = TrackerCategory.CRASH_REPORTING,
            packagePrefixes = listOf("com/rollbar/android"),
            website = "https://rollbar.com"
        ),
        TrackerSignature(
            name = "Instabug",
            category = TrackerCategory.CRASH_REPORTING,
            packagePrefixes = listOf("com/instabug/library"),
            website = "https://instabug.com"
        ),
        TrackerSignature(
            name = "Datadog",
            category = TrackerCategory.CRASH_REPORTING,
            packagePrefixes = listOf("com/datadog/android"),
            website = "https://datadoghq.com"
        ),
        TrackerSignature(
            name = "ACRA",
            category = TrackerCategory.CRASH_REPORTING,
            packagePrefixes = listOf("org/acra"),
            website = "https://github.com/ACRA/acra"
        ),

        // ── Fingerprinting / Device ID ────────────────────────────────────────
        TrackerSignature(
            name = "Singular Device Fingerprint",
            category = TrackerCategory.FINGERPRINTING,
            packagePrefixes = listOf("com/singular/sdk/internal/fingerprint"),
            website = "https://singular.net"
        ),
        TrackerSignature(
            name = "Didomi",
            category = TrackerCategory.FINGERPRINTING,
            packagePrefixes = listOf("io/didomi/sdk"),
            website = "https://didomi.io"
        ),
        TrackerSignature(
            name = "Digital Element",
            category = TrackerCategory.FINGERPRINTING,
            packagePrefixes = listOf("com/digitalelement"),
            website = "https://digitalelement.com"
        ),

        // ── Profiling ─────────────────────────────────────────────────────────
        TrackerSignature(
            name = "OneSignal",
            category = TrackerCategory.PROFILING,
            packagePrefixes = listOf("com/onesignal"),
            website = "https://onesignal.com"
        ),
        TrackerSignature(
            name = "Tenjin",
            category = TrackerCategory.PROFILING,
            packagePrefixes = listOf("com/tenjin/android"),
            website = "https://tenjin.io"
        ),
        TrackerSignature(
            name = "Clearbit",
            category = TrackerCategory.PROFILING,
            packagePrefixes = listOf("com/clearbit/android"),
            website = "https://clearbit.com"
        ),

        // ── Location ──────────────────────────────────────────────────────────
        TrackerSignature(
            name = "HERE Maps",
            category = TrackerCategory.LOCATION,
            packagePrefixes = listOf("com/here/sdk"),
            website = "https://developer.here.com"
        ),
        TrackerSignature(
            name = "Foursquare Pilgrim SDK",
            category = TrackerCategory.LOCATION,
            packagePrefixes = listOf("com/foursquare/pilgrim"),
            website = "https://developer.foursquare.com/places/sdk"
        ),
        TrackerSignature(
            name = "Skyhook",
            category = TrackerCategory.LOCATION,
            packagePrefixes = listOf("com/skyhookwireless"),
            website = "https://skyhooklocation.com"
        ),

        // ── Social ────────────────────────────────────────────────────────────
        TrackerSignature(
            name = "Facebook Login / SDK",
            category = TrackerCategory.SOCIAL,
            packagePrefixes = listOf("com/facebook/login", "com/facebook/share"),
            website = "https://developers.facebook.com/docs/android"
        ),
        TrackerSignature(
            name = "Twitter SDK",
            category = TrackerCategory.SOCIAL,
            packagePrefixes = listOf("com/twitter/sdk/android"),
            website = "https://developer.twitter.com"
        )
    )
}
