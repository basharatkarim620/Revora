package com.example

import android.content.Context
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RevoraNotificationIconTest {

    @Test
    fun testNotificationIconResourceExistsAndResolves() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val drawable = ContextCompat.getDrawable(context, R.drawable.ic_revora_notification)
        assertNotNull("ic_revora_notification drawable must resolve cleanly", drawable)
        assertTrue("ic_revora_notification must have positive bounds", drawable!!.intrinsicWidth > 0 && drawable.intrinsicHeight > 0)
    }

    @Test
    fun testAndroidManifestDeclaresRevoraNotificationIcon() {
        val projectRoot = File(System.getProperty("user.dir") ?: ".").let { dir ->
            if (dir.name == "app") dir.parentFile ?: dir else dir
        }
        val manifestFile = File(projectRoot, "app/src/main/AndroidManifest.xml")
        assertTrue("AndroidManifest.xml must exist", manifestFile.exists())
        val manifestContent = manifestFile.readText()
        assertTrue(
            "AndroidManifest.xml must set default_notification_icon to ic_revora_notification",
            manifestContent.contains("android:name=\"com.google.firebase.messaging.default_notification_icon\"") &&
                    manifestContent.contains("android:resource=\"@drawable/ic_revora_notification\"")
        )
    }

    @Test
    fun testRevoraFirebaseMessagingServiceUsesNotificationIcon() {
        val projectRoot = File(System.getProperty("user.dir") ?: ".").let { dir ->
            if (dir.name == "app") dir.parentFile ?: dir else dir
        }
        val serviceFile = File(projectRoot, "app/src/main/java/com/example/service/RevoraFirebaseMessagingService.kt")
        assertTrue("RevoraFirebaseMessagingService.kt must exist", serviceFile.exists())
        val serviceContent = serviceFile.readText()
        assertTrue(
            "RevoraFirebaseMessagingService must use ic_revora_notification",
            serviceContent.contains("setSmallIcon(R.drawable.ic_revora_notification)")
        )
    }

    @Test
    fun testIconExistsAcrossAllStandardDensityFolders() {
        val projectRoot = File(System.getProperty("user.dir") ?: ".").let { dir ->
            if (dir.name == "app") dir.parentFile ?: dir else dir
        }
        val resDir = File(projectRoot, "app/src/main/res")
        
        // Vector drawable
        val vectorFile = File(resDir, "drawable/ic_revora_notification.xml")
        assertTrue("drawable/ic_revora_notification.xml vector must exist", vectorFile.exists())

        // Densities
        val densities = listOf("drawable-mdpi", "drawable-hdpi", "drawable-xhdpi", "drawable-xxhdpi", "drawable-xxxhdpi")
        for (density in densities) {
            val pngFile = File(resDir, "$density/ic_revora_notification.png")
            assertTrue("$density/ic_revora_notification.png must exist for density compatibility", pngFile.exists())
        }
    }

    @Test
    fun testBrandingAndLauncherIconsPreserved() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val logoDrawable = ContextCompat.getDrawable(context, R.drawable.ic_revora_logo)
        assertNotNull("ic_revora_logo must be preserved for in-app branding", logoDrawable)

        val launcherForeground = ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground)
        assertNotNull("ic_launcher_foreground must be preserved", launcherForeground)
    }
}
