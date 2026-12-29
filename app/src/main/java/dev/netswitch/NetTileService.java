package dev.netswitch;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.Toast;

/**
 * Quick Settings Tile in notification shade for instant 4G/5G switching.
 */
public class NetTileService extends TileService {

    @Override
    public void onStartListening() {
        refreshTile();
    }

    @Override
    public void onClick() {
        super.onClick();
        if (NetworkController.isShizukuGranted()) {
            NetworkController.toggle4g5g(this, (ok, msg) -> {
                if (msg != null && !msg.isEmpty()) {
                    Toast.makeText(getApplicationContext(), msg, Toast.LENGTH_SHORT).show();
                }
                refreshTile();
            });
        } else {
            NetworkController.openRadioInfo(this);
        }
    }

    private void refreshTile() {
        Tile tile = getQsTile();
        if (tile == null) return;

        String label = NetworkController.getLastModeLabel(this);
        tile.setLabel(label);
        tile.setState(label.startsWith("5G") ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.updateTile();
    }
}
