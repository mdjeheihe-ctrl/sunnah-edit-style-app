package com.example.data

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp

/** Stable user id used when the app runs without Firebase (offline / local mode). */
const val LOCAL_USER_ID = "local-user"

/**
 * Firebase is only usable when the build contains `app/google-services.json`
 * (the google-services plugin turns it into the `google_app_id` resources that
 * FirebaseApp needs). APKs built outside AI Studio – e.g. on GitHub Actions –
 * often don't have it. Touching `Firebase.auth` / Firestore in that case throws
 * `IllegalStateException: Default FirebaseApp is not initialized` and crashes the
 * app on launch, so every Firebase entry point must check this first.
 */
object FirebaseAvailability {
    private const val TAG = "FirebaseAvailability"

    @Volatile
    private var cached: Boolean? = null

    fun isConfigured(context: Context): Boolean {
        cached?.let { return it }
        val result = try {
            val appContext = context.applicationContext
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                // Returns null (instead of throwing) when google-services.json was missing at build time.
                FirebaseApp.initializeApp(appContext)
            }
            FirebaseApp.getApps(appContext).isNotEmpty()
        } catch (e: Exception) {
            Log.w(TAG, "Firebase could not be initialized; running in local mode.", e)
            false
        }
        if (!result) {
            Log.w(TAG, "google-services.json not bundled – Auth, Firestore and Firebase AI are disabled (local mode).")
        }
        cached = result
        return result
    }
}
