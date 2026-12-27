package com.scanner.obd.service

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.scanner.obd.ui.CockpitActivity

/**
 * Optional receiver that opens Scanner OBD automatically when the user connects
 * to the configured car stereo or ELM327 Bluetooth device.
 */
class CarBluetoothReceiver : BroadcastReceiver() {
    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BluetoothDevice.ACTION_ACL_CONNECTED) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_AUTO_LAUNCH, false)) return

        val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
        val address = device?.address ?: return
        val savedAddr = prefs.getString(KEY_TRIGGER_ADDRESS, null)
            ?: ObdConnectionService.getLastSavedAdapter(context)?.first
            ?: return

        if (address.equals(savedAddr, ignoreCase = true)) {
            val launch = Intent(context, CockpitActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            try {
                context.startActivity(launch)
            } catch (_: Exception) {
                // On Android 10+ background activity launch restrictions may apply; safe ignore
            }
        }
    }

    companion object {
        const val PREFS_NAME = "scanner_obd_cockpit"
        const val KEY_AUTO_LAUNCH = "auto_launch_bt"
        const val KEY_TRIGGER_ADDRESS = "auto_launch_bt_address"
    }
}
