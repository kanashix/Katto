package dev.katto.app

import android.app.Activity
import android.view.WindowManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowActivity

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [RecentsPolicyShadow::class])
class RecentsPrivacyTest {
    @Test fun blocksRecentsSnapshotsWithoutBlockingForegroundScreenshots() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).create()
        try {
            val activity = controller.get()
            assertFalse(Shadow.extract<RecentsPolicyShadow>(activity).screenshotsEnabled)
            assertEquals(0, activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE)
        } finally {
            controller.destroy()
        }
    }
}

@Implements(Activity::class)
class RecentsPolicyShadow : ShadowActivity() {
    var screenshotsEnabled = true
        private set

    @Implementation(minSdk = 33)
    fun setRecentsScreenshotEnabled(enabled: Boolean) {
        screenshotsEnabled = enabled
    }
}
