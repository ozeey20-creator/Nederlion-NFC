package com.nederlion.nfc;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.nfc.NfcAdapter;
import android.nfc.cardemulation.CardEmulation;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {
    private static final String TEST_PAGE = "https://nederland-lion.netlify.app/nfc.html";
    private static final int GOLD = Color.rgb(224, 165, 46);

    private EditText url;
    private TextView status;
    private NfcAdapter adapter;

    @Override
    public void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        adapter = NfcAdapter.getDefaultAdapter(this);

        // The logo stands at the top; the controls stand on a dark panel at the bottom
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(10, 13, 19));
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setPadding(0, dp(48), 0, 0);
        root.addView(top, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        logo.setContentDescription("Probe Lab");
        logo.setAdjustViewBounds(true);
        top.addView(logo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("NFC Tester");
        title.setTextSize(26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.rgb(240, 184, 74));
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        title.setPadding(dp(20), dp(8), dp(20), 0);
        top.addView(title, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20), dp(16), dp(20), dp(56));
        panel.setBackgroundColor(Color.argb(240, 20, 25, 35));
        root.addView(panel, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        status = new TextView(this);
        status.setText("Stopped");
        status.setTextSize(20);
        status.setTypeface(Typeface.DEFAULT_BOLD);
        status.setTextColor(Color.WHITE);
        panel.addView(status);

        url = new EditText(this);
        url.setHint(TEST_PAGE);
        url.setInputType(17);   // text, web address
        url.setTextColor(Color.WHITE);
        url.setHintTextColor(Color.LTGRAY);
        String last = getSharedPreferences("tag", 0).getString("url", "");
        url.setText(last.isEmpty() ? TEST_PAGE : last);
        panel.addView(url);

        panel.addView(button("Start NFC", GOLD, v -> startTag()));
        panel.addView(button("Stop NFC", Color.rgb(43, 51, 66), v -> stopTag()));
        setContentView(root);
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
        String link = url.getText().toString().trim();
        Uri uri = Uri.parse(link);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                || link.getBytes(StandardCharsets.UTF_8).length > 240) {
            status.setText("Enter valid HTTPS URL (max 240 bytes)");
            return;
        }
        if (adapter == null || !getPackageManager().hasSystemFeature("android.hardware.nfc.hce")) {
            status.setText("This phone cannot act as an NFC tag");
            return;
        }
        if (!adapter.isEnabled()) {
            status.setText("Enable NFC first");
            startActivity(new Intent(Settings.ACTION_NFC_SETTINGS));
            return;
        }
        getSharedPreferences("tag", 0).edit().putString("url", link).putBoolean("active", true).apply();
        CardEmulation.getInstance(adapter).setPreferredService(this, new ComponentName(this, TagService.class));
        status.setText("Ready: hold iPhone near Samsung");
    }

    private void stopTag() {
        getSharedPreferences("tag", 0).edit().putBoolean("active", false).apply();
        if (adapter != null && adapter.isEnabled()) CardEmulation.getInstance(adapter).unsetPreferredService(this);
        status.setText("Stopped");
    }

    @Override
    protected void onPause() {
        stopTag();
        super.onPause();
    }
}
