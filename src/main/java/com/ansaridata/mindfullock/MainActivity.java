package com.ansaridata.mindfullock;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final String RELEASE_API = "https://api.github.com/repos/Ansaridata/Mindful-Lock/releases/latest";

    private SharedPreferences prefs;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    private TextView statsText;
    private Button toggleBtn;
    private Button permBtn;
    private Button modeBtn;
    private Button timeUpModeBtn;
    private TextView sizeLabel;
    private TextView opacityLabel;
    private EditText presetsInput;
    private EditText ghTokenInput;
    private Button checkUpdBtn;

    private final Button[] delayBtns = new Button[4];
    private final int[] delayValues = {0, 60, 120, 300};
    private final String[] delayLabels = {"Instant", "1 min", "2 min", "5 min"};

    private final Button[] colorBtns = new Button[4];
    private final String[] colorRgbs = {"CC1E3A", "18181B", "1D4ED8", "15803D"};
    private final String[] colorNames = {"Red", "Black", "Blue", "Green"};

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
        root.setPadding(dp(16), dp(20), dp(16), dp(30));
        scroll.addView(root);

        // Header
        TextView heading = new TextView(this);
        heading.setText("Mindful Lock  v" + BuildConfig.VERSION_NAME);
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(22f);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(heading);

        statsText = new TextView(this);
        statsText.setTextColor(Color.parseColor("#A1A1AA"));
        statsText.setTextSize(12.5f);
        statsText.setPadding(0, dp(4), 0, dp(14));
        root.addView(statsText);

        // Card 1: Master Switch + Overlay Permission
        LinearLayout statusCard = makeCard();
        toggleBtn = new Button(this);
        toggleBtn.setTextSize(14.5f);
        toggleBtn.setTypeface(Typeface.DEFAULT_BOLD);
        toggleBtn.setAllCaps(false);
        toggleBtn.setOnClickListener(v -> {
            boolean next = !prefs.getBoolean("enabled", true);
            prefs.edit().putBoolean("enabled", next).apply();
            syncServiceState();
            refreshUI();
        });
        statusCard.addView(toggleBtn);

        permBtn = new Button(this);
        permBtn.setTextSize(13f);
        permBtn.setTypeface(Typeface.DEFAULT_BOLD);
        permBtn.setAllCaps(false);
        LinearLayout.LayoutParams permLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        permLp.topMargin = dp(8);
        permBtn.setLayoutParams(permLp);
        permBtn.setOnClickListener(v -> {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        });
        statusCard.addView(permBtn);
        root.addView(statusCard);

        // Card 2: Bubble Size, Opacity & Color (Live)
        LinearLayout styleCard = makeCard();
        TextView styleHdr = makeSectionTitle("Timer Size, Opacity & Color");
        styleCard.addView(styleHdr);

        int initSize = prefs.getInt("bubble_size_sp", 18);
        sizeLabel = new TextView(this);
        sizeLabel.setText("Timer Size: " + initSize + "sp");
        sizeLabel.setTextColor(Color.parseColor("#D4D4D8"));
        sizeLabel.setTextSize(12.5f);
        sizeLabel.setPadding(0, dp(8), 0, dp(4));
        styleCard.addView(sizeLabel);

        SeekBar sizeSeek = new SeekBar(this);
        sizeSeek.setMax(24); // 12sp to 36sp
        sizeSeek.setProgress(Math.max(0, Math.min(24, initSize - 12)));
        sizeSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                int sp = p + 12;
                sizeLabel.setText("Timer Size: " + sp + "sp");
                prefs.edit().putInt("bubble_size_sp", sp).apply();
                notifyStyleChanged();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        styleCard.addView(sizeSeek);

        int initOp = prefs.getInt("bubble_opacity", 80);
        opacityLabel = new TextView(this);
        opacityLabel.setText("Background Opacity: " + initOp + "%");
        opacityLabel.setTextColor(Color.parseColor("#D4D4D8"));
        opacityLabel.setTextSize(12.5f);
        opacityLabel.setPadding(0, dp(10), 0, dp(4));
        styleCard.addView(opacityLabel);

        SeekBar opSeek = new SeekBar(this);
        opSeek.setMax(85); // 15% to 100%
        opSeek.setProgress(Math.max(0, Math.min(85, initOp - 15)));
        opSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                int pct = p + 15;
                opacityLabel.setText("Background Opacity: " + pct + "%");
                prefs.edit().putInt("bubble_opacity", pct).apply();
                notifyStyleChanged();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        styleCard.addView(opSeek);

        LinearLayout colorRow = new LinearLayout(this);
        colorRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams crLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        crLp.topMargin = dp(10);
        colorRow.setLayoutParams(crLp);

        for (int i = 0; i < colorRgbs.length; i++) {
            final String rgb = colorRgbs[i];
            Button cb = new Button(this);
            cb.setText(colorNames[i]);
            cb.setTextSize(12f);
            cb.setAllCaps(false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(36), 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            cb.setLayoutParams(lp);
            cb.setOnClickListener(v -> {
                prefs.edit().putString("bubble_color_rgb", rgb).apply();
                refreshUI();
                notifyStyleChanged();
            });
            colorBtns[i] = cb;
            colorRow.addView(cb);
        }
        styleCard.addView(colorRow);

        Button resetPosBtn = new Button(this);
        resetPosBtn.setText("Reset Bubble Position");
        resetPosBtn.setTextColor(Color.parseColor("#D4D4D8"));
        resetPosBtn.setTextSize(12f);
        resetPosBtn.setAllCaps(false);
        resetPosBtn.setBackground(makeBox("#27272A", dp(10)));
        LinearLayout.LayoutParams rpLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(36));
        rpLp.topMargin = dp(8);
        resetPosBtn.setLayoutParams(rpLp);
        resetPosBtn.setOnClickListener(v -> {
            prefs.edit().putInt("bubble_x", dp(24)).putInt("bubble_y", dp(90)).apply();
            notifyStyleChanged();
            Toast.makeText(this, "Bubble position reset", Toast.LENGTH_SHORT).show();
        });
        styleCard.addView(resetPosBtn);
        root.addView(styleCard);

        // Card 3: Timer Mode, Prompt Delay & Presets
        LinearLayout behaviorCard = makeCard();
        behaviorCard.addView(makeSectionTitle("Timer Behavior & Presets"));

        modeBtn = new Button(this);
        modeBtn.setTextSize(13f);
        modeBtn.setAllCaps(false);
        LinearLayout.LayoutParams mbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(40));
        mbLp.topMargin = dp(8);
        modeBtn.setLayoutParams(mbLp);
        modeBtn.setOnClickListener(v -> {
            boolean cur = prefs.getBoolean("count_up_mode", true);
            prefs.edit().putBoolean("count_up_mode", !cur).apply();
            refreshUI();
        });
        behaviorCard.addView(modeBtn);

        timeUpModeBtn = new Button(this);
        timeUpModeBtn.setTextSize(13f);
        timeUpModeBtn.setAllCaps(false);
        LinearLayout.LayoutParams tuLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(40));
        tuLp.topMargin = dp(8);
        timeUpModeBtn.setLayoutParams(tuLp);
        timeUpModeBtn.setOnClickListener(v -> {
            boolean cur = prefs.getBoolean("strict_home_loop", true);
            prefs.edit().putBoolean("strict_home_loop", !cur).apply();
            refreshUI();
        });
        behaviorCard.addView(timeUpModeBtn);

        TextView dLbl = new TextView(this);
        dLbl.setText("Unlock ke Kitni Der Baad Time Pooche:");
        dLbl.setTextColor(Color.parseColor("#A1A1AA"));
        dLbl.setTextSize(12f);
        dLbl.setPadding(0, dp(10), 0, dp(6));
        behaviorCard.addView(dLbl);

        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < delayValues.length; i++) {
            final int sec = delayValues[i];
            Button b = new Button(this);
            b.setText(delayLabels[i]);
            b.setTextSize(12f);
            b.setAllCaps(false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(38), 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> {
                prefs.edit().putInt("prompt_delay_sec", sec).apply();
                refreshUI();
            });
            delayBtns[i] = b;
            chipRow.addView(b);
        }
        behaviorCard.addView(chipRow);

        TextView pLbl = new TextView(this);
        pLbl.setText("Quick Preset Minutes (comma se alag karein):");
        pLbl.setTextColor(Color.parseColor("#A1A1AA"));
        pLbl.setTextSize(12f);
        pLbl.setPadding(0, dp(10), 0, dp(4));
        behaviorCard.addView(pLbl);

        LinearLayout presetRow = new LinearLayout(this);
        presetRow.setOrientation(LinearLayout.HORIZONTAL);
        presetsInput = new EditText(this);
        presetsInput.setText(prefs.getString("preset_mins", "2, 5, 10, 15, 30"));
        presetsInput.setTextColor(Color.WHITE);
        presetsInput.setTextSize(13f);
        presetsInput.setPadding(dp(10), dp(6), dp(10), dp(6));
        presetsInput.setBackground(makeBox("#27272A", dp(10)));
        presetsInput.setLayoutParams(new LinearLayout.LayoutParams(0, dp(38), 1.4f));
        presetRow.addView(presetsInput);

        Button savePresetBtn = new Button(this);
        savePresetBtn.setText("Save");
        savePresetBtn.setTextColor(Color.WHITE);
        savePresetBtn.setTextSize(12.5f);
        savePresetBtn.setAllCaps(false);
        savePresetBtn.setBackground(makeBox("#E11D48", dp(10)));
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(0, dp(38), 0.6f);
        spLp.setMarginStart(dp(6));
        savePresetBtn.setLayoutParams(spLp);
        savePresetBtn.setOnClickListener(v -> {
            prefs.edit().putString("preset_mins", presetsInput.getText().toString().trim()).apply();
            Toast.makeText(this, "Presets saved", Toast.LENGTH_SHORT).show();
        });
        presetRow.addView(savePresetBtn);
        behaviorCard.addView(presetRow);
        root.addView(behaviorCard);

        // Card 4: GitHub Auto-Update
        LinearLayout updCard = makeCard();
        updCard.addView(makeSectionTitle("GitHub App Updates"));

        TextView updDesc = new TextView(this);
        updDesc.setText("GitHub par naya update aate hi app khud batayega. Agar repo Private ho toh token daalein (Public ke liye khali chhodein):");
        updDesc.setTextColor(Color.parseColor("#A1A1AA"));
        updDesc.setTextSize(12f);
        updDesc.setPadding(0, dp(4), 0, dp(8));
        updCard.addView(updDesc);

        LinearLayout tokRow = new LinearLayout(this);
        tokRow.setOrientation(LinearLayout.HORIZONTAL);
        ghTokenInput = new EditText(this);
        ghTokenInput.setHint("GitHub Token (optional)");
        ghTokenInput.setHintTextColor(Color.parseColor("#71717A"));
        ghTokenInput.setText(prefs.getString("gh_token", ""));
        ghTokenInput.setTextColor(Color.WHITE);
        ghTokenInput.setTextSize(12.5f);
        ghTokenInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        ghTokenInput.setPadding(dp(10), dp(6), dp(10), dp(6));
        ghTokenInput.setBackground(makeBox("#27272A", dp(10)));
        ghTokenInput.setLayoutParams(new LinearLayout.LayoutParams(0, dp(38), 1.4f));
        tokRow.addView(ghTokenInput);

        Button saveTokBtn = new Button(this);
        saveTokBtn.setText("Save");
        saveTokBtn.setTextColor(Color.WHITE);
        saveTokBtn.setTextSize(12.5f);
        saveTokBtn.setAllCaps(false);
        saveTokBtn.setBackground(makeBox("#27272A", dp(10)));
        LinearLayout.LayoutParams tkLp = new LinearLayout.LayoutParams(0, dp(38), 0.6f);
        tkLp.setMarginStart(dp(6));
        saveTokBtn.setLayoutParams(tkLp);
        saveTokBtn.setOnClickListener(v -> {
            prefs.edit().putString("gh_token", ghTokenInput.getText().toString().trim()).apply();
            Toast.makeText(this, "Token saved", Toast.LENGTH_SHORT).show();
        });
        tokRow.addView(saveTokBtn);
        updCard.addView(tokRow);

        checkUpdBtn = new Button(this);
        checkUpdBtn.setText("Check for Updates");
        checkUpdBtn.setTextColor(Color.WHITE);
        checkUpdBtn.setTextSize(13f);
        checkUpdBtn.setTypeface(Typeface.DEFAULT_BOLD);
        checkUpdBtn.setAllCaps(false);
        checkUpdBtn.setBackground(makeBox("#2563EB", dp(12)));
        LinearLayout.LayoutParams cuLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(40));
        cuLp.topMargin = dp(8);
        checkUpdBtn.setLayoutParams(cuLp);
        checkUpdBtn.setOnClickListener(v -> checkForGitHubUpdate(true));
        updCard.addView(checkUpdBtn);
        root.addView(updCard);

        setContentView(scroll);
        checkForGitHubUpdate(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshUI();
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

    private void notifyStyleChanged() {
        if (prefs.getBoolean("enabled", true) && Settings.canDrawOverlays(this)) {
            Intent i = new Intent(this, TimerService.class);
            i.setAction(TimerService.ACTION_REFRESH_STYLE);
            startService(i);
        }
    }

    private void refreshUI() {
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        boolean sameDay = today.equals(prefs.getString("stat_date", ""));
        int unlocks = sameDay ? prefs.getInt("stat_unlocks", 0) : 0;
        int mins = sameDay ? (prefs.getInt("stat_seconds", 0) / 60) : 0;
        statsText.setText("Today: " + unlocks + " unlocks • " + mins + " min screen time");

        boolean enabled = prefs.getBoolean("enabled", true);
        toggleBtn.setText(enabled ? "● Service Active (Tap to Pause)" : "○ Service Paused (Tap to Enable)");
        toggleBtn.setTextColor(Color.WHITE);
        toggleBtn.setBackground(makeBox(enabled ? "#15803D" : "#3F3F46", dp(12)));

        boolean canOverlay = Settings.canDrawOverlays(this);
        permBtn.setText(canOverlay ? "Overlay Permission Granted ✓" : "Allow Display Over Other Apps →");
        permBtn.setTextColor(canOverlay ? Color.parseColor("#86EFAC") : Color.WHITE);
        permBtn.setBackground(makeBox(canOverlay ? "#14532D" : "#E11D48", dp(12)));

        boolean countUp = prefs.getBoolean("count_up_mode", true);
        modeBtn.setText(countUp ? "Timer Mode: Count Up (00:00 → Limit)" : "Timer Mode: Countdown (Limit → 00:00)");
        modeBtn.setTextColor(Color.WHITE);
        modeBtn.setBackground(makeBox("#27272A", dp(10)));

        boolean strictLoop = prefs.getBoolean("strict_home_loop", true);
        timeUpModeBtn.setText(strictLoop ? "Time Up: Banner + Home Screen Loop" : "Time Up: Banner + Vibrate Only");
        timeUpModeBtn.setTextColor(Color.WHITE);
        timeUpModeBtn.setBackground(makeBox("#27272A", dp(10)));

        String curRgb = prefs.getString("bubble_color_rgb", "CC1E3A");
        for (int i = 0; i < colorRgbs.length; i++) {
            boolean sel = colorRgbs[i].equalsIgnoreCase(curRgb);
            colorBtns[i].setTextColor(sel ? Color.BLACK : Color.WHITE);
            colorBtns[i].setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            colorBtns[i].setBackground(makeBox(sel ? "#FFFFFF" : "#" + colorRgbs[i], dp(10)));
        }

        int curDelay = prefs.getInt("prompt_delay_sec", 60);
        for (int i = 0; i < delayValues.length; i++) {
            boolean sel = delayValues[i] == curDelay;
            delayBtns[i].setTextColor(sel ? Color.BLACK : Color.WHITE);
            delayBtns[i].setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            delayBtns[i].setBackground(makeBox(sel ? "#FFFFFF" : "#27272A", dp(10)));
        }
    }

    private void checkForGitHubUpdate(boolean manual) {
        if (manual) {
            checkUpdBtn.setEnabled(false);
            checkUpdBtn.setText("Checking...");
        }
        new Thread(() -> {
            try {
                String tok = prefs.getString("gh_token", "").trim();
                HttpURLConnection conn = (HttpURLConnection) new URL(RELEASE_API).openConnection();
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                if (!tok.isEmpty()) {
                    conn.setRequestProperty("Authorization", "Bearer " + tok);
                }
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);

                int code = conn.getResponseCode();
                if (code != 200) {
                    if (manual) {
                        uiHandler.post(() -> {
                            checkUpdBtn.setEnabled(true);
                            checkUpdBtn.setText("Check for Updates");
                            Toast.makeText(this, "Abhi koi release available nahi hai (" + code + ")", Toast.LENGTH_SHORT).show();
                        });
                    }
                    return;
                }

                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();

                JSONObject rel = new JSONObject(sb.toString());
                String tag = rel.optString("tag_name", "");
                String notes = rel.optString("body", "Bug fixes and improvements.").trim();
                JSONArray assets = rel.optJSONArray("assets");
                String browserUrl = "";
                String apiAssetUrl = "";
                if (assets != null && assets.length() > 0) {
                    JSONObject a = assets.getJSONObject(0);
                    browserUrl = a.optString("browser_download_url", "");
                    apiAssetUrl = a.optString("url", "");
                }

                int remoteBuild = parseRemoteBuildCode(tag);
                String ignoredTag = prefs.getString("ignored_release_tag", "");
                boolean hasNewer = remoteBuild > BuildConfig.VERSION_CODE && !browserUrl.isEmpty();

                final String fBrowserUrl = browserUrl;
                final String fApiAssetUrl = apiAssetUrl;

                uiHandler.post(() -> {
                    checkUpdBtn.setEnabled(true);
                    checkUpdBtn.setText("Check for Updates");

                    if (hasNewer && (manual || !tag.equals(ignoredTag))) {
                        showUpdateDialog(tag, notes, fBrowserUrl, fApiAssetUrl);
                    } else if (manual) {
                        Toast.makeText(this, "App already latest version par hai (v" + BuildConfig.VERSION_NAME + ")", Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception e) {
                if (manual) {
                    uiHandler.post(() -> {
                        checkUpdBtn.setEnabled(true);
                        checkUpdBtn.setText("Check for Updates");
                        Toast.makeText(this, "Update check failed. Internet check karein.", Toast.LENGTH_SHORT).show();
                    });
                }
            }
        }).start();
    }

    private int parseRemoteBuildCode(String tag) {
        try {
            String clean = tag.replaceAll("[^0-9.]", "");
            String[] parts = clean.split("\\.");
            if (parts.length >= 2) {
                return 100 + Integer.parseInt(parts[1]);
            }
        } catch (Exception ignored) {}
        return 0;
    }

    private void showUpdateDialog(String tag, String notes, String browserUrl, String apiAssetUrl) {
        new AlertDialog.Builder(this)
                .setTitle("Update Available (" + tag + ")")
                .setMessage("Current: v" + BuildConfig.VERSION_NAME + "\n\nWhat's New:\n" + notes)
                .setPositiveButton("Update Now", (d, w) -> downloadAndInstallApk(browserUrl, apiAssetUrl))
                .setNegativeButton("Ignore", (d, w) -> {
                    prefs.edit().putString("ignored_release_tag", tag).apply();
                    Toast.makeText(this, "Update ignored", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void downloadAndInstallApk(String browserUrl, String apiAssetUrl) {
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(this, "Pehle 'Allow from this source' ON karein", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName())));
            return;
        }

        checkUpdBtn.setEnabled(false);
        checkUpdBtn.setText("Downloading update...");

        new Thread(() -> {
            try {
                String tok = prefs.getString("gh_token", "").trim();
                HttpURLConnection conn;
                if (!tok.isEmpty() && !apiAssetUrl.isEmpty()) {
                    HttpURLConnection apiConn = (HttpURLConnection) new URL(apiAssetUrl).openConnection();
                    apiConn.setRequestProperty("Authorization", "Bearer " + tok);
                    apiConn.setRequestProperty("Accept", "application/octet-stream");
                    apiConn.setInstanceFollowRedirects(false);
                    String redir = apiConn.getHeaderField("Location");
                    conn = (HttpURLConnection) new URL(redir != null ? redir : browserUrl).openConnection();
                } else {
                    conn = (HttpURLConnection) new URL(browserUrl).openConnection();
                    conn.setInstanceFollowRedirects(true);
                }

                int total = conn.getContentLength();
                File outFile = new File(getCacheDir(), "update.apk");
                try (InputStream in = conn.getInputStream();
                     FileOutputStream out = new FileOutputStream(outFile)) {
                    byte[] buf = new byte[8192];
                    int read, downloaded = 0;
                    while ((read = in.read(buf)) != -1) {
                        out.write(buf, 0, read);
                        downloaded += read;
                        if (total > 0) {
                            final int pct = (int) ((downloaded * 100L) / total);
                            uiHandler.post(() -> checkUpdBtn.setText("Downloading " + pct + "%..."));
                        }
                    }
                }

                uiHandler.post(() -> {
                    checkUpdBtn.setEnabled(true);
                    checkUpdBtn.setText("Check for Updates");
                    Uri apkUri = Uri.parse("content://com.ansaridata.mindfullock.apkprovider/update.apk");
                    Intent install = new Intent(Intent.ACTION_VIEW);
                    install.setDataAndType(apkUri, "application/vnd.android.package-archive");
                    install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(install);
                });
            } catch (Exception e) {
                uiHandler.post(() -> {
                    checkUpdBtn.setEnabled(true);
                    checkUpdBtn.setText("Check for Updates");
                    Toast.makeText(this, "Download failed", Toast.LENGTH_SHORT).show();
                });
            }
        }).start();
    }

    private TextView makeSectionTitle(String txt) {
        TextView tv = new TextView(this);
        tv.setText(txt);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(14f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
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
