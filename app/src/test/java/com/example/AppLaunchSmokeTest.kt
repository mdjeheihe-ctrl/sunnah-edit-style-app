package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.FirebaseAvailability
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * Builds without google-services.json used to crash on launch with
 * "Default FirebaseApp is not initialized". The unit-test classpath has no
 * Firebase config either, so this reproduces that environment.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppLaunchSmokeTest {

    @Test
    fun firebaseIsReportedAsNotConfiguredWithoutGoogleServicesJson() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertFalse(FirebaseAvailability.isConfigured(context))
    }

    @Test
    fun mainActivityLaunchesWithoutFirebaseConfig() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        repeat(5) { ShadowLooper.idleMainLooper() }
        assertFalse("MainActivity finished unexpectedly", controller.get().isFinishing)
        controller.pause().stop().destroy()
    }
}
