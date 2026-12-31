// SPDX-License-Identifier: GPL-3.0-only
// Changed on 2026-12-29 and 2026-12-31 for this app, see NOTICE.md.
package helium314.keyboard.latin.utils

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import helium314.keyboard.latin.define.DebugFlags
import java.util.regex.Pattern
import kotlin.text.split

object FoldableUtils {
    private const val TAG = "FoldableUtils"

    var isFoldable = false
        private set

    var isFolded = false
        private set(value) {
            if (field == value) return
            Log.v(TAG, "set isFolded to $value")
            field = value
            onFoldChanged?.run()
        }

    /** Called on the main thread after [isFolded] changed. HeliBoard waits for the next text field, but here the keyboard is split only when unfolded. */
    var onFoldChanged: Runnable? = null

    /** set [isFoldable] */
    fun init(context: Context) {
        isFoldable = getFeatureString(context) != null || hasFoldSensor(context)
        Log.i(TAG, if (isFoldable) "foldable" else "not foldable")
    }

    private fun hingeSensor(manager: SensorManager): Sensor? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) manager.getDefaultSensor(Sensor.TYPE_HINGE_ANGLE) else null

    private fun hasFoldSensor(context: Context): Boolean {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        // ask for the sensor itself, not every device declares FEATURE_SENSOR_HINGE_ANGLE
        if (hingeSensor(sm) != null) return true
        val allSensors = sm.getSensorList(Sensor.TYPE_ALL)
        if (allSensors.any { it.name == "hinge_angle" }) return true
        if (DebugFlags.DEBUG_ENABLED) {
            allSensors.forEach {
                if (it.name.contains("hinge", true) || it.name.contains("fold", true))
                    Log.v(TAG, "no default hinge sensor, but found ${it.name} with range ${it.maximumRange}")
            }
        }
        return false
    }

    /*
     * much of the code related to display_features is modified from https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/libs/WindowManager/Jetpack/src/androidx/window
     * apparently there is some information encoded in undocumented "display_features" setting in Settings.Global
     * found values
     *  null (we assume this means not foldable, and otherwise the device is foldable -> would need more testing)
     *  empty (when folded, at least according to the user who posted the logs)
     *   ca 40° hinge both directions
     *  fold-[1124,0,1124,2480]-half-opened -> AFTER configuration change (regex no match, but why?)
     *   at ca 40° hinge when opening, 140° when closing
     *  fold-[1124,0,1124,2480]-flat -> no configuration change
     *   at ca 160° hinge
     */
    private const val DISPLAY_FEATURES = "display_features"
    private val displayFeaturesUri = Settings.Global.getUriFor(DISPLAY_FEATURES)
    private val FEATURE_PATTERN = Pattern.compile("([a-z]+)-\\[(\\d+),(\\d+),(\\d+),(\\d+)]-?(flat|half-opened)?")
    private const val FEATURE_TYPE_FOLD = "fold"
    private const val FEATURE_TYPE_HINGE = "hinge"
    private const val PATTERN_STATE_FLAT = "flat"
    private const val PATTERN_STATE_HALF_OPENED = "half-opened"

    fun getFeatureString(context: Context): String? = Settings.Global.getString(context.contentResolver, DISPLAY_FEATURES)

    private fun extractFoldedState(displayFeatures: String): Boolean {
        if (displayFeatures.isEmpty()) return true
        displayFeatures.split(";").forEach {
            try {
                val matcher = FEATURE_PATTERN.matcher(it)
                if (!matcher.matches()) return@forEach
                val featureType = matcher.group(1) // should be FEATURE_TYPE_FOLD or FEATURE_TYPE_HINGE
                val state = matcher.group(6)

                // do we have use for anything other than state? featureType might be useful for debugging
                if (DebugFlags.DEBUG_ENABLED)
                    Log.d(TAG, "found: type $featureType, state $state")
                // without a state this only says where the hinge is, so we don't know and assume unfolded
                return state != null && state != PATTERN_STATE_FLAT && state != PATTERN_STATE_HALF_OPENED
            } catch (e: Exception) {
                Log.w(TAG, "error when checking $it", e)
            }
        }

        return false
    }

    /** Observes changes to [DISPLAY_FEATURES] or hinge angle, and updates [isFolded] on changes */
    class FoldableObserver(context: Context) {
        var sensorRange = 180f

        private val featureStringObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                if (uri != displayFeaturesUri) return
                val featuresString = getFeatureString(context)
                if (featuresString == null) {
                    Log.w(TAG, "$DISPLAY_FEATURES are unexpectedly null")
                    return
                }
                if (DebugFlags.DEBUG_ENABLED)
                    Log.v(TAG, "$DISPLAY_FEATURES changed: $featuresString")
                isFolded = extractFoldedState(featuresString)
            }
        }

        private val sensorListener = object : SensorEventListener {
            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
            override fun onSensorChanged(event: SensorEvent) {
                val angle = event.values?.getOrNull(0)
                // logs from a user showed that
                // * 40° is the change between folded and half-open
                // * 160° is the change between half-open and flat
                // maybe we should use the sensor range? wait for bug reports + logs
                isFolded = (angle ?: 180f) / sensorRange < 40 / 180f
                if (DebugFlags.DEBUG_ENABLED)
                    Log.v(TAG, "sensor changed: ${event.values?.toList()}")
            }
        }

        private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        private var sensor: Sensor? = null

        // Nobody needs the angle while the screen is off, and the sensor would use the battery all the time.
        private val screenReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = listen(intent.action == Intent.ACTION_SCREEN_ON)
        }

        /** The sensor tells its current angle right after registering, so folding with the screen off is not missed. */
        private fun listen(on: Boolean) {
            sensorManager.unregisterListener(sensorListener)
            if (on) sensor?.let { sensorManager.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_UI) }
        }

        init {
            // The sensor knows best. The string may be there without telling the state, and then never changes.
            val hinge = hingeSensor(sensorManager)
            val namedHinge = if (hinge == null) sensorManager.getSensorList(Sensor.TYPE_ALL).firstOrNull { it.name == "hinge_angle" } else null
            val featureString = getFeatureString(context)
            sensor = hinge ?: namedHinge
            if (namedHinge != null) sensorRange = namedHinge.maximumRange
            if (sensor != null) {
                val screen = IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) }
                ContextCompat.registerReceiver(context, screenReceiver, screen, ContextCompat.RECEIVER_NOT_EXPORTED)
                listen((context.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive)
            } else if (featureString != null) {
                context.contentResolver.registerContentObserver(displayFeaturesUri, false, featureStringObserver)
                isFolded = extractFoldedState(featureString)
            }
            Log.v(TAG, "using ${hinge?.name ?: namedHinge?.name ?: DISPLAY_FEATURES}, folded: $isFolded")
        }

        fun unregister(context: Context) {
            context.contentResolver.unregisterContentObserver(featureStringObserver)
            if (sensor != null) context.unregisterReceiver(screenReceiver)
            listen(false)
        }
    }
}
