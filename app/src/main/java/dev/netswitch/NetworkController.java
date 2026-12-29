package dev.netswitch;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Toast;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import rikka.shizuku.Shizuku;

/**
 * Clean one-tap 5G Preferred (green) / 4G Preferred (red) controller using Shizuku.
 * No 4636 hidden menus, no force-only modes, zero background RAM.
 */
public final class NetworkController {

    private static final String PREFS = "netswitch_prefs";
    private static final String KEY_SLOT = "sim_slot";
    private static final String KEY_IS_5G = "is_5g_preferred";

    // Standard TelephonyManager.NETWORK_TYPE_NR (20) bit index (type - 1 = 19)
    private static final long BIT_NR = 1L << 19;
    // Fallback mask if current mask cannot be read: GSM/WCDMA/LTE/LTE_CA common bits
    private static final long MASK_DEFAULT_4G_PREFERRED = 0b01000001011000011111L;

    private static final Pattern BINARY_PATTERN = Pattern.compile("([01]{5,32})");
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public enum Mode {
        FIVE_G_PREFERRED("5G", "5G Preferred", true),
        FOUR_G_PREFERRED("4G", "4G Preferred", false);

        public final String shortLabel;
        public final String label;
        public final boolean is5g;

        Mode(String shortLabel, String label, boolean is5g) {
            this.shortLabel = shortLabel;
            this.label = label;
            this.is5g = is5g;
        }
    }

    public interface Callback {
        void onResult(boolean ok, String message);
    }

    private NetworkController() {}

    public static int getSimSlot(Context context) {
        return prefs(context).getInt(KEY_SLOT, 0);
    }

    public static void setSimSlot(Context context, int slot) {
        prefs(context).edit().putInt(KEY_SLOT, slot == 1 ? 1 : 0).apply();
    }

    public static boolean is5gPreferred(Context context) {
        return prefs(context).getBoolean(KEY_IS_5G, true);
    }

    public static Mode getCurrentMode(Context context) {
        return is5gPreferred(context) ? Mode.FIVE_G_PREFERRED : Mode.FOUR_G_PREFERRED;
    }

    public static boolean isShizukuRunning() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isShizukuGranted() {
        try {
            return Shizuku.pingBinder()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void requestShizukuPermission(int requestCode) {
        try {
            if (Shizuku.pingBinder() && !Shizuku.isPreV11()) {
                Shizuku.requestPermission(requestCode);
            }
        } catch (Throwable ignored) {}
    }

    public static void openMobileNetworkSettings(Context context) {
        String[] actions = new String[]{
                Settings.ACTION_NETWORK_OPERATOR_SETTINGS,
                Settings.ACTION_DATA_ROAMING_SETTINGS,
                Settings.ACTION_WIRELESS_SETTINGS
        };

        for (String action : actions) {
            try {
                Intent intent = new Intent(action);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(intent);
                return;
            } catch (Exception ignored) {}
        }

        Toast.makeText(context, R.string.err_open_settings, Toast.LENGTH_SHORT).show();
    }

    /**
     * Toggles between 5G Preferred (green) and 4G Preferred (red) with one tap.
     */
    public static void toggle(Context context, Callback callback) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !isShizukuGranted()) {
            openMobileNetworkSettings(context);
            if (callback != null) {
                callback.onResult(false, context.getString(R.string.msg_shizuku_fallback));
            }
            return;
        }

        Mode target = is5gPreferred(context) ? Mode.FOUR_G_PREFERRED : Mode.FIVE_G_PREFERRED;
        applyMode(context, target, callback);
    }

    public static void applyMode(Context context, Mode mode, Callback callback) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            post(callback, false, context.getString(R.string.err_android_12_required));
            return;
        }
        if (!isShizukuGranted()) {
            post(callback, false, context.getString(R.string.err_shizuku_not_ready));
            return;
        }

        final Context appCtx = context.getApplicationContext();
        final int slot = getSimSlot(appCtx);

        Shizuku.UserServiceArgs args = new Shizuku.UserServiceArgs(
                new ComponentName(appCtx, ShellUserService.class))
                .daemon(false)
                .processNameSuffix("shell")
                .debuggable(BuildConfig.DEBUG)
                .version(BuildConfig.VERSION_CODE);

        final ServiceConnection[] connHolder = new ServiceConnection[1];
        connHolder[0] = new ServiceConnection() {
            @Override
            public void onServiceConnected(ComponentName name, IBinder binder) {
                new Thread(() -> {
                    boolean ok = false;
                    String msg;
                    IShellService service = IShellService.Stub.asInterface(binder);
                    try {
                        String getCmd = "cmd phone get-allowed-network-types-for-users -s " + slot;
                        String currentOut = service.exec(getCmd);
                        long baseMask = parseMask(currentOut);
                        long newMask = computeMask(baseMask, mode);
                        String bitString = Long.toBinaryString(newMask);

                        String setCmd = "cmd phone set-allowed-network-types-for-users -s "
                                + slot + " " + bitString;
                        String res = service.exec(setCmd);

                        if (res.contains("EXIT=") || res.startsWith("ERR:")) {
                            msg = res;
                        } else {
                            ok = true;
                            prefs(appCtx).edit().putBoolean(KEY_IS_5G, mode.is5g).apply();
                            NetWidgetProvider.refreshAll(appCtx);
                            msg = appCtx.getString(R.string.msg_switched, mode.label, slot + 1);
                        }
                    } catch (Throwable t) {
                        msg = String.valueOf(t.getMessage());
                    } finally {
                        try {
                            Shizuku.unbindUserService(args, connHolder[0], true);
                        } catch (Throwable ignored) {}
                    }
                    post(callback, ok, msg);
                }).start();
            }

            @Override
            public void onServiceDisconnected(ComponentName name) {
                // No-op: exits immediately after command completes.
            }
        };

        try {
            Shizuku.bindUserService(args, connHolder[0]);
        } catch (Throwable t) {
            post(callback, false, String.valueOf(t.getMessage()));
        }
    }

    private static long parseMask(String output) {
        if (output != null) {
            Matcher matcher = BINARY_PATTERN.matcher(output);
            if (matcher.find()) {
                try {
                    return Long.parseUnsignedLong(matcher.group(1), 2);
                } catch (NumberFormatException ignored) {}
            }
        }
        return MASK_DEFAULT_4G_PREFERRED | BIT_NR;
    }

    private static long computeMask(long current, Mode mode) {
        long safe = current == 0 ? MASK_DEFAULT_4G_PREFERRED : current;
        if (mode.is5g) {
            // Enable NR bit while keeping all carrier LTE/3G/2G auto bits
            return safe | BIT_NR;
        } else {
            // Clear NR bit while keeping all carrier LTE/3G/2G auto bits (no force!)
            long withoutNr = safe & ~BIT_NR;
            return withoutNr == 0 ? MASK_DEFAULT_4G_PREFERRED : withoutNr;
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static void post(Callback callback, boolean ok, String message) {
        if (callback == null) return;
        MAIN.post(() -> callback.onResult(ok, message));
    }
}
