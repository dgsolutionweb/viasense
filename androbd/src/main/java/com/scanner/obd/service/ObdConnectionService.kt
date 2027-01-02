package com.scanner.obd.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.fr3ts0n.ecu.gui.androbd.CommService
import com.fr3ts0n.ecu.gui.androbd.MainActivity
import com.fr3ts0n.ecu.gui.androbd.ObdCommFactory
import com.fr3ts0n.ecu.gui.androbd.R
import com.fr3ts0n.ecu.prot.obd.ElmProt
import com.scanner.obd.ui.CockpitActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.beans.PropertyChangeListener

data class ObdConnectionSnapshot(
    val isConnecting: Boolean = false,
    val isConnected: Boolean = false,
    val deviceName: String = "",
    val deviceAddress: String = "",
    val isBle: Boolean = false,
    val lastMessage: String = "",
)

class ObdConnectionService : Service() {
    private var commService: CommService? = null
    private var targetAddress: String = ""
    private var targetName: String = ""
    private var targetIsBle: Boolean = false
    private var targetSecure: Boolean = false
    private val link = LinkSupervisor()
    private var userRequestedStop = false

    private val mainHandler = Handler(Looper.getMainLooper())

    /** Receives the reports of a single link; they are dropped once that link is replaced or closed. */
    private inner class LinkHandler(private val linkId: Int) : Handler(Looper.getMainLooper()) {
        override fun handleMessage(msg: Message) {
            if (!link.isCurrent(linkId)) return
            when (msg.what) {
                MainActivity.MESSAGE_STATE_CHANGE -> {
                    when (msg.obj as? CommService.STATE) {
                        CommService.STATE.CONNECTING -> {
                            _snapshot.value = _snapshot.value.copy(
                                isConnecting = true,
                                isConnected = false,
                                deviceName = targetName,
                                deviceAddress = targetAddress,
                                isBle = targetIsBle,
                                lastMessage = "Conectando ao adaptador...",
                            )
                            updateNotification("Conectando a ${targetName.ifBlank { targetAddress }}...")
                        }

                        CommService.STATE.CONNECTED -> {
                            link.onConnected(linkId)
                            mainHandler.removeCallbacks(reconnectRunnable)
                            _snapshot.value = _snapshot.value.copy(
                                isConnecting = false,
                                isConnected = true,
                                deviceName = targetName,
                                deviceAddress = targetAddress,
                                isBle = targetIsBle,
                                lastMessage = "Conectado",
                            )
                            updateNotification("Conectado · ${targetName.ifBlank { "ELM327" }}")
                            ObdSession.onConnected(CommService.elm)
                        }

                        CommService.STATE.OFFLINE, CommService.STATE.NONE -> {
                            val retryDelayMs = link.onLost(linkId, persistent = keepTrying)
                            stopCurrentComm()
                            _snapshot.value = _snapshot.value.copy(
                                isConnecting = false,
                                isConnected = false,
                                lastMessage = "Conexão perdida",
                            )
                            updateNotification("OBD desconectado")
                            if (retryDelayMs != null) scheduleReconnect(retryDelayMs)
                        }

                        else -> Unit
                    }
                }

                MainActivity.MESSAGE_DEVICE_NAME -> {
                    val name = msg.data?.getString(MainActivity.DEVICE_NAME).orEmpty()
                    if (name.isNotBlank()) {
                        targetName = name
                        _snapshot.value = _snapshot.value.copy(deviceName = name)
                    }
                }

                MainActivity.MESSAGE_TOAST -> {
                    val text = msg.data?.getString(MainActivity.TOAST).orEmpty()
                    if (text.isNotBlank()) {
                        _snapshot.value = _snapshot.value.copy(lastMessage = text)
                    }
                }
            }
        }
    }

    private val elmStatusListener = PropertyChangeListener { event ->
        if (event.propertyName != ElmProt.PROP_STATUS) return@PropertyChangeListener
        val old = event.oldValue as? ElmProt.STAT
        val new = event.newValue as? ElmProt.STAT ?: return@PropertyChangeListener
        // CONNECTED fires before the adapter's prompt: give it time before sending the next request
        val delayMs = if (new == ElmProt.STAT.CONNECTED) 500L else 0L
        mainHandler.postDelayed({
            if (commService != null) ObdSession.onStatusChanged(CommService.elm, old, new)
        }, delayMs)
    }

    private val reconnectRunnable = Runnable {
        if (!userRequestedStop && targetAddress.isNotBlank()) {
            connectInternal(targetAddress, targetName, targetIsBle, targetSecure)
        }
    }

    override fun onCreate() {
        super.onCreate()
        isServiceRunning = true
        CommService.elm.addPropertyChangeListener(elmStatusListener)
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground("Viasense pronto")

        when (intent?.action) {
            ACTION_CONNECT -> {
                val address = intent.getStringExtra(EXTRA_ADDRESS).orEmpty()
                val name = intent.getStringExtra(EXTRA_NAME).orEmpty()
                val isBle = intent.getBooleanExtra(EXTRA_IS_BLE, false)
                val secure = intent.getBooleanExtra(EXTRA_SECURE, false)
                if (address.isNotBlank()) {
                    userRequestedStop = false
                    link.resetAttempts()
                    mainHandler.removeCallbacks(reconnectRunnable)
                    connectInternal(address, name, isBle, secure)
                }
            }

            ACTION_DISCONNECT -> {
                userRequestedStop = true
                mainHandler.removeCallbacks(reconnectRunnable)
                stopCurrentComm()
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }

            ACTION_STOP -> {
                userRequestedStop = true
                mainHandler.removeCallbacks(reconnectRunnable)
                stopCurrentComm()
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun connectInternal(address: String, name: String, isBle: Boolean, secure: Boolean) {
        stopCurrentComm()
        targetAddress = address
        targetName = name.ifBlank { address }
        targetIsBle = isBle
        targetSecure = secure

        val btManager = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter
        if (adapter == null || !adapter.isEnabled) {
            _snapshot.value = ObdConnectionSnapshot(
                lastMessage = "Bluetooth desligado neste dispositivo.",
            )
            updateNotification("Bluetooth desligado")
            return
        }

        val device = try {
            adapter.getRemoteDevice(address)
        } catch (e: Exception) {
            _snapshot.value = ObdConnectionSnapshot(
                lastMessage = "Endereço Bluetooth inválido: $address",
            )
            return
        }

        // Persist last adapter for one-tap reconnect
        getSharedPreferences(PREFS_OBD, Context.MODE_PRIVATE).edit()
            .putString(KEY_LAST_ADDRESS, address)
            .putString(KEY_LAST_NAME, targetName)
            .putBoolean(KEY_LAST_IS_BLE, isBle)
            .apply()

        val linkHandler = LinkHandler(link.open())
        val svc = if (isBle) {
            ObdCommFactory.createBle(this, linkHandler)
        } else {
            ObdCommFactory.createBluetooth(this, linkHandler)
        }
        commService = svc
        svc?.connect(device, secure)
    }

    private fun scheduleReconnect(delayMs: Long) {
        _snapshot.value = _snapshot.value.copy(
            lastMessage = "Reconectando em ${delayMs / 1000} s (tentativa ${link.attemptLabel})...",
        )
        mainHandler.removeCallbacks(reconnectRunnable)
        mainHandler.postDelayed(reconnectRunnable, delayMs)
    }

    private fun stopCurrentComm() {
        link.close()
        // Only when done for good: some adapters do not wake from sleep until unplugged
        if (userRequestedStop) {
            try {
                CommService.elm.goToSleep()
            } catch (_: Exception) {
            }
        }
        try {
            commService?.stop()
        } catch (_: Exception) {
        }
        commService = null
    }

    private fun startAsForeground(text: String) {
        val notification = buildNotification(text)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Exception) {
            // Fallback on devices where connectedDevice FGS requires active BT grant
            try {
                startForeground(NOTIFICATION_ID, notification)
            } catch (_: Exception) {
            }
        }
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = Intent(this, CockpitActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_scanner)
            .setContentTitle("Viasense")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Conexão com o carro",
                NotificationManager.IMPORTANCE_LOW,
            )
            nm.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        isServiceRunning = false
        CommService.elm.removePropertyChangeListener(elmStatusListener)
        mainHandler.removeCallbacks(reconnectRunnable)
        stopCurrentComm()
        _snapshot.value = ObdConnectionSnapshot(lastMessage = "Desconectado")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "scanner_obd_connection"
        private const val NOTIFICATION_ID = 4201
        private const val PREFS_OBD = "scanner_obd_adapter"
        const val KEY_LAST_ADDRESS = "last_address"
        const val KEY_LAST_NAME = "last_name"
        const val KEY_LAST_IS_BLE = "last_is_ble"

        const val ACTION_CONNECT = "com.scanner.obd.action.CONNECT"
        const val ACTION_DISCONNECT = "com.scanner.obd.action.DISCONNECT"
        const val ACTION_STOP = "com.scanner.obd.action.STOP"

        const val EXTRA_ADDRESS = "extra_address"
        const val EXTRA_NAME = "extra_name"
        const val EXTRA_IS_BLE = "extra_is_ble"
        const val EXTRA_SECURE = "extra_secure"

        private const val KEY_PAUSED = "auto_connect_paused"

        @Volatile
        private var isServiceRunning = false

        /** the app is on screen and wants car data: keep looking for the adapter */
        @Volatile
        var keepTrying = false

        private val _snapshot = MutableStateFlow(ObdConnectionSnapshot())
        val snapshot: StateFlow<ObdConnectionSnapshot> = _snapshot.asStateFlow()

        @JvmStatic
        fun isActive(): Boolean = isServiceRunning && (_snapshot.value.isConnected || _snapshot.value.isConnecting)

        /**
         * Connects to the last adapter when the app opens, unless the user disconnected it on
         * purpose. Says nothing when something is missing: nobody asked for it.
         */
        fun autoConnect(context: Context) {
            val saved = getLastSavedAdapter(context) ?: return
            if (isActive() || prefs(context).getBoolean(KEY_PAUSED, false)) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
            ) return
            val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
            if (adapter?.isEnabled != true) return
            connect(context, saved.first, saved.second, saved.third)
        }

        private fun prefs(context: Context) = context.getSharedPreferences(PREFS_OBD, Context.MODE_PRIVATE)

        fun connect(context: Context, address: String, name: String, isBle: Boolean, secure: Boolean = false) {
            prefs(context).edit().putBoolean(KEY_PAUSED, false).apply()
            val intent = Intent(context, ObdConnectionService::class.java).apply {
                action = ACTION_CONNECT
                putExtra(EXTRA_ADDRESS, address)
                putExtra(EXTRA_NAME, name)
                putExtra(EXTRA_IS_BLE, isBle)
                putExtra(EXTRA_SECURE, secure)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun disconnect(context: Context) {
            prefs(context).edit().putBoolean(KEY_PAUSED, true).apply()
            val intent = Intent(context, ObdConnectionService::class.java).apply {
                action = ACTION_DISCONNECT
            }
            context.startService(intent)
        }

        fun getLastSavedAdapter(context: Context): Triple<String, String, Boolean>? {
            val prefs = prefs(context)
            val addr = prefs.getString(KEY_LAST_ADDRESS, null) ?: return null
            val name = prefs.getString(KEY_LAST_NAME, addr) ?: addr
            val isBle = prefs.getBoolean(KEY_LAST_IS_BLE, false)
            return Triple(addr, name, isBle)
        }

        fun isConnectedOrDemo(): Boolean {
            return _snapshot.value.isConnected || ElmProt.runDemo
        }
    }
}
