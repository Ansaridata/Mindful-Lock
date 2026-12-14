package com.ansaridata.mindfullock;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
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
import android.view.Gravity;
import android.view.View;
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
import java.io.FileWriter;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {
    private static final String RELEASE_API = "https://api.github.com/repos/Ansaridata/Mindful-Lock/releases/latest";

    private SharedPreferences prefs;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    private TextView statsText;
    private Button tabSettingsBtn;
    private Button tabLogsBtn;
    private ScrollView mainScroll;
    private LinearLayout settingsPage;
    private LinearLayout logsPage;
    private int activeTab = 0; // 0 = Settings, 1 = Logs

    private Button toggleBtn;
    private Button permBtn;
    private Button skipNoReasonBtn;
    private Button bubbleReasonBtn;
    private Button modeBtn;
    private Button timeUpModeBtn;
    private TextView sizeLabel;
    private TextView opacityLabel;
    private EditText reasonsInput;
    private EditText presetsInput;
    private EditText ghTokenInput;
    private Button checkUpdBtn;

    private TextView reasonSummaryText;
    private Button filterTodayBtn;
    private Button filterAllBtn;
    private LinearLayout logsContainer;
    private boolean showOnlyTodayLogs = true;

    private final Button[] minLogBtns = new Button[4];
    private final int[] minLogValues = {0, 30, 60, 120};
    private final String[] minLogLabels = {"All (0s)", "30 sec", "1 min", "2 min"};

    private final Button[] delayBtns = new Button[4];
    private final int[] delayValues = {0, 60, 120, 300};
    private final String[] delayLabels = {"Instant", "1 min", "2 min", "5 min"};

    private final Button[] colorBtns = new Button[4];
    private final String[] colorRgbs = {"CC1E3A", "18181B", "1D4ED8", "15803D"};
    private final String[] colorNames = {"Red", "Black", "Blue", "Green"};

    private final BroadcastReceiver logReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refreshUI();
            renderLogsSection();
        }
    };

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

        IntentFilter f = new IntentFilter(TimerService.ACTION_LOG_UPDATED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(logReceiver, f, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(logReceiver, f);
        }

        LinearLayout rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setBackgroundColor(Color.parseColor("#0F0F0F"));

        // Fixed Top Header + Tab Bar
        LinearLayout topHeader = new LinearLayout(this);
        topHeader.setOrientation(LinearLayout.VERTICAL);
        topHeader.setPadding(dp(16), dp(18), dp(16), dp(10));
        topHeader.setBackgroundColor(Color.parseColor("#0F0F0F"));

        TextView heading = new TextView(this);
        heading.setText("Mindful Lock  v" + BuildConfig.VERSION_NAME);
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(21f);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        topHeader.addView(heading);

        statsText = new TextView(this);
        statsText.setTextColor(Color.parseColor("#A1A1AA"));
        statsText.setTextSize(12.5f);
        statsText.setPadding(0, dp(3), 0, dp(10));
        topHeader.addView(statsText);

        LinearLayout tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);

        tabSettingsBtn = new Button(this);
        tabSettingsBtn.setText("Settings");
        tabSettingsBtn.setTextSize(13.5f);
        tabSettingsBtn.setAllCaps(false);
        LinearLayout.LayoutParams tsLp = new LinearLayout.LayoutParams(0, dp(38), 1f);
        tsLp.setMarginEnd(dp(5));
        tabSettingsBtn.setLayoutParams(tsLp);
        tabSettingsBtn.setOnClickListener(v -> switchTab(0));
        tabBar.addView(tabSettingsBtn);

        tabLogsBtn = new Button(this);
        tabLogsBtn.setText("Logs");
        tabLogsBtn.setTextSize(13.5f);
        tabLogsBtn.setAllCaps(false);
        LinearLayout.LayoutParams tlLp = new LinearLayout.LayoutParams(0, dp(38), 1f);
        tlLp.setMarginStart(dp(5));
        tabLogsBtn.setLayoutParams(tlLp);
        tabLogsBtn.setOnClickListener(v -> switchTab(1));
        tabBar.addView(tabLogsBtn);

        topHeader.addView(tabBar);
        rootLayout.addView(topHeader);

        // Scrollable Body holding Settings Tab & Logs Tab
        mainScroll = new ScrollView(this);
        mainScroll.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout scrollInner = new LinearLayout(this);
        scrollInner.setOrientation(LinearLayout.VERTICAL);
        scrollInner.setPadding(dp(16), dp(4), dp(16), dp(30));
        mainScroll.addView(scrollInner);
        rootLayout.addView(mainScroll);

        settingsPage = new LinearLayout(this);
        settingsPage.setOrientation(LinearLayout.VERTICAL);
        scrollInner.addView(settingsPage);

        logsPage = new LinearLayout(this);
        logsPage.setOrientation(LinearLayout.VERTICAL);
        logsPage.setVisibility(View.GONE);
        scrollInner.addView(logsPage);

        buildSettingsTab();
        buildLogsTab();

        setContentView(rootLayout);
        switchTab(0);
        checkForGitHubUpdate(false);
    }

    private void switchTab(int tabIndex) {
        activeTab = tabIndex;
        settingsPage.setVisibility(tabIndex == 0 ? View.VISIBLE : View.GONE);
        logsPage.setVisibility(tabIndex == 1 ? View.VISIBLE : View.GONE);
        mainScroll.scrollTo(0, 0);
        updateTabButtonsStyle();
        if (tabIndex == 1) {
            renderLogsSection();
        }
    }

    private void updateTabButtonsStyle() {
        int todayValidCnt = getFilteredLogsCount(true);
        tabSettingsBtn.setText("Settings");
        tabSettingsBtn.setTextColor(activeTab == 0 ? Color.BLACK : Color.WHITE);
        tabSettingsBtn.setTypeface(activeTab == 0 ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        tabSettingsBtn.setBackground(makeBox(activeTab == 0 ? "#FFFFFF" : "#27272A", dp(12)));

        tabLogsBtn.setText("Logs (" + todayValidCnt + ")");
        tabLogsBtn.setTextColor(activeTab == 1 ? Color.BLACK : Color.WHITE);
        tabLogsBtn.setTypeface(activeTab == 1 ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        tabLogsBtn.setBackground(makeBox(activeTab == 1 ? "#FFFFFF" : "#27272A", dp(12)));
    }

    private void buildSettingsTab() {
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
        settingsPage.addView(statusCard);

        // Card 2: Log Filter Settings (Stop Short / No Reason Clutter)
        LinearLayout filterCard = makeCard();
        filterCard.addView(makeSectionTitle("Log Filter (Chhote Logs Rokein)"));

        TextView minLbl = new TextView(this);
        minLbl.setText("Kitne seconds se bade sessions hi log me save hon:");
        minLbl.setTextColor(Color.parseColor("#A1A1AA"));
        minLbl.setTextSize(12f);
        minLbl.setPadding(0, dp(6), 0, dp(6));
        filterCard.addView(minLbl);

        LinearLayout minRow = new LinearLayout(this);
        minRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < minLogValues.length; i++) {
            final int sec = minLogValues[i];
            Button b = new Button(this);
            b.setText(minLogLabels[i]);
            b.setTextSize(12f);
            b.setAllCaps(false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(36), 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> {
                prefs.edit().putInt("min_log_sec", sec).apply();
                refreshUI();
            });
            minLogBtns[i] = b;
            minRow.addView(b);
        }
        filterCard.addView(minRow);

        skipNoReasonBtn = new Button(this);
        skipNoReasonBtn.setTextSize(12.5f);
        skipNoReasonBtn.setAllCaps(false);
        LinearLayout.LayoutParams snLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(40));
        snLp.topMargin = dp(8);
        skipNoReasonBtn.setLayoutParams(snLp);
        skipNoReasonBtn.setOnClickListener(v -> {
            boolean cur = prefs.getBoolean("skip_no_reason_logs", true);
            prefs.edit().putBoolean("skip_no_reason_logs", !cur).apply();
            refreshUI();
        });
        filterCard.addView(skipNoReasonBtn);
        settingsPage.addView(filterCard);

        // Card 3: Pre-Written Reasons & Timer Behavior
        LinearLayout behaviorCard = makeCard();
        behaviorCard.addView(makeSectionTitle("Pre-Written Reasons & Timer Behavior"));

        bubbleReasonBtn = new Button(this);
        bubbleReasonBtn.setTextSize(13f);
        bubbleReasonBtn.setAllCaps(false);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(40));
        brLp.topMargin = dp(8);
        bubbleReasonBtn.setLayoutParams(brLp);
        bubbleReasonBtn.setOnClickListener(v -> {
            boolean cur = prefs.getBoolean("show_reason_in_bubble", true);
            prefs.edit().putBoolean("show_reason_in_bubble", !cur).apply();
            refreshUI();
            notifyStyleChanged();
        });
        behaviorCard.addView(bubbleReasonBtn);

        TextView rEditLbl = new TextView(this);
        rEditLbl.setText("Pre-Written Reasons (Format: Reason:DefaultMin):");
        rEditLbl.setTextColor(Color.parseColor("#A1A1AA"));
        rEditLbl.setTextSize(12f);
        rEditLbl.setPadding(0, dp(10), 0, dp(4));
        behaviorCard.addView(rEditLbl);

        reasonsInput = new EditText(this);
        reasonsInput.setText(prefs.getString("reason_presets", TimerService.DEFAULT_REASONS));
        reasonsInput.setTextColor(Color.WHITE);
        reasonsInput.setTextSize(12.5f);
        reasonsInput.setPadding(dp(10), dp(8), dp(10), dp(8));
        reasonsInput.setBackground(makeBox("#27272A", dp(10)));
        behaviorCard.addView(reasonsInput);

        Button saveReasonsBtn = new Button(this);
        saveReasonsBtn.setText("Save Reasons");
        saveReasonsBtn.setTextColor(Color.WHITE);
        saveReasonsBtn.setTextSize(12.5f);
        saveReasonsBtn.setAllCaps(false);
        saveReasonsBtn.setBackground(makeBox("#E11D48", dp(10)));
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(36));
        srLp.topMargin = dp(6);
        saveReasonsBtn.setLayoutParams(srLp);
        saveReasonsBtn.setOnClickListener(v -> {
            String val = reasonsInput.getText().toString().trim();
            if (val.isEmpty()) val = TimerService.DEFAULT_REASONS;
            prefs.edit().putString("reason_presets", val).apply();
            reasonsInput.setText(val);
            Toast.makeText(this, "Reasons saved", Toast.LENGTH_SHORT).show();
        });
        behaviorCard.addView(saveReasonsBtn);

        modeBtn = new Button(this);
        modeBtn.setTextSize(13f);
        modeBtn.setAllCaps(false);
        LinearLayout.LayoutParams mbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(40));
        mbLp.topMargin = dp(10);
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
        dLbl.setText("Unlock ke Kitni Der Baad Reason & Time Pooche:");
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
        pLbl.setText("Quick Minute Buttons (comma se alag karein):");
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
        settingsPage.addView(behaviorCard);

        // Card 4: Bubble Size, Opacity & Color
        LinearLayout styleCard = makeCard();
        styleCard.addView(makeSectionTitle("Timer Size, Opacity & Color"));

        int initSize = prefs.getInt("bubble_size_sp", 18);
        sizeLabel = new TextView(this);
        sizeLabel.setText("Timer Size: " + initSize + "sp");
        sizeLabel.setTextColor(Color.parseColor("#D4D4D8"));
        sizeLabel.setTextSize(12.5f);
        sizeLabel.setPadding(0, dp(8), 0, dp(4));
        styleCard.addView(sizeLabel);

        SeekBar sizeSeek = new SeekBar(this);
        sizeSeek.setMax(24);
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
        opSeek.setMax(85);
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
        settingsPage.addView(styleCard);

        // Card 5: GitHub Auto-Update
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
        settingsPage.addView(updCard);
    }

    private void buildLogsTab() {
        LinearLayout logsCard = makeCard();

        // Action Buttons Row: Export CSV | Clean No-Reason | Clear All
        LinearLayout actRow = new LinearLayout(this);
        actRow.setOrientation(LinearLayout.HORIZONTAL);

        Button exportBtn = new Button(this);
        exportBtn.setText("Export CSV");
        exportBtn.setTextColor(Color.parseColor("#86EFAC"));
        exportBtn.setTextSize(11.5f);
        exportBtn.setAllCaps(false);
        exportBtn.setBackground(makeBox("#14532D", dp(10)));
        LinearLayout.LayoutParams exLp = new LinearLayout.LayoutParams(0, dp(34), 1f);
        exLp.setMarginEnd(dp(4));
        exportBtn.setLayoutParams(exLp);
        exportBtn.setOnClickListener(v -> exportLogsToCsv());
        actRow.addView(exportBtn);

        Button cleanBtn = new Button(this);
        cleanBtn.setText("Clean No-Reason");
        cleanBtn.setTextColor(Color.parseColor("#FDE68A"));
        cleanBtn.setTextSize(11.5f);
        cleanBtn.setAllCaps(false);
        cleanBtn.setBackground(makeBox("#78350F", dp(10)));
        LinearLayout.LayoutParams cnLp = new LinearLayout.LayoutParams(0, dp(34), 1.25f);
        cnLp.setMargins(dp(3), 0, dp(3), 0);
        cleanBtn.setLayoutParams(cnLp);
        cleanBtn.setOnClickListener(v -> cleanNoReasonLogs());
        actRow.addView(cleanBtn);

        Button clearBtn = new Button(this);
        clearBtn.setText("Clear All");
        clearBtn.setTextColor(Color.parseColor("#FCA5A5"));
        clearBtn.setTextSize(11.5f);
        clearBtn.setAllCaps(false);
        clearBtn.setBackground(makeBox("#450A0A", dp(10)));
        LinearLayout.LayoutParams clLp = new LinearLayout.LayoutParams(0, dp(34), 0.9f);
        clLp.setMarginStart(dp(4));
        clearBtn.setLayoutParams(clLp);
        clearBtn.setOnClickListener(v -> confirmClearLogs());
        actRow.addView(clearBtn);
        logsCard.addView(actRow);

        reasonSummaryText = new TextView(this);
        reasonSummaryText.setTextColor(Color.parseColor("#E4E4E7"));
        reasonSummaryText.setTextSize(12.5f);
        reasonSummaryText.setPadding(dp(10), dp(9), dp(10), dp(9));
        reasonSummaryText.setBackground(makeBox("#27272A", dp(10)));
        LinearLayout.LayoutParams rsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rsLp.topMargin = dp(8);
        reasonSummaryText.setLayoutParams(rsLp);
        logsCard.addView(reasonSummaryText);

        LinearLayout filterRow = new LinearLayout(this);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams frLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        frLp.topMargin = dp(8);
        filterRow.setLayoutParams(frLp);

        filterTodayBtn = new Button(this);
        filterTodayBtn.setText("Today");
        filterTodayBtn.setTextSize(12f);
        filterTodayBtn.setAllCaps(false);
        LinearLayout.LayoutParams ftLp = new LinearLayout.LayoutParams(0, dp(34), 1f);
        ftLp.setMarginEnd(dp(4));
        filterTodayBtn.setLayoutParams(ftLp);
        filterTodayBtn.setOnClickListener(v -> {
            showOnlyTodayLogs = true;
            renderLogsSection();
        });
        filterRow.addView(filterTodayBtn);

        filterAllBtn = new Button(this);
        filterAllBtn.setText("All Logs");
        filterAllBtn.setTextSize(12f);
        filterAllBtn.setAllCaps(false);
        LinearLayout.LayoutParams faLp = new LinearLayout.LayoutParams(0, dp(34), 1f);
        faLp.setMarginStart(dp(4));
        filterAllBtn.setLayoutParams(faLp);
        filterAllBtn.setOnClickListener(v -> {
            showOnlyTodayLogs = false;
            renderLogsSection();
        });
        filterRow.addView(filterAllBtn);
        logsCard.addView(filterRow);

        logsContainer = new LinearLayout(this);
        logsContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lcLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lcLp.topMargin = dp(8);
        logsContainer.setLayoutParams(lcLp);
        logsCard.addView(logsContainer);

        logsPage.addView(logsCard);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshUI();
        renderLogsSection();
        syncServiceState();
    }

    @Override
    protected void onDestroy() {
        try { unregisterReceiver(logReceiver); } catch (Exception ignored) {}
        super.onDestroy();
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

    private int getFilteredLogsCount(boolean onlyToday) {
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        int count = 0;
        try {
            JSONArray arr = new JSONArray(prefs.getString("session_logs_json", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                if (!onlyToday || today.equals(o.optString("date", ""))) {
                    count++;
                }
            }
        } catch (Exception ignored) {}
        return count;
    }

    private void refreshUI() {
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        boolean sameDay = today.equals(prefs.getString("stat_date", ""));
        int unlocks = sameDay ? prefs.getInt("stat_unlocks", 0) : 0;
        int mins = sameDay ? (prefs.getInt("stat_seconds", 0) / 60) : 0;
        statsText.setText("Today: " + unlocks + " unlocks • " + mins + " min screen time");
        updateTabButtonsStyle();

        boolean enabled = prefs.getBoolean("enabled", true);
        toggleBtn.setText(enabled ? "● Service Active (Tap to Pause)" : "○ Service Paused (Tap to Enable)");
        toggleBtn.setTextColor(Color.WHITE);
        toggleBtn.setBackground(makeBox(enabled ? "#15803D" : "#3F3F46", dp(12)));

        boolean canOverlay = Settings.canDrawOverlays(this);
        permBtn.setText(canOverlay ? "Overlay Permission Granted ✓" : "Allow Display Over Other Apps →");
        permBtn.setTextColor(canOverlay ? Color.parseColor("#86EFAC") : Color.WHITE);
        permBtn.setBackground(makeBox(canOverlay ? "#14532D" : "#E11D48", dp(12)));

        int curMinLog = prefs.getInt("min_log_sec", 60);
        for (int i = 0; i < minLogValues.length; i++) {
            boolean sel = minLogValues[i] == curMinLog;
            minLogBtns[i].setTextColor(sel ? Color.BLACK : Color.WHITE);
            minLogBtns[i].setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            minLogBtns[i].setBackground(makeBox(sel ? "#FFFFFF" : "#27272A", dp(10)));
        }

        boolean skipNoReason = prefs.getBoolean("skip_no_reason_logs", true);
        skipNoReasonBtn.setText(skipNoReason
                ? "'No Reason' Quick Unlocks: Skip (Sirf Reason/Limit Log Honge)"
                : "'No Reason' Quick Unlocks: Log Everything");
        skipNoReasonBtn.setTextColor(Color.WHITE);
        skipNoReasonBtn.setBackground(makeBox("#27272A", dp(10)));

        boolean showReason = prefs.getBoolean("show_reason_in_bubble", true);
        bubbleReasonBtn.setText(showReason ? "Floating Bubble me Reason: ON (e.g. UPI • 02:15)" : "Floating Bubble me Reason: OFF (Only 02:15)");
        bubbleReasonBtn.setTextColor(Color.WHITE);
        bubbleReasonBtn.setBackground(makeBox("#27272A", dp(10)));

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

    private void renderLogsSection() {
        filterTodayBtn.setTextColor(showOnlyTodayLogs ? Color.BLACK : Color.WHITE);
        filterTodayBtn.setTypeface(showOnlyTodayLogs ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        filterTodayBtn.setBackground(makeBox(showOnlyTodayLogs ? "#FFFFFF" : "#27272A", dp(10)));

        filterAllBtn.setTextColor(!showOnlyTodayLogs ? Color.BLACK : Color.WHITE);
        filterAllBtn.setTypeface(!showOnlyTodayLogs ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        filterAllBtn.setBackground(makeBox(!showOnlyTodayLogs ? "#FFFFFF" : "#27272A", dp(10)));

        logsContainer.removeAllViews();
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());

        try {
            JSONArray arr = new JSONArray(prefs.getString("session_logs_json", "[]"));
            Map<String, Integer> todaySecByReason = new LinkedHashMap<>();
            Map<String, Integer> todayCntByReason = new LinkedHashMap<>();
            int onTimeCnt = 0;
            int limitedCnt = 0;

            List<JSONObject> visible = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                String d = o.optString("date", "");
                String r = o.optString("reason", "No Reason");
                int act = o.optInt("actualSec", 0);
                int plan = o.optInt("plannedMin", 0);
                String st = o.optString("status", "");

                if (today.equals(d)) {
                    todaySecByReason.put(r, (todaySecByReason.containsKey(r) ? todaySecByReason.get(r) : 0) + act);
                    todayCntByReason.put(r, (todayCntByReason.containsKey(r) ? todayCntByReason.get(r) : 0) + 1);
                    if (plan > 0) {
                        limitedCnt++;
                        if (st.startsWith("On Time")) onTimeCnt++;
                    }
                }
                if (!showOnlyTodayLogs || today.equals(d)) {
                    visible.add(o);
                }
            }

            if (todaySecByReason.isEmpty()) {
                reasonSummaryText.setText("Today's Summary: Abhi koi session log nahi hua hai.");
            } else {
                StringBuilder sb = new StringBuilder();
                sb.append("Today's Breakdown");
                if (limitedCnt > 0) {
                    sb.append(" (On Time: ").append(onTimeCnt).append("/").append(limitedCnt).append(")");
                }
                sb.append(":\n");
                for (Map.Entry<String, Integer> e : todaySecByReason.entrySet()) {
                    int m = Math.max(1, Math.round(e.getValue() / 60f));
                    int c = todayCntByReason.get(e.getKey());
                    sb.append("• ").append(e.getKey()).append(": ").append(m).append("m (").append(c).append("x)\n");
                }
                reasonSummaryText.setText(sb.toString().trim());
            }

            if (visible.isEmpty()) {
                TextView empty = new TextView(this);
                empty.setText("Koi log entry nahi mili.");
                empty.setTextColor(Color.parseColor("#A1A1AA"));
                empty.setTextSize(12.5f);
                empty.setPadding(0, dp(10), 0, dp(4));
                logsContainer.addView(empty);
                return;
            }

            int maxShow = Math.min(visible.size(), 100);
            for (int i = 0; i < maxShow; i++) {
                JSONObject o = visible.get(i);
                String d = o.optString("date", "");
                String t = o.optString("time", "");
                String r = o.optString("reason", "No Reason");
                int plan = o.optInt("plannedMin", 0);
                int act = o.optInt("actualSec", 0);
                String st = o.optString("status", "");

                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(10), dp(8), dp(10), dp(8));
                row.setBackground(makeBox("#222226", dp(10)));
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                rLp.bottomMargin = dp(6);
                row.setLayoutParams(rLp);

                LinearLayout left = new LinearLayout(this);
                left.setOrientation(LinearLayout.VERTICAL);
                left.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                TextView topLine = new TextView(this);
                topLine.setText(r);
                topLine.setTextColor(Color.WHITE);
                topLine.setTextSize(13f);
                topLine.setTypeface(Typeface.DEFAULT_BOLD);
                left.addView(topLine);

                TextView subLine = new TextView(this);
                String planTxt = plan > 0 ? (" • Plan: " + plan + "m") : "";
                subLine.setText(d + " " + t + " • Used: " + formatMinSec(act) + planTxt);
                subLine.setTextColor(Color.parseColor("#A1A1AA"));
                subLine.setTextSize(11.5f);
                left.addView(subLine);
                row.addView(left);

                TextView badge = new TextView(this);
                badge.setText(st);
                badge.setTextSize(11f);
                badge.setTypeface(Typeface.DEFAULT_BOLD);
                badge.setPadding(dp(8), dp(4), dp(8), dp(4));
                if (st.startsWith("On Time")) {
                    badge.setTextColor(Color.parseColor("#86EFAC"));
                    badge.setBackground(makeBox("#14532D", dp(8)));
                } else if (st.startsWith("Time Up")) {
                    badge.setTextColor(Color.parseColor("#FCA5A5"));
                    badge.setBackground(makeBox("#7F1D1D", dp(8)));
                } else {
                    badge.setTextColor(Color.parseColor("#D4D4D8"));
                    badge.setBackground(makeBox("#3F3F46", dp(8)));
                }
                row.addView(badge);

                logsContainer.addView(row);
            }
        } catch (Exception ignored) {}
    }

    private void cleanNoReasonLogs() {
        try {
            JSONArray arr = new JSONArray(prefs.getString("session_logs_json", "[]"));
            JSONArray kept = new JSONArray();
            int removed = 0;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                String r = o.optString("reason", "");
                if ("No Reason".equalsIgnoreCase(r.trim())) {
                    removed++;
                } else {
                    kept.put(o);
                }
            }
            prefs.edit().putString("session_logs_json", kept.toString()).apply();
            updateTabButtonsStyle();
            renderLogsSection();
            Toast.makeText(this, removed + " 'No Reason' logs hataye gaye", Toast.LENGTH_SHORT).show();
        } catch (Exception ignored) {}
    }

    private void exportLogsToCsv() {
        try {
            JSONArray arr = new JSONArray(prefs.getString("session_logs_json", "[]"));
            if (arr.length() == 0) {
                Toast.makeText(this, "Export karne ke liye koi log nahi hai", Toast.LENGTH_SHORT).show();
                return;
            }
            File csvFile = new File(getCacheDir(), "mindful_logs.csv");
            try (FileWriter fw = new FileWriter(csvFile)) {
                fw.write("Date,Time,Reason,Planned_Min,Actual_Duration,Actual_Seconds,Status\n");
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    String reason = "\"" + o.optString("reason", "").replace("\"", "\"\"") + "\"";
                    int act = o.optInt("actualSec", 0);
                    fw.write(o.optString("date", "") + "," +
                            o.optString("time", "") + "," +
                            reason + "," +
                            o.optInt("plannedMin", 0) + "," +
                            formatMinSec(act) + "," +
                            act + "," +
                            o.optString("status", "") + "\n");
                }
            }
            Uri csvUri = Uri.parse("content://com.ansaridata.mindfullock.apkprovider/mindful_logs.csv");
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/csv");
            share.putExtra(Intent.EXTRA_STREAM, csvUri);
            share.putExtra(Intent.EXTRA_SUBJECT, "Mindful Lock Usage Logs");
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(share, "Share or Open CSV in Excel"));
        } catch (Exception e) {
            Toast.makeText(this, "CSV export failed", Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmClearLogs() {
        new AlertDialog.Builder(this)
                .setTitle("Clear All Logs?")
                .setMessage("Saari purani session history delete ho jayegi.")
                .setPositiveButton("Delete", (d, w) -> {
                    prefs.edit().putString("session_logs_json", "[]").apply();
                    updateTabButtonsStyle();
                    renderLogsSection();
                    Toast.makeText(this, "Logs cleared", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private String formatMinSec(int totalSec) {
        int m = Math.max(0, totalSec) / 60;
        int s = Math.max(0, totalSec) % 60;
        return String.format(Locale.US, "%02d:%02d", m, s);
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
