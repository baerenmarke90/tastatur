// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.latin.utils.FoldableUtils
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSensor

@RunWith(RobolectricTestRunner::class)
class FoldSensorTest {
    /** Bei dunklem Bildschirm braucht niemand den Winkel des Scharniers. */
    @Test fun Scharniersensor_laeuft_nur_bei_hellem_Bildschirm() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val sensors = shadowOf(context.getSystemService(SensorManager::class.java))
        sensors.addSensor(ShadowSensor.newInstance(Sensor.TYPE_HINGE_ANGLE))
        fun listening(after: String? = null): Int {
            after?.let { context.sendBroadcast(Intent(it)); shadowOf(Looper.getMainLooper()).idle() }
            return sensors.listeners.size
        }
        val observer = FoldableUtils.FoldableObserver(context)
        assertEquals(1, listening())
        assertEquals(0, listening(Intent.ACTION_SCREEN_OFF))
        assertEquals(1, listening(Intent.ACTION_SCREEN_ON))
        assertEquals(1, listening(Intent.ACTION_SCREEN_ON))
        observer.unregister(context)
        assertEquals(0, listening())
        assertEquals(0, listening(Intent.ACTION_SCREEN_ON))
    }
}
