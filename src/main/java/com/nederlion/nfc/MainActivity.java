package com.nederlion.nfc;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.nfc.NfcAdapter;
import android.nfc.cardemulation.CardEmulation;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final String TEST_PAGE = "https://probelab.netlify.app/nfc.html";
    private static final int GOLD = Color.rgb(224, 165, 46);
    private static final int BACKGROUND = Color.rgb(17, 18, 22);

    private TextView status;
    private NfcAdapter adapter;

    private static final int GREEN = Color.rgb(111, 220, 160);
    private static final int ASK_PERMISSION = 1, ASK_VISIBLE = 2, VISIBLE_SECONDS = 180;
    private TextView blueStatus;
    private boolean blueOn;
    // The iPhone connects or pairs: Android reports it here, also while the pairing question is on the screen
    private final BroadcastReceiver blueEvents = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            if (!blueOn || device == null || !mayBePhone(device)) return;
            if (BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(intent.getAction())
                    && intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, 0) != BluetoothDevice.BOND_BONDED) return;
            bluePass(device);
        }
    };

    @Override
    public void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        adapter = NfcAdapter.getDefaultAdapter(this);

        // The Probe Lab logo stands at the top; the controls are on a panel at the bottom
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BACKGROUND);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(0, dp(48), 0, 0);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.lion);
        logo.setAdjustViewBounds(true);
        logo.setContentDescription("Probe Lab");
        head.addView(logo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("NFC & Bluetooth Tester");
        title.setTextSize(26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(GOLD);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(8), 0, 0);
        head.addView(title);
        root.addView(head, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20), dp(16), dp(20), dp(56));
        panel.setBackgroundColor(Color.argb(235, 28, 31, 39));
        root.addView(panel, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        status = new TextView(this);
        status.setText("Stopped");
        status.setTextSize(20);
        status.setTypeface(Typeface.DEFAULT_BOLD);
        status.setTextColor(Color.WHITE);
        panel.addView(status);

        panel.addView(button("Start NFC", GOLD, v -> startTag()));
        panel.addView(button("Stop NFC", Color.rgb(179, 38, 30), v -> stopTag()));
        blueStatus = new TextView(this);
        blueStatus.setText("Bluetooth test: stopped");
        blueStatus.setTextSize(17);
        blueStatus.setTypeface(Typeface.DEFAULT_BOLD);
        blueStatus.setTextColor(Color.WHITE);
        blueStatus.setPadding(0, dp(14), 0, 0);
        panel.addView(blueStatus);
        panel.addView(button("Start Bluetooth test", GOLD, v -> startBlue()));
        setContentView(root);

        IntentFilter events = new IntentFilter(BluetoothDevice.ACTION_ACL_CONNECTED);
        events.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(blueEvents, events, Context.RECEIVER_EXPORTED);
        else registerReceiver(blueEvents, events);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private Button button(String text, int color, View.OnClickListener action) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(18);
        b.setAllCaps(false);
        b.setTextColor(color == GOLD ? Color.rgb(27, 17, 0) : Color.WHITE);
        b.setBackgroundTintList(ColorStateList.valueOf(color));
        b.setOnClickListener(action);
        return b;
    }

    private void startTag() {
        if (adapter == null || !getPackageManager().hasSystemFeature("android.hardware.nfc.hce")) {
            status.setText("This phone cannot act as an NFC tag");
            return;
        }
        if (!adapter.isEnabled()) {
            status.setText("Enable NFC first");
            startActivity(new Intent(Settings.ACTION_NFC_SETTINGS));
            return;
        }
        getSharedPreferences("tag", 0).edit().putString("url", TEST_PAGE).putBoolean("active", true).apply();
        CardEmulation.getInstance(adapter).setPreferredService(this, new ComponentName(this, TagService.class));
        status.setText("Ready: hold iPhone near Samsung");
    }

    private void stopTag() {
        getSharedPreferences("tag", 0).edit().putBoolean("active", false).apply();
        if (adapter != null && adapter.isEnabled()) CardEmulation.getInstance(adapter).unsetPreferredService(this);
        status.setText("Stopped");
    }

    private BluetoothAdapter blue() {
        BluetoothManager manager = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
        return manager == null ? null : manager.getAdapter();
    }

    private boolean blueAllowed() {
        return Build.VERSION.SDK_INT < 31
                || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED;
    }

    private void blueSay(String text, int color) {
        blueStatus.setText(text);
        blueStatus.setTextColor(color);
    }

    private void startBlue() {
        blueOn = false;
        if (blue() == null) {
            blueSay("This phone has no Bluetooth", Color.WHITE);
            return;
        }
        if (!blueAllowed()) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE}, ASK_PERMISSION);
            return;
        }
        // Android asks the user itself; it also switches Bluetooth on
        startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, VISIBLE_SECONDS), ASK_VISIBLE);
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] names, int[] answers) {
        super.onRequestPermissionsResult(request, names, answers);
        if (request != ASK_PERMISSION) return;
        if (blueAllowed()) startBlue();
        else blueSay("Allow Nearby devices for this app, then press Start again", Color.WHITE);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != ASK_VISIBLE) return;
        if (result == RESULT_CANCELED) {
            blueSay("Bluetooth test: not allowed. Press Start again and choose Allow", Color.WHITE);
            return;
        }
        blueOn = true;
        String name = null;
        try {
            name = blue().getName();
        } catch (SecurityException e) {
            // the name is only shown as help
        }
        blueSay("Waiting for the iPhone. On the iPhone open Settings > Bluetooth and tap "
                + (name == null ? "the name of this phone" : "\"" + name + "\""), Color.WHITE);
    }

    /** A headset, watch or keyboard that connects by itself must not count as the iPhone. */
    private boolean mayBePhone(BluetoothDevice device) {
        try {
            BluetoothClass kind = device.getBluetoothClass();
            if (kind == null) return true;
            int major = kind.getMajorDeviceClass();
            return major == BluetoothClass.Device.Major.PHONE || major == BluetoothClass.Device.Major.UNCATEGORIZED
                    || major == BluetoothClass.Device.Major.MISC;
        } catch (SecurityException e) {
            return false;
        }
    }

    private void bluePass(BluetoothDevice device) {
        blueOn = false;
        String name = null;
        try {
            name = device.getName();
        } catch (SecurityException e) {
            // the name is only shown as help
        }
        blueSay("PASS - Bluetooth works. Connected: " + (name == null ? "iPhone" : name)
                + "\nOn the iPhone tap (i) > Forget This Device", GREEN);
    }

    @Override
    protected void onDestroy() {
        unregisterReceiver(blueEvents);
        super.onDestroy();
    }

    @Override
    protected void onPause() {
        stopTag();
        super.onPause();
    }
}
