package com.pova.ui.components

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.pova.ui.theme.Effects

private const val LITTLE_MEMORY = 3_400_000_000L

/** Whether drawing live glass would make this phone stutter. Phones sold with 3 GB report a little less than that. */
fun isWeakPhone(lowRam: Boolean, totalMemory: Long): Boolean = lowRam || totalMemory in 1 until LITTLE_MEMORY

fun isWeakPhone(context: Context): Boolean {
    val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
    val memory = ActivityManager.MemoryInfo().also { manager.getMemoryInfo(it) }
    return isWeakPhone(manager.isLowRamDevice, memory.totalMem)
}

fun wantsLightEffects(choice: Effects, weakPhone: Boolean, savingBattery: Boolean, hot: Boolean = false): Boolean = when (choice) {
    Effects.AUTOMATIC -> weakPhone || savingBattery || hot
    Effects.FULL -> false
    Effects.LIGHT -> true
}

/** Follows the choice in Appearance, the phone's memory, its heat, and battery saver as it is switched on and off. */
@Composable
fun rememberLightEffects(choice: Effects): Boolean {
    val context = LocalContext.current.applicationContext
    val power = remember { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }
    val weak = remember { isWeakPhone(context) }
    var saving by remember { mutableStateOf(power?.isPowerSaveMode == true) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(from: Context, intent: Intent) { saving = power?.isPowerSaveMode == true }
        }
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }
    var hot by remember { mutableStateOf(false) }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) DisposableEffect(power) {
        // Goes light when the phone gets hot, and back only once it is cool, so that it does not switch to and fro.
        val listener = PowerManager.OnThermalStatusChangedListener { status ->
            if (status >= PowerManager.THERMAL_STATUS_MODERATE) hot = true else if (status == PowerManager.THERMAL_STATUS_NONE) hot = false
        }
        // Phones that cannot tell their heat answer with an exception.
        val told = runCatching { power?.addThermalStatusListener(context.mainExecutor, listener) }.isSuccess
        onDispose { if (told) runCatching { power?.removeThermalStatusListener(listener) } }
    }
    return wantsLightEffects(choice, weak, saving, hot)
}
