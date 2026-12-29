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
 * Core controller:
 * - Direct shortcuts (zero permissions, works on all Android 8+ phones)
 * - Optional one-tap 4G/5G switching via Shizuku on Android 12+ (API 31+)
 */
public final class NetworkController {

    private static final String PREFS = "netswitch_prefs";
    private static final String KEY_SLOT = "sim_slot";
    private static final String KEY_LAST_MODE = "last_mode";

    // Standard TelephonyManager.NETWORK_TYPE_* bit indices (type - 1)
    private static final long BIT_LTE = 1L << 12;     // NETWORK_TYPE_LTE (13)
    private static final long BIT_LTE_CA = 1L << 18;  // NETWORK_TYPE_LTE_CA (19)
    private static final long BIT_NR = 1L << 19;      // NETWORK_TYPE_NR (20)

    private static final long MASK_LTE_ONLY = BIT_LTE | BIT_LTE_CA;
    private static final long MASK_NR_ONLY = BIT_NR;
    // Fallback mask if current mask cannot be read: GSM/WCDMA/LTE/LTE_CA/NR common bits
    private static final long MASK_DEFAULT_4G_AUTO = 0b01000001011000011111L;

    private static final Pattern BINARY_PATTERN = Pattern.compile("([01]{5,32})");
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public enum Mode {
        FIVE_G_AUTO("5G"),
        FOUR_G_AUTO("4G"),
        FIVE_G_ONLY("5G Only"),
        FOUR_G_ONLY("4G Only");

        public final String label;

        Mode(String label) {
            this.label = label;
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

    public static String getLastModeLabel(Context context) {
        return prefs(context).getString(KEY_LAST_MODE, "4G / 5G");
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

    /**
     * Opens Android's hidden Radio Info (*#*#4636#*#*) screen where you can pick NR/LTE modes.
     */
    public static void openRadioInfo(Context context) {
        ComponentName[] candidates = new ComponentName[]{
                new ComponentName("com.android.phone", "com.android.phone.settings.RadioInfo"),
                new ComponentName("com.android.settings", "com.android.settings.RadioInfo"),
                new ComponentName("com.android.settings", "com.android.settings.TestingSettings")
        };

        for (ComponentName component : candidates) {
            try {
                Intent intent = new Intent(Intent.ACTION_MAIN);
                intent.setComponent(component);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(intent);
                return;
            } catch (Exception ignored) {}
        }

        // Graceful fallback if OEM disabled Radio Info activity
        openMobileNetworkSettings(context);
    }

    /**
     * Opens Mobile Network / SIM settings screen.
     */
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
     * Toggles between 5G Auto and 4G Auto via Shizuku.
     * If Shizuku is not ready, opens Radio Info shortcut instead.
     */
    public static void toggle4g5g(Context context, Callback callback) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !isShizukuGranted()) {
            openRadioInfo(context);
            if (callback != null) {
                callback.onResult(false, context.getString(R.string.msg_shizuku_fallback));
            }
            return;
        }

        String current = getLastModeLabel(context);
        Mode target = current.startsWith("4G") ? Mode.FIVE_G_AUTO : Mode.FOUR_G_AUTO;
        applyMode(context, target, callback);
    }

    /**
     * Applies a specific 4G/5G network mode via Shizuku's ephemeral UserService.
     */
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
                            prefs(appCtx).edit().putString(KEY_LAST_MODE, mode.label).apply();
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
                // No-op: service unbinds immediately after command finishes.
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
        return MASK_DEFAULT_4G_AUTO | BIT_NR;
    }

    private static long computeMask(long current, Mode mode) {
        switch (mode) {
            case FIVE_G_AUTO:
                return (current == 0 ? MASK_DEFAULT_4G_AUTO : current) | BIT_NR;
            case FOUR_G_AUTO:
                long withoutNr = (current == 0 ? MASK_DEFAULT_4G_AUTO : current) & ~BIT_NR;
                return withoutNr == 0 ? MASK_DEFAULT_4G_AUTO : withoutNr;
            case FIVE_G_ONLY:
                return MASK_NR_ONLY;
            case FOUR_G_ONLY:
                return MASK_LTE_ONLY;
            default:
                return current | BIT_NR;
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
