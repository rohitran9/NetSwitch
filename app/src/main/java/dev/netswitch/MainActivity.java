package dev.netswitch;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import rikka.shizuku.Shizuku;

/**
 * Minimal single-screen Activity focused solely on 4G/5G switching & shortcuts.
 * Zero background work, zero ads, clean native Day/Night UI.
 */
public class MainActivity extends Activity {

    private static final int REQ_SHIZUKU = 1001;

    private TextView txtStatus;
    private TextView txtMode;
    private Button btnShizuku;
    private Button btnSim1;
    private Button btnSim2;

    private final Shizuku.OnRequestPermissionResultListener permissionListener =
            (requestCode, grantResult) -> {
                if (requestCode == REQ_SHIZUKU) {
                    updateStatus();
                    if (grantResult == PackageManager.PERMISSION_GRANTED) {
                        Toast.makeText(this, R.string.status_shizuku_ready, Toast.LENGTH_SHORT).show();
                    }
                }
            };

    private final Shizuku.OnBinderReceivedListener binderListener = this::updateStatus;
    private final Shizuku.OnBinderDeadListener binderDeadListener = this::updateStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        txtStatus = findViewById(R.id.txt_status);
        txtMode = findViewById(R.id.txt_mode);
        btnShizuku = findViewById(R.id.btn_shizuku);
        btnSim1 = findViewById(R.id.btn_sim1);
        btnSim2 = findViewById(R.id.btn_sim2);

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

        findViewById(R.id.btn_5g_auto).setOnClickListener(v -> switchMode(NetworkController.Mode.FIVE_G_AUTO));
        findViewById(R.id.btn_4g_auto).setOnClickListener(v -> switchMode(NetworkController.Mode.FOUR_G_AUTO));
        findViewById(R.id.btn_5g_only).setOnClickListener(v -> switchMode(NetworkController.Mode.FIVE_G_ONLY));
        findViewById(R.id.btn_4g_only).setOnClickListener(v -> switchMode(NetworkController.Mode.FOUR_G_ONLY));

        findViewById(R.id.btn_radio_info).setOnClickListener(v -> NetworkController.openRadioInfo(this));
        findViewById(R.id.btn_mobile_settings).setOnClickListener(v -> NetworkController.openMobileNetworkSettings(this));

        Shizuku.addRequestPermissionResultListener(permissionListener);
        Shizuku.addBinderReceivedListener(binderListener);
        Shizuku.addBinderDeadListener(binderDeadListener);
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateSimButtons();
        updateStatus();
    }

    @Override
    protected void onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permissionListener);
        Shizuku.removeBinderReceivedListener(binderListener);
        Shizuku.removeBinderDeadListener(binderDeadListener);
        super.onDestroy();
    }

    private void switchMode(NetworkController.Mode mode) {
        if (!NetworkController.isShizukuGranted()) {
            NetworkController.openRadioInfo(this);
            Toast.makeText(this, R.string.msg_shizuku_fallback, Toast.LENGTH_SHORT).show();
            return;
        }
        NetworkController.applyMode(this, mode, (ok, message) -> {
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
            updateStatus();
        });
    }

    private void updateSimButtons() {
        int slot = NetworkController.getSimSlot(this);
        btnSim1.setAlpha(slot == 0 ? 1.0f : 0.45f);
        btnSim2.setAlpha(slot == 1 ? 1.0f : 0.45f);
    }

    private void updateStatus() {
        txtMode.setText(NetworkController.getLastModeLabel(this));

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
