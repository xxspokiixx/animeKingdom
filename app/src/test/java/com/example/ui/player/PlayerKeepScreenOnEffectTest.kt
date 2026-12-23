package com.example.ui.player

import android.app.Activity
import android.view.WindowManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlayerKeepScreenOnEffectTest {

  private val keepScreenOnFlag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON

  @Test
  fun `sets and clears window keep screen on flag`() {
    val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    assertFalse(activity.window.attributes.flags and keepScreenOnFlag != 0)

    activity.setPlayerKeepScreenOn(true)
    assertTrue(activity.window.attributes.flags and keepScreenOnFlag != 0)

    activity.setPlayerKeepScreenOn(false)
    assertFalse(activity.window.attributes.flags and keepScreenOnFlag != 0)
  }
}
