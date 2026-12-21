package com.rawi.app

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Smoke test: the activity starts and composes the first screen without an exception.
 * It says nothing about how the screen looks or whether playback works; it only proves the
 * app opens.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w393dp-h852dp-xhdpi")
class SmokeTest {

    @Test
    fun theActivityOpensAndStaysUp() {
        assertNotNull(ApplicationProvider.getApplicationContext<android.content.Context>())
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertNotNull("the activity was created", activity)
        assertFalse("the activity did not finish while opening", activity.isFinishing)
        controller.pause().stop().destroy()
    }
}
