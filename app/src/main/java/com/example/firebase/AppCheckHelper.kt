package com.example.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

// App Check contract keys defined by the Firebase SDK and runtime harness.
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

data class FirebaseDiagnostics(
    val isInitialized: Boolean,
    val projectId: String,
    val applicationId: String,
    val firestoreDatabaseId: String,
    val hasWebClientId: Boolean,
    val hasRecaptchaKey: Boolean,
    val appCheckMode: String,
    val errorSummary: String? = null,
)

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        // 1. Ensure FirebaseApp is initialized before installing App Check.
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val apps = FirebaseApp.getApps(context)
        if (apps.isEmpty()) {
            Log.e(TAG, "FirebaseApp failed to initialize. Verify app/google-services.json.")
            return
        }

        if (BuildConfig.DEBUG) {
            // 2. Debug: Read debug token from launch Intent extra if supplied.
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)

            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE,
                )
                // CRITICAL: Use synchronous commit() so the secret is persisted before
                // DebugAppCheckProviderFactory reads it.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully.")
            } else {
                Log.w(TAG, "No debug token found in Intent extra.")
            }

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            // 3. Release: Look up recaptcha_site_key safely to avoid Resources.NotFoundException.
            val resId = context.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", context.packageName)
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank() && siteKey != "recaptcha-site-key-pending-publish") {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                } else {
                    Log.e(TAG, "recaptcha_site_key resource string is blank or pending publish.")
                }
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found in package.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

fun getFirebaseDiagnostics(context: Context): FirebaseDiagnostics {
    return try {
        val apps = FirebaseApp.getApps(context)
        val app = apps.firstOrNull()
        val options = app?.options
        val webClientResId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        val recaptchaResId = context.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", context.packageName)
        val dbId = runCatching { context.getString(R.string.firestore_database_id) }.getOrDefault("")
        val hasWebClient = webClientResId != 0 && runCatching { context.getString(webClientResId).isNotBlank() }.getOrDefault(false)
        val hasRecaptcha = recaptchaResId != 0 && runCatching {
            val v = context.getString(recaptchaResId)
            v.isNotBlank() && v != "recaptcha-site-key-pending-publish"
        }.getOrDefault(false)

        FirebaseDiagnostics(
            isInitialized = app != null && !options?.applicationId.isNullOrBlank() && !options?.projectId.isNullOrBlank(),
            projectId = options?.projectId.orEmpty(),
            applicationId = options?.applicationId.orEmpty(),
            firestoreDatabaseId = dbId,
            hasWebClientId = hasWebClient,
            hasRecaptchaKey = hasRecaptcha,
            appCheckMode = if (BuildConfig.DEBUG) "Debug Provider" else if (hasRecaptcha) "reCAPTCHA Enterprise" else "Unconfigured",
            errorSummary = if (app == null) "FirebaseApp is not initialized (missing or invalid google-services.json)." else null,
        )
    } catch (e: Exception) {
        FirebaseDiagnostics(
            isInitialized = false,
            projectId = "",
            applicationId = "",
            firestoreDatabaseId = "",
            hasWebClientId = false,
            hasRecaptchaKey = false,
            appCheckMode = "Error",
            errorSummary = e.localizedMessage ?: "Failed to read Firebase status.",
        )
    }
}
