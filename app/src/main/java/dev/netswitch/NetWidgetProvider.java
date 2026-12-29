package dev.netswitch;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import android.widget.Toast;

/**
 * Clean 2x1 Home Screen Widget:
 * - Left: One-tap 4G/5G toggle (via Shizuku, or opens Radio Info if Shizuku isn't active)
 * - Right: Direct Radio Info (*#*#4636#*#*) shortcut
 */
public class NetWidgetProvider extends AppWidgetProvider {

    public static final String ACTION_TOGGLE = "dev.netswitch.ACTION_TOGGLE_NETWORK";
    public static final String ACTION_RADIO_INFO = "dev.netswitch.ACTION_OPEN_RADIO_INFO";

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        for (int id : appWidgetIds) {
            updateWidget(context, manager, id);
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        String action = intent.getAction();
        if (ACTION_TOGGLE.equals(action)) {
            NetworkController.toggle4g5g(context, (ok, msg) -> {
                if (msg != null && !msg.isEmpty()) {
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show();
                }
                refreshAll(context);
            });
        } else if (ACTION_RADIO_INFO.equals(action)) {
            NetworkController.openRadioInfo(context);
        }
    }

    public static void refreshAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, NetWidgetProvider.class));
        for (int id : ids) {
            updateWidget(context, manager, id);
        }
    }

    private static void updateWidget(Context context, AppWidgetManager manager, int appWidgetId) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_netswitch);

        String modeLabel = NetworkController.getLastModeLabel(context);
        views.setTextViewText(R.id.widget_mode_text, modeLabel);

        Intent toggleIntent = new Intent(context, NetWidgetProvider.class);
        toggleIntent.setAction(ACTION_TOGGLE);
        PendingIntent togglePending = PendingIntent.getBroadcast(
                context, 0, toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_btn_toggle, togglePending);

        Intent radioIntent = new Intent(context, NetWidgetProvider.class);
        radioIntent.setAction(ACTION_RADIO_INFO);
        PendingIntent radioPending = PendingIntent.getBroadcast(
                context, 1, radioIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_btn_radio, radioPending);

        manager.updateAppWidget(appWidgetId, views);
    }
}
