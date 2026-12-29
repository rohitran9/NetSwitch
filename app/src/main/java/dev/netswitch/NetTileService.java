package dev.netswitch;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.Toast;

/**
 * Quick Settings Tile in notification shade:
 * Active = 5G Preferred, Inactive = 4G Preferred
 */
public class NetTileService extends TileService {

    @Override
    public void onStartListening() {
        refreshTile();
    }

    @Override
    public void onClick() {
        super.onClick();
        NetworkController.toggle(this, (ok, msg) -> {
            if (msg != null && !msg.isEmpty()) {
                Toast.makeText(getApplicationContext(), msg, Toast.LENGTH_SHORT).show();
            }
            refreshTile();
        });
    }

    private void refreshTile() {
        Tile tile = getQsTile();
        if (tile == null) return;

        NetworkController.Mode mode = NetworkController.getCurrentMode(this);
        tile.setLabel(mode.label);
        tile.setState(mode.is5g ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.updateTile();
    }
}
