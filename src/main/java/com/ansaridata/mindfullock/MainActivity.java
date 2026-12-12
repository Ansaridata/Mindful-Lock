package com.ansaridata.mindfullock;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class MainActivity extends Activity {
    private SharedPreferences prefs;
    private Button toggleBtn;
    private Button permBtn;
    private final Button[] delayBtns = new Button[4];
    private final int[] delayValues = {0, 60, 120, 300};
    private final String[] delayLabels = {"Instant", "1 min", "2 min", "5 min"};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setStatusBarColor(Color.parseColor("#0F0F0F"));
        getWindow().setNavigationBarColor(Color.parseColor("#0F0F0F"));

        prefs = getSharedPreferences("mindful_prefs", MODE_PRIVATE);

        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 10);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#0F0F0F"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(24), dp(18), dp(30));
        scroll.addView(root);

        TextView heading = new TextView(this);
        heading.setText("Mindful Lock");
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(24f);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(heading);

        TextView sub = new TextView(this);
        sub.setText("Floating session stopwatch, time prompt & auto-lock banner");
        sub.setTextColor(Color.parseColor("#A1A1AA"));
        sub.setTextSize(13f);
        sub.setPadding(0, dp(4), 0, dp(18));
        root.addView(sub);

        // Master Enable / Disable Card
        LinearLayout statusCard = makeCard();
        toggleBtn = new Button(this);
        toggleBtn.setTextSize(15f);
        toggleBtn.setTypeface(Typeface.DEFAULT_BOLD);
        toggleBtn.setAllCaps(false);
        toggleBtn.setOnClickListener(v -> {
            boolean next = !prefs.getBoolean("enabled", true);
            prefs.edit().putBoolean("enabled", next).apply();
            syncServiceState();
            refreshButtons();
        });
        statusCard.addView(toggleBtn);
        root.addView(statusCard);

        // Overlay Permission Card
        LinearLayout permCard = makeCard();
        TextView permTitle = new TextView(this);
        permTitle.setText("1. Display Over Other Apps Permission");
        permTitle.setTextColor(Color.WHITE);
        permTitle.setTextSize(14f);
        permTitle.setTypeface(Typeface.DEFAULT_BOLD);
        permCard.addView(permTitle);

        TextView permDesc = new TextView(this);
        permDesc.setText("Floating timer bubble aur Time Up banner dikhane ke liye zaroori hai (koi Device Admin nahi chahiye).");
        permDesc.setTextColor(Color.parseColor("#A1A1AA"));
        permDesc.setTextSize(12.5f);
        permDesc.setPadding(0, dp(4), 0, dp(10));
        permCard.addView(permDesc);

        permBtn = new Button(this);
        permBtn.setTextSize(13.5f);
        permBtn.setTypeface(Typeface.DEFAULT_BOLD);
        permBtn.setAllCaps(false);
        permBtn.setOnClickListener(v -> {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        });
        permCard.addView(permBtn);
        root.addView(permCard);

        // Prompt Delay Card
        LinearLayout delayCard = makeCard();
        TextView delayTitle = new TextView(this);
        delayTitle.setText("2. Unlock ke Kitni Der Baad Time Pooche?");
        delayTitle.setTextColor(Color.WHITE);
        delayTitle.setTextSize(14f);
        delayTitle.setTypeface(Typeface.DEFAULT_BOLD);
        delayTitle.setPadding(0, 0, 0, dp(10));
        delayCard.addView(delayTitle);

        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < delayValues.length; i++) {
            final int sec = delayValues[i];
            Button b = new Button(this);
            b.setText(delayLabels[i]);
            b.setTextSize(12.5f);
            b.setAllCaps(false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(40), 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> {
                prefs.edit().putInt("prompt_delay_sec", sec).apply();
                refreshButtons();
                syncServiceState();
            });
            delayBtns[i] = b;
            chipRow.addView(b);
        }
        delayCard.addView(chipRow);
        root.addView(delayCard);

        // Info Card
        LinearLayout infoCard = makeCard();
        TextView infoTxt = new TextView(this);
        infoTxt.setText(
                "• Unlock: Floating timer bubble start hoga (drag karke kahin bhi rakhein).\n" +
                "• Prompt: Time set karein (2m–30m ya custom) ya Skip karein.\n" +
                "• Time Up: Red banner + Home screen redirect jab tak phone lock na karein.\n" +
                "• Screen Off: Timer aur banner turant reset ho jayenge."
        );
        infoTxt.setTextColor(Color.parseColor("#D4D4D8"));
        infoTxt.setTextSize(12.5f);
        infoTxt.setLineSpacing(dp(4), 1f);
        infoCard.addView(infoTxt);
        root.addView(infoCard);

        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshButtons();
        syncServiceState();
    }

    private void syncServiceState() {
        boolean enabled = prefs.getBoolean("enabled", true);
        if (enabled && Settings.canDrawOverlays(this)) {
            startForegroundService(new Intent(this, TimerService.class));
        } else {
            stopService(new Intent(this, TimerService.class));
        }
    }

    private void refreshButtons() {
        boolean enabled = prefs.getBoolean("enabled", true);
        toggleBtn.setText(enabled ? "● Service Active (Tap to Pause)" : "○ Service Paused (Tap to Enable)");
        toggleBtn.setTextColor(Color.WHITE);
        toggleBtn.setBackground(makeBox(enabled ? "#15803D" : "#3F3F46", dp(14)));

        boolean canOverlay = Settings.canDrawOverlays(this);
        permBtn.setText(canOverlay ? "Overlay Permission Granted ✓" : "Allow Display Over Other Apps →");
        permBtn.setTextColor(canOverlay ? Color.parseColor("#86EFAC") : Color.WHITE);
        permBtn.setBackground(makeBox(canOverlay ? "#14532D" : "#E11D48", dp(14)));

        int curDelay = prefs.getInt("prompt_delay_sec", 60);
        for (int i = 0; i < delayValues.length; i++) {
            boolean sel = delayValues[i] == curDelay;
            delayBtns[i].setTextColor(sel ? Color.BLACK : Color.WHITE);
            delayBtns[i].setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            delayBtns[i].setBackground(makeBox(sel ? "#FFFFFF" : "#27272A", dp(12)));
        }
    }

    private LinearLayout makeCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        card.setBackground(makeBox("#18181B", dp(16)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);
        return card;
    }

    private GradientDrawable makeBox(String hex, int radius) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(hex));
        gd.setCornerRadius(radius);
        return gd;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
