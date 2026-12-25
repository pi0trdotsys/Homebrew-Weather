package dev.pi0trdotsys.homebrewweather.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The app installs on Android 7, which has no notification channels: touching the class there crashes the refresh. */
class OldAndroidTest {
    @Test
    fun channelsAreMadeOnlyThroughTheCompatClasses() {
        val sources = File("src/main/java").walkTopDown().filter { it.extension == "kt" || it.extension == "java" }.toList()
        assertTrue("no sources found", sources.isNotEmpty())
        val offenders = sources.filter { it.readText().contains("android.app.NotificationChannel") }.map { it.name }
        assertEquals(emptyList<String>(), offenders)
    }
}
