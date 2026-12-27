package com.fr3ts0n.ecu.gui.androbd;

import android.content.Context;
import android.os.Build;
import android.os.Handler;

/**
 * Public factory exposing package-private CommService implementations to the Cockpit UI service layer.
 */
public final class ObdCommFactory {
    private ObdCommFactory() {}

    public static CommService createBluetooth(Context context, Handler handler) {
        return new BtCommService(context, handler);
    }

    public static CommService createBle(Context context, Handler handler) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2) {
            return new BleCommService(context, handler);
        }
        return null;
    }

    public static CommService.STATE getState(CommService service) {
        return service != null ? service.getState() : CommService.STATE.OFFLINE;
    }
}
