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
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.graphics.Color;
import android.graphics.Typeface;
import android.nfc.NfcAdapter;
import android.nfc.cardemulation.CardEmulation;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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

import java.util.HashSet;
import java.util.Set;

public class MainActivity extends Activity {
    private static final String TEST_PAGE = "https://probelab.netlify.app/nfc.html";
    private static final int GOLD = Color.rgb(224, 165, 46);
    private static final int BACKGROUND = Color.rgb(17, 18, 22);

    private TextView status;
    private NfcAdapter adapter;

    private static final int GREEN = Color.rgb(111, 220, 160);
    private static final int ASK_PERMISSION = 1, ASK_VISIBLE = 2, VISIBLE_SECONDS = 180;
    private TextView blueStatus;
    private final Handler clock = new Handler(Looper.getMainLooper());
    private final Set<String> connected = new HashSet<>();   // iPhones that got their PASS and are still connected
    // Android tells it when an iPhone pairs or connects, also while the pairing question is on the screen
    private final BroadcastReceiver blueEvents = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            if (device == null || intent.getAction() == null) return;
            switch (intent.getAction()) {
                case BluetoothDevice.ACTION_ACL_DISCONNECTED:
                    connected.remove(device.getAddress());
                    break;
                case BluetoothDevice.ACTION_BOND_STATE_CHANGED:
                    if (intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, 0) == BluetoothDevice.BOND_BONDED) bluePass(device);
                    break;
                default:   // connected, or the iPhone asks to pair: both need working Bluetooth on the iPhone
                    bluePass(device);
            }
        }
    };
    // Not every phone sends those messages in time, so the paired phones are also looked at every second
    private final Runnable look = new Runnable() {
        @Override
        public void run() {
            try {
                if (blueAllowed() && blue() != null && blue().isEnabled()) {
                    for (BluetoothDevice device : blue().getBondedDevices()) {
                        if (isConnected(device)) bluePass(device);
                        else connected.remove(device.getAddress());
                    }
                }
            } catch (SecurityException e) {
                // the permission was taken away; Start asks for it again
            }
            clock.postDelayed(this, 1000);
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
        blueStatus.setText("Bluetooth: press Start, then connect the iPhone");
        blueStatus.setTextSize(17);
        blueStatus.setTypeface(Typeface.DEFAULT_BOLD);
        blueStatus.setTextColor(Color.WHITE);
        blueStatus.setPadding(0, dp(14), 0, 0);
        panel.addView(blueStatus);
        panel.addView(button("Start Bluetooth test", GOLD, v -> startBlue()));
        setContentView(root);

        IntentFilter events = new IntentFilter(BluetoothDevice.ACTION_ACL_CONNECTED);
        events.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
        events.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        events.addAction(BluetoothDevice.ACTION_PAIRING_REQUEST);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(blueEvents, events, Context.RECEIVER_EXPORTED);
        else registerReceiver(blueEvents, events);
        clock.post(look);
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
        connected.clear();   // Start again gives a new PASS, also for an iPhone that is still connected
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
        String name = null;
        try {
            name = blue().getName();
        } catch (SecurityException e) {
            // the name is only shown as help
        }
        if (connected.isEmpty()) blueSay("Waiting for the iPhone. On the iPhone open Settings > Bluetooth and tap "
                + (name == null ? "the name of this phone" : "\"" + name + "\""), Color.WHITE);
    }

    private static boolean isConnected(BluetoothDevice device) {
        try {
            return Boolean.TRUE.equals(BluetoothDevice.class.getMethod("isConnected").invoke(device));
        } catch (ReflectiveOperationException e) {
            return false;   // then only the messages above count
        }
    }

    /** A headset, watch or keyboard that connects by itself must not count as the iPhone. */
    private boolean mayBePhone(BluetoothDevice device, String name) {
        if (name != null && (name.contains("iPhone") || name.contains("iPad"))) return true;
        try {
            BluetoothClass kind = device.getBluetoothClass();
            if (kind == null) return true;
            int major = kind.getMajorDeviceClass();
            return major != BluetoothClass.Device.Major.AUDIO_VIDEO && major != BluetoothClass.Device.Major.WEARABLE
                    && major != BluetoothClass.Device.Major.PERIPHERAL && major != BluetoothClass.Device.Major.HEALTH
                    && major != BluetoothClass.Device.Major.IMAGING;
        } catch (SecurityException e) {
            return false;
        }
    }

    private void bluePass(BluetoothDevice device) {
        String name = null;
        try {
            name = device.getName();
        } catch (SecurityException e) {
            // the name is only shown as help
        }
        if (!mayBePhone(device, name) || !connected.add(device.getAddress())) return;
        blueSay("PASS - Bluetooth works\nConnected: " + (name == null ? "iPhone" : name)
                + "\nAfter the test: Forget This Device on the iPhone", GREEN);
        try {
            ToneGenerator beep = new ToneGenerator(AudioManager.STREAM_MUSIC, 80);
            beep.startTone(ToneGenerator.TONE_PROP_ACK, 300);
            clock.postDelayed(beep::release, 600);
        } catch (RuntimeException e) {
            // no sound: the text is enough
        }
    }

    @Override
    protected void onDestroy() {
        clock.removeCallbacksAndMessages(null);
        unregisterReceiver(blueEvents);
        super.onDestroy();
    }

    @Override
    protected void onPause() {
        stopTag();
        super.onPause();
    }
}
