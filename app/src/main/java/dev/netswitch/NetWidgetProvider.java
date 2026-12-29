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
 * Clean single-pill Home Screen Widget:
 * - GREEN when 5G Preferred is active
 * - RED when 4G Preferred is active
 * - One tap toggles 5G Preferred <-> 4G Preferred
 */
public class NetWidgetProvider extends AppWidgetProvider {

    public static final String ACTION_TOGGLE = "dev.netswitch.ACTION_TOGGLE_NETWORK";

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        for (int id : appWidgetIds) {
            updateWidget(context, manager, id);
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (ACTION_TOGGLE.equals(intent.getAction())) {
            NetworkController.toggle(context, (ok, msg) -> {
                if (msg != null && !msg.isEmpty()) {
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show();
                }
                refreshAll(context);
            });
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

        NetworkController.Mode mode = NetworkController.getCurrentMode(context);
        views.setTextViewText(R.id.widget_mode_text, mode.shortLabel);
        views.setInt(R.id.widget_root, "setBackgroundResource",
                mode.is5g ? R.drawable.bg_widget_5g : R.drawable.bg_widget_4g);

        Intent toggleIntent = new Intent(context, NetWidgetProvider.class);
        toggleIntent.setAction(ACTION_TOGGLE);
        PendingIntent togglePending = PendingIntent.getBroadcast(
                context, 0, toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_root, togglePending);

        manager.updateAppWidget(appWidgetId, views);
    }
}
