package com.fr3ts0n.ecu.gui.androbd;

import static java.util.logging.Level.SEVERE;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.os.Build;
import android.os.Handler;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;
import androidx.annotation.RequiresPermission;

import com.fr3ts0n.prot.ProtUtils;
import com.fr3ts0n.prot.TelegramListener;
import com.fr3ts0n.prot.TelegramWriter;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RequiresApi(api = Build.VERSION_CODES.JELLY_BEAN_MR2)
public class BleCommService
        extends CommService
        implements TelegramWriter, TelegramListener
{
    private static final int DEFAULT_WRITE_CHUNK = 20;

    private static final UUID LE_CCCD           = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    private static final UUID LE_CC254X_SERVICE = UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb");
    private static final UUID LE_CC254X_CHAR_RW = UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb");
    private static final UUID LE_CC254X_CHAR_W  = UUID.fromString("0000ffe2-0000-1000-8000-00805f9b34fb");

    private static final UUID LE_VLINK_SVC      = UUID.fromString("000018f0-0000-1000-8000-00805f9b34fb");
    private static final UUID LE_VLINK_RX       = UUID.fromString("00002af0-0000-1000-8000-00805f9b34fb");
    private static final UUID LE_VLINK_TX       = UUID.fromString("00002af1-0000-1000-8000-00805f9b34fb");

    private static final UUID LE_NEXAS          = UUID.fromString("0000fff0-0000-1000-8000-00805f9b34fb");
    private static final UUID LE_NEXAS_RX       = UUID.fromString("0000fff1-0000-1000-8000-00805f9b34fb");
    private static final UUID LE_NEXAS_TX       = UUID.fromString("0000fff2-0000-1000-8000-00805f9b34fb");

    private static final UUID LE_NRF_SERVICE    = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e");
    private static final UUID LE_NRF_CHAR_RW2   = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e");
    private static final UUID LE_NRF_CHAR_RW3   = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e");

    private static final UUID LE_MICROCHIP_SERVICE = UUID.fromString("49535343-FE7D-4AE5-8FA9-9FAFD205E455");
    private static final UUID LE_MICROCHIP_CHAR_RW = UUID.fromString("49535343-1E4D-4BD9-BA61-23C647249616");
    private static final UUID LE_MICROCHIP_CHAR_W  = UUID.fromString("49535343-8841-43F4-A8D4-ECBE34729BB3");

    private static final UUID LE_TIO_SERVICE    = UUID.fromString("0000FEFB-0000-1000-8000-00805F9B34FB");
    private static final UUID LE_TIO_CHAR_TX    = UUID.fromString("00000001-0000-1000-8000-008025000000");
    private static final UUID LE_TIO_CHAR_RX    = UUID.fromString("00000002-0000-1000-8000-008025000000");

    /* Table of UUIDs for each service and corresponding RX/TX characteristics */
    private static final Map<UUID, UUID[]> serialUUIDs = Map.of(
            LE_NRF_SERVICE, new UUID[]{LE_NRF_CHAR_RW3, LE_NRF_CHAR_RW2},
            LE_NEXAS, new UUID[]{LE_NEXAS_RX, LE_NEXAS_TX},
            LE_VLINK_SVC, new UUID[]{LE_VLINK_RX, LE_VLINK_TX},
            LE_MICROCHIP_SERVICE, new UUID[]{LE_MICROCHIP_CHAR_RW, LE_MICROCHIP_CHAR_W},
            LE_CC254X_SERVICE, new UUID[]{LE_CC254X_CHAR_RW, LE_CC254X_CHAR_RW},
            LE_TIO_SERVICE, new UUID[]{LE_TIO_CHAR_RX, LE_TIO_CHAR_TX}
    );

    private final Deque<byte[]> writeQueue = new ArrayDeque<>();
    private boolean writeInFlight = false;
    private boolean connectedNotified = false;
    private int txWriteType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT;
    private int negotiatedChunkSize = DEFAULT_WRITE_CHUNK;

    private BluetoothDevice mDevice;
    private BluetoothGatt gatt;
    private BluetoothGattCharacteristic rxCharacteristic;
    private BluetoothGattCharacteristic txCharacteristic;

    private final StringBuilder message = new StringBuilder();

    public BleCommService(Context context, Handler handler) {
        super(context, handler);
        elm.addTelegramWriter(this);
    }

    @Override
    protected void start() {
    }

    @Override
    @SuppressLint("MissingPermission")
    public synchronized void stop() {
        elm.removeTelegramWriter(this);
        writeQueue.clear();
        writeInFlight = false;
        connectedNotified = false;
        BluetoothGatt currentGatt = gatt;
        gatt = null;
        rxCharacteristic = null;
        txCharacteristic = null;
        if (currentGatt != null) {
            try {
                currentGatt.disconnect();
            } catch (Exception e) {
                log.fine("BLE disconnect ignored: " + e.getMessage());
            }
            try {
                currentGatt.close();
            } catch (Exception e) {
                log.fine("BLE close ignored: " + e.getMessage());
            }
        }
        setState(STATE.OFFLINE);
    }

    @Override
    @SuppressLint("MissingPermission")
    public synchronized void write(byte[] out) {
        if (gatt == null || txCharacteristic == null || out == null || out.length == 0) {
            return;
        }
        int chunkSize = Math.max(DEFAULT_WRITE_CHUNK, negotiatedChunkSize);
        int offset = 0;
        while (offset < out.length) {
            int end = Math.min(out.length, offset + chunkSize);
            writeQueue.addLast(Arrays.copyOfRange(out, offset, end));
            offset = end;
        }
        drainWriteQueue();
    }

    @SuppressLint("MissingPermission")
    private synchronized void drainWriteQueue() {
        if (writeInFlight || gatt == null || txCharacteristic == null || writeQueue.isEmpty()) {
            return;
        }
        byte[] next = writeQueue.peekFirst();
        if (next == null) {
            return;
        }
        writeInFlight = true;
        boolean started;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            int status = gatt.writeCharacteristic(txCharacteristic, next, txWriteType);
            started = (status == android.bluetooth.BluetoothStatusCodes.SUCCESS);
        } else {
            txCharacteristic.setWriteType(txWriteType);
            txCharacteristic.setValue(next);
            started = gatt.writeCharacteristic(txCharacteristic);
        }
        if (started) {
            writeQueue.pollFirst();
        } else {
            writeInFlight = false;
            log.warning("BLE writeCharacteristic failed to start");
        }
    }

    @Override
    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    public int writeTelegram(char[] buffer) {
        log.finer("TX: " + ProtUtils.hexDumpBuffer(buffer));
        String tgm = String.valueOf(buffer) + "\r";
        write(tgm.getBytes(StandardCharsets.US_ASCII));
        return buffer.length;
    }

    @Override
    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    public int writeTelegram(char[] buffer, int type, Object id) {
        return writeTelegram(buffer);
    }

    @Override
    public int handleTelegram(char[] data) {
        int result = 0;
        if (data == null || data.length == 0) return 0;

        log.finer("RX: " + ProtUtils.hexDumpBuffer(data));

        for (char chr : data) {
            switch (chr) {
                case ' ':
                    break;

                case '>':
                    message.append(chr);
                    // fall through to dispatch complete ELM prompt frame
                case '\n':
                case '\r':
                    try {
                        if (message.length() > 0) {
                            result = elm.handleTelegram(message.toString().toCharArray());
                        }
                    } catch (Exception ex) {
                        log.log(SEVERE, "handleTelegram", ex);
                    }
                    message.setLength(0);
                    break;

                default:
                    message.append(chr);
            }
        }
        return result;
    }

    @Override
    @SuppressLint("MissingPermission")
    public void connect(Object device, boolean secure) {
        mDevice = (BluetoothDevice) device;
        String safeName = mDevice.getName() != null ? mDevice.getName() : mDevice.getAddress();
        log.info("BLE connect to " + mDevice.getAddress() + " (" + safeName + ")");
        connectedNotified = false;
        synchronized (this) {
            writeQueue.clear();
            writeInFlight = false;
        }
        setState(STATE.CONNECTING);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            gatt = mDevice.connectGatt(mContext, false, bluetoothGattCallback, BluetoothDevice.TRANSPORT_LE);
        } else {
            gatt = mDevice.connectGatt(mContext, false, bluetoothGattCallback);
        }
    }

    @SuppressLint("MissingPermission")
    private void notifyConnectedIfReady() {
        if (connectedNotified || rxCharacteristic == null || txCharacteristic == null) {
            return;
        }
        connectedNotified = true;
        String name = (mDevice != null && mDevice.getName() != null)
                ? mDevice.getName()
                : (mDevice != null ? mDevice.getAddress() : "ELM327 BLE");
        connectionEstablished(name);
    }

    private void pickWriteType(BluetoothGattCharacteristic tx) {
        int props = tx.getProperties();
        if ((props & BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
            txWriteType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE;
        } else {
            txWriteType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT;
        }
    }

    private final BluetoothGattCallback bluetoothGattCallback = new BluetoothGattCallback() {

        @SuppressLint("MissingPermission")
        @Override
        public void onConnectionStateChange(BluetoothGatt gatt, int status, int newState) {
            log.fine(String.format("onConnectionStateChange: %s, %s", status, newState));
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                setState(STATE.CONNECTING);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    if (!gatt.requestMtu(185)) {
                        gatt.discoverServices();
                    }
                } else {
                    gatt.discoverServices();
                }
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                connectedNotified = false;
                try {
                    gatt.close();
                } catch (Exception ignored) {
                }
                if (BleCommService.this.gatt == gatt) {
                    BleCommService.this.gatt = null;
                }
                elm.removeTelegramWriter(BleCommService.this);
                connectionLost();
            }
        }

        @SuppressLint("MissingPermission")
        @Override
        public void onMtuChanged(BluetoothGatt gatt, int mtu, int status) {
            if (status == BluetoothGatt.GATT_SUCCESS && mtu > 23) {
                negotiatedChunkSize = Math.max(DEFAULT_WRITE_CHUNK, mtu - 3);
                log.info("BLE MTU negotiated: " + mtu + " (chunk=" + negotiatedChunkSize + ")");
            }
            gatt.discoverServices();
        }

        @SuppressLint("DefaultLocale,MissingPermission")
        @Override
        public void onServicesDiscovered(BluetoothGatt gatt, int status) {
            log.fine(String.format("onServicesDiscovered: %d", status));
            if (status != BluetoothGatt.GATT_SUCCESS) {
                connectionFailed();
                return;
            }

            rxCharacteristic = null;
            txCharacteristic = null;
            List<BluetoothGattService> services = gatt.getServices();

            for (BluetoothGattService service : services) {
                UUID svcUuid = service.getUuid();
                log.fine("GATT SVC:" + svcUuid);
                UUID[] serCharUUIDs = serialUUIDs.get(svcUuid);
                if (serCharUUIDs == null) {
                    continue;
                }

                BluetoothGattCharacteristic rx = null;
                BluetoothGattCharacteristic tx = null;
                BluetoothGattCharacteristic ffe2Fallback = null;

                for (BluetoothGattCharacteristic ch : service.getCharacteristics()) {
                    UUID chUuid = ch.getUuid();
                    log.fine("GATT CH:" + chUuid);
                    if (chUuid.equals(serCharUUIDs[0])) {
                        rx = ch;
                    }
                    if (chUuid.equals(serCharUUIDs[1])) {
                        tx = ch;
                    }
                    if (svcUuid.equals(LE_CC254X_SERVICE) && chUuid.equals(LE_CC254X_CHAR_W)) {
                        ffe2Fallback = ch;
                    }
                }

                // Some CC254x clones expose FFE1 (notify/read) and FFE2 (write) separately
                if (rx != null && ffe2Fallback != null) {
                    int ffe2Props = ffe2Fallback.getProperties();
                    if ((ffe2Props & (BluetoothGattCharacteristic.PROPERTY_WRITE
                            | BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0) {
                        tx = ffe2Fallback;
                    }
                }

                if (rx != null && tx != null) {
                    rxCharacteristic = rx;
                    txCharacteristic = tx;
                    pickWriteType(tx);
                    log.info("GATT RX:" + rx.getUuid() + " TX:" + tx.getUuid() + " writeType:" + txWriteType);

                    gatt.setCharacteristicNotification(rx, true);
                    BluetoothGattDescriptor desc = rx.getDescriptor(LE_CCCD);
                    if (desc != null) {
                        boolean isIndicate = (rx.getProperties() & BluetoothGattCharacteristic.PROPERTY_NOTIFY) == 0
                                && (rx.getProperties() & BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0;
                        byte[] value = isIndicate
                                ? BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                                : BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE;
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            int res = gatt.writeDescriptor(desc, value);
                            if (res != android.bluetooth.BluetoothStatusCodes.SUCCESS) {
                                notifyConnectedIfReady();
                            }
                        } else {
                            desc.setValue(value);
                            if (!gatt.writeDescriptor(desc)) {
                                notifyConnectedIfReady();
                            }
                        }
                    } else {
                        notifyConnectedIfReady();
                    }
                    return;
                }
            }
            connectionFailed();
        }

        @Override
        public void onDescriptorWrite(BluetoothGatt gatt, BluetoothGattDescriptor descriptor, int status) {
            log.fine("onDescriptorWrite: " + descriptor.getUuid() + " status=" + status);
            if (LE_CCCD.equals(descriptor.getUuid())) {
                notifyConnectedIfReady();
            }
        }

        @Override
        public void onCharacteristicWrite(BluetoothGatt gatt, BluetoothGattCharacteristic characteristic, int status) {
            synchronized (BleCommService.this) {
                writeInFlight = false;
                drainWriteQueue();
            }
        }

        @Override
        public void onCharacteristicChanged(@NonNull BluetoothGatt gatt,
                                            @NonNull BluetoothGattCharacteristic characteristic,
                                            @NonNull byte[] value) {
            handleTelegram(new String(value, StandardCharsets.US_ASCII).toCharArray());
        }

        @SuppressWarnings("deprecation")
        @Override
        public void onCharacteristicChanged(BluetoothGatt gatt, BluetoothGattCharacteristic characteristic) {
            byte[] newValue = characteristic.getValue();
            if (newValue != null) {
                handleTelegram(new String(newValue, StandardCharsets.US_ASCII).toCharArray());
            }
        }
    };
}
