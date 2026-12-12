package com.salati.app.smart

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.os.Build
import android.util.Log
import com.salati.app.SalatiApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Receives proximity alerts (home / mosque) and car Bluetooth connections. */
class SmartAdhkarReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val engine = (context.applicationContext as SalatiApp).container.smartAdhkar
        when (intent.action) {
            ACTION_PROXIMITY -> {
                val placeId = intent.getIntExtra(EXTRA_PLACE_ID, -1)
                if (placeId < 0 || !intent.hasExtra(LocationManager.KEY_PROXIMITY_ENTERING)) return
                val entering = intent.getBooleanExtra(LocationManager.KEY_PROXIMITY_ENTERING, false)
                launch { engine.onProximity(placeId, entering) }
            }
            BluetoothDevice.ACTION_ACL_CONNECTED -> {
                val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                } else {
                    @Suppress("DEPRECATION") intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                }
                val address = if (engine.hasBluetoothConnect()) runCatching { device?.address }.getOrNull() else null
                launch { engine.onBluetoothConnected(address) }
            }
        }
    }

    private fun launch(block: suspend () -> Unit) {
        val pending = goAsync()
        scope.launch {
            try {
                block()
            } catch (e: Exception) {
                Log.e("SmartAdhkarReceiver", "Failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_PROXIMITY = "com.salati.app.action.PROXIMITY"
        const val EXTRA_PLACE_ID = "place_id"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
