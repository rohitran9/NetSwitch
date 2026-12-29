package dev.netswitch;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import rikka.shizuku.Shizuku;

/**
 * Clean single-screen UI showing active mode:
 * - Green: 5G Preferred
 * - Red: 4G Preferred
 */
public class MainActivity extends Activity {

    private static final int REQ_SHIZUKU = 1001;

    private LinearLayout cardMode;
    private TextView txtStatus;
    private TextView txtMode;
    private TextView txtModeBadge;
    private Button btnShizuku;
    private Button btnSim1;
    private Button btnSim2;

    private final Shizuku.OnRequestPermissionResultListener permissionListener =
            (requestCode, grantResult) -> {
                if (requestCode == REQ_SHIZUKU) {
                    updateUI();
                    if (grantResult == PackageManager.PERMISSION_GRANTED) {
                        Toast.makeText(this, R.string.status_shizuku_ready, Toast.LENGTH_SHORT).show();
                    }
                }
            };

    private final Shizuku.OnBinderReceivedListener binderListener = this::updateUI;
    private final Shizuku.OnBinderDeadListener binderDeadListener = this::updateUI;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        cardMode = findViewById(R.id.card_mode);
        txtStatus = findViewById(R.id.txt_status);
        txtMode = findViewById(R.id.txt_mode);
        txtModeBadge = findViewById(R.id.txt_mode_badge);
        btnShizuku = findViewById(R.id.btn_shizuku);
        btnSim1 = findViewById(R.id.btn_sim1);
        btnSim2 = findViewById(R.id.btn_sim2);

        cardMode.setOnClickListener(v -> toggleMode());

        btnSim1.setOnClickListener(v -> {
            NetworkController.setSimSlot(this, 0);
            updateSimButtons();
        });
        btnSim2.setOnClickListener(v -> {
            NetworkController.setSimSlot(this, 1);
            updateSimButtons();
        });

        btnShizuku.setOnClickListener(v -> {
            if (!NetworkController.isShizukuRunning()) {
                Toast.makeText(this, R.string.msg_start_shizuku, Toast.LENGTH_SHORT).show();
            } else if (!NetworkController.isShizukuGranted()) {
                NetworkController.requestShizukuPermission(REQ_SHIZUKU);
            }
        });

        findViewById(R.id.btn_5g_preferred).setOnClickListener(
                v -> switchMode(NetworkController.Mode.FIVE_G_PREFERRED));
        findViewById(R.id.btn_4g_preferred).setOnClickListener(
                v -> switchMode(NetworkController.Mode.FOUR_G_PREFERRED));
        findViewById(R.id.btn_mobile_settings).setOnClickListener(
                v -> NetworkController.openMobileNetworkSettings(this));

        Shizuku.addRequestPermissionResultListener(permissionListener);
        Shizuku.addBinderReceivedListener(binderListener);
        Shizuku.addBinderDeadListener(binderDeadListener);
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateSimButtons();
        updateUI();
    }

    @Override
    protected void onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permissionListener);
        Shizuku.removeBinderReceivedListener(binderListener);
        Shizuku.removeBinderDeadListener(binderDeadListener);
        super.onDestroy();
    }

    private void toggleMode() {
        NetworkController.toggle(this, (ok, message) -> {
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
            updateUI();
        });
    }

    private void switchMode(NetworkController.Mode mode) {
        if (!NetworkController.isShizukuGranted()) {
            NetworkController.openMobileNetworkSettings(this);
            Toast.makeText(this, R.string.msg_shizuku_fallback, Toast.LENGTH_SHORT).show();
            return;
        }
        NetworkController.applyMode(this, mode, (ok, message) -> {
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
            updateUI();
        });
    }

    private void updateSimButtons() {
        int slot = NetworkController.getSimSlot(this);
        btnSim1.setAlpha(slot == 0 ? 1.0f : 0.45f);
        btnSim2.setAlpha(slot == 1 ? 1.0f : 0.45f);
    }

    private void updateUI() {
        NetworkController.Mode mode = NetworkController.getCurrentMode(this);
        txtMode.setText(mode.label);
        txtModeBadge.setText(mode.shortLabel);
        cardMode.setBackgroundResource(mode.is5g ? R.drawable.bg_btn_5g : R.drawable.bg_btn_4g);

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            txtStatus.setText(R.string.status_shortcuts_only_old_android);
            btnShizuku.setVisibility(View.GONE);
        } else if (NetworkController.isShizukuGranted()) {
            txtStatus.setText(R.string.status_shizuku_ready);
            btnShizuku.setVisibility(View.GONE);
        } else if (NetworkController.isShizukuRunning()) {
            txtStatus.setText(R.string.status_shizuku_permission_needed);
            btnShizuku.setVisibility(View.VISIBLE);
            btnShizuku.setText(R.string.btn_grant_shizuku);
        } else {
            txtStatus.setText(R.string.status_shizuku_not_running);
            btnShizuku.setVisibility(View.VISIBLE);
            btnShizuku.setText(R.string.btn_check_shizuku);
        }
    }
}
