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
    private Button tabTimerBtn;
    private Button tabLogsBtn;
    private ScrollView mainScroll;
    private LinearLayout timerPage;
    private LinearLayout logsPage;
    private int activeTab = 0;

    private TextView statusTitleText;
    private TextView statusSubText;
    private Button toggleBtn;
    private Button permBtn;

    private TextView sizeValText;
    private TextView opacityValText;

    private Button advToggleBtn;
    private LinearLayout advContainer;
    private boolean advExpanded = false;

    private Button modeBtn;
    private Button timeUpModeBtn;
    private Button bubbleReasonBtn;
    private Button skipNoReasonBtn;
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
    private final String[] minLogLabels = {"0s", "30s", "1m", "2m"};

    private final Button[] delayBtns = new Button[4];
    private final int[] delayValues = {0, 60, 120, 300};
    private final String[] delayLabels = {"0s", "1m", "2m", "5m"};

    private final Button[] colorBtns = new Button[4];
    private final String[] colorRgbs = {"CC1E3A", "18181B", "1D4ED8", "15803D"};
    private final String[] colorNames = {"Red", "Dark", "Blue", "Green"};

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
        getWindow().setStatusBarColor(Color.parseColor("#0A0A0C"));
        getWindow().setNavigationBarColor(Color.parseColor("#0A0A0C"));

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

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0A0A0C"));

        // Minimal Top Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(18), dp(18), dp(18), dp(12));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView heading = new TextView(this);
        heading.setText("Mindful Lock");
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(21f);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        titleRow.addView(heading);

        TextView verBadge = new TextView(this);
        verBadge.setText("v" + BuildConfig.VERSION_NAME);
        verBadge.setTextColor(Color.parseColor("#A1A1AA"));
        verBadge.setTextSize(11.5f);
        verBadge.setPadding(dp(8), dp(3), dp(8), dp(3));
        verBadge.setBackground(makeBox("#18181C", dp(8)));
        titleRow.addView(verBadge);
        header.addView(titleRow);

        statsText = new TextView(this);
        statsText.setTextColor(Color.parseColor("#8E8E93"));
        statsText.setTextSize(12.5f);
        statsText.setPadding(0, dp(3), 0, dp(12));
        header.addView(statsText);

        // Segmented Pill Tab Bar
        LinearLayout tabWrap = new LinearLayout(this);
        tabWrap.setOrientation(LinearLayout.HORIZONTAL);
        tabWrap.setPadding(dp(4), dp(4), dp(4), dp(4));
        tabWrap.setBackground(makeBox("#161618", dp(14)));

        tabTimerBtn = new Button(this);
        tabTimerBtn.setText("Timer");
        tabTimerBtn.setTextSize(13f);
        tabTimerBtn.setAllCaps(false);
        tabTimerBtn.setLayoutParams(new LinearLayout.LayoutParams(0, dp(34), 1f));
        tabTimerBtn.setOnClickListener(v -> switchTab(0));
        tabWrap.addView(tabTimerBtn);

        tabLogsBtn = new Button(this);
        tabLogsBtn.setText("Logs");
        tabLogsBtn.setTextSize(13f);
        tabLogsBtn.setAllCaps(false);
        tabLogsBtn.setLayoutParams(new LinearLayout.LayoutParams(0, dp(34), 1f));
        tabLogsBtn.setOnClickListener(v -> switchTab(1));
        tabWrap.addView(tabLogsBtn);

        header.addView(tabWrap);
        root.addView(header);

        // Main Scroll Area
        mainScroll = new ScrollView(this);
        mainScroll.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout scrollInner = new LinearLayout(this);
        scrollInner.setOrientation(LinearLayout.VERTICAL);
        scrollInner.setPadding(dp(18), dp(2), dp(18), dp(28));
        mainScroll.addView(scrollInner);
        root.addView(mainScroll);

        timerPage = new LinearLayout(this);
        timerPage.setOrientation(LinearLayout.VERTICAL);
        scrollInner.addView(timerPage);

        logsPage = new LinearLayout(this);
        logsPage.setOrientation(LinearLayout.VERTICAL);
        logsPage.setVisibility(View.GONE);
        scrollInner.addView(logsPage);

        buildTimerTab();
        buildLogsTab();

        setContentView(root);
        switchTab(0);
        checkForGitHubUpdate(false);
    }

    private void switchTab(int idx) {
        activeTab = idx;
        timerPage.setVisibility(idx == 0 ? View.VISIBLE : View.GONE);
        logsPage.setVisibility(idx == 1 ? View.VISIBLE : View.GONE);
        mainScroll.scrollTo(0, 0);
        updateTabButtonsStyle();
        if (idx == 1) renderLogsSection();
    }

    private void updateTabButtonsStyle() {
        int todayCnt = getFilteredLogsCount(true);
        tabTimerBtn.setText("Timer");
        tabTimerBtn.setTextColor(activeTab == 0 ? Color.BLACK : Color.parseColor("#A1A1AA"));
        tabTimerBtn.setTypeface(activeTab == 0 ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        tabTimerBtn.setBackground(activeTab == 0 ? makeBox("#FFFFFF", dp(10)) : null);

        tabLogsBtn.setText(todayCnt > 0 ? "Logs (" + todayCnt + ")" : "Logs");
        tabLogsBtn.setTextColor(activeTab == 1 ? Color.BLACK : Color.parseColor("#A1A1AA"));
        tabLogsBtn.setTypeface(activeTab == 1 ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        tabLogsBtn.setBackground(activeTab == 1 ? makeBox("#FFFFFF", dp(10)) : null);
    }

    private void buildTimerTab() {
        // 1. Minimal Status Card
        LinearLayout statusCard = makeCard();
        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout statusLabels = new LinearLayout(this);
        statusLabels.setOrientation(LinearLayout.VERTICAL);
        statusLabels.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        statusTitleText = new TextView(this);
        statusTitleText.setTextColor(Color.WHITE);
        statusTitleText.setTextSize(15f);
        statusTitleText.setTypeface(Typeface.DEFAULT_BOLD);
        statusLabels.addView(statusTitleText);

        statusSubText = new TextView(this);
        statusSubText.setTextColor(Color.parseColor("#8E8E93"));
        statusSubText.setTextSize(12f);
        statusSubText.setPadding(0, dp(2), 0, 0);
        statusLabels.addView(statusSubText);
        statusRow.addView(statusLabels);

        toggleBtn = new Button(this);
        toggleBtn.setTextSize(12.5f);
        toggleBtn.setTypeface(Typeface.DEFAULT_BOLD);
        toggleBtn.setAllCaps(false);
        toggleBtn.setPadding(dp(14), 0, dp(14), 0);
        toggleBtn.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(36)));
        toggleBtn.setOnClickListener(v -> {
            boolean next = !prefs.getBoolean("enabled", true);
            prefs.edit().putBoolean("enabled", next).apply();
            syncServiceState();
            refreshUI();
        });
        statusRow.addView(toggleBtn);
        statusCard.addView(statusRow);

        // Shown ONLY when overlay permission is missing
        permBtn = new Button(this);
        permBtn.setText("Allow Display Over Other Apps →");
        permBtn.setTextColor(Color.WHITE);
        permBtn.setTextSize(12.5f);
        permBtn.setTypeface(Typeface.DEFAULT_BOLD);
        permBtn.setAllCaps(false);
        permBtn.setBackground(makeBox("#E11D48", dp(10)));
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38));
        pLp.topMargin = dp(12);
        permBtn.setLayoutParams(pLp);
        permBtn.setOnClickListener(v -> startActivity(new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));
        statusCard.addView(permBtn);
        timerPage.addView(statusCard);

        // 2. Minimal Floating Bubble Appearance Card
        LinearLayout styleCard = makeCard();
        LinearLayout styleTop = new LinearLayout(this);
        styleTop.setOrientation(LinearLayout.HORIZONTAL);
        styleTop.setGravity(Gravity.CENTER_VERTICAL);

        TextView styleTitle = makeSectionTitle("Floating Bubble");
        styleTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        styleTop.addView(styleTitle);

        Button resetPosBtn = new Button(this);
        resetPosBtn.setText("Reset Position");
        resetPosBtn.setTextColor(Color.parseColor("#A1A1AA"));
        resetPosBtn.setTextSize(11.5f);
        resetPosBtn.setAllCaps(false);
        resetPosBtn.setPadding(dp(10), 0, dp(10), 0);
        resetPosBtn.setBackground(makeBox("#222226", dp(8)));
        resetPosBtn.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(28)));
        resetPosBtn.setOnClickListener(v -> {
            prefs.edit().putInt("bubble_x", dp(24)).putInt("bubble_y", dp(90)).apply();
            notifyStyleChanged();
            Toast.makeText(this, "Position reset", Toast.LENGTH_SHORT).show();
        });
        styleTop.addView(resetPosBtn);
        styleCard.addView(styleTop);

        // Size Row
        int initSize = prefs.getInt("bubble_size_sp", 18);
        LinearLayout sizeRow = makeLabelValRow("Size", initSize + "sp");
        sizeValText = (TextView) sizeRow.getChildAt(1);
        styleCard.addView(sizeRow);

        SeekBar sizeSeek = new SeekBar(this);
        sizeSeek.setMax(24);
        sizeSeek.setProgress(Math.max(0, Math.min(24, initSize - 12)));
        sizeSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                int sp = p + 12;
                sizeValText.setText(sp + "sp");
                prefs.edit().putInt("bubble_size_sp", sp).apply();
                notifyStyleChanged();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        styleCard.addView(sizeSeek);

        // Opacity Row
        int initOp = prefs.getInt("bubble_opacity", 80);
        LinearLayout opRow = makeLabelValRow("Opacity", initOp + "%");
        opacityValText = (TextView) opRow.getChildAt(1);
        styleCard.addView(opRow);

        SeekBar opSeek = new SeekBar(this);
        opSeek.setMax(85);
        opSeek.setProgress(Math.max(0, Math.min(85, initOp - 15)));
        opSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                int pct = p + 15;
                opacityValText.setText(pct + "%");
                prefs.edit().putInt("bubble_opacity", pct).apply();
                notifyStyleChanged();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        styleCard.addView(opSeek);

        // Color Pills
        LinearLayout colorRow = new LinearLayout(this);
        colorRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams crLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        crLp.topMargin = dp(12);
        colorRow.setLayoutParams(crLp);

        for (int i = 0; i < colorRgbs.length; i++) {
            final String rgb = colorRgbs[i];
            Button cb = new Button(this);
            cb.setText(colorNames[i]);
            cb.setTextSize(12f);
            cb.setAllCaps(false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(34), 1f);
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
        timerPage.addView(styleCard);

        // 3. Collapsible "More Settings" Button
        advToggleBtn = new Button(this);
        advToggleBtn.setText("More Settings ▾");
        advToggleBtn.setTextColor(Color.parseColor("#D4D4D8"));
        advToggleBtn.setTextSize(13f);
        advToggleBtn.setAllCaps(false);
        advToggleBtn.setBackground(makeBox("#161618", dp(14)));
        LinearLayout.LayoutParams atLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        atLp.bottomMargin = dp(12);
        advToggleBtn.setLayoutParams(atLp);
        advToggleBtn.setOnClickListener(v -> {
            advExpanded = !advExpanded;
            advContainer.setVisibility(advExpanded ? View.VISIBLE : View.GONE);
            advToggleBtn.setText(advExpanded ? "Less Settings ▴" : "More Settings ▾");
        });
        timerPage.addView(advToggleBtn);

        // Hidden Advanced Settings Container
        advContainer = new LinearLayout(this);
        advContainer.setOrientation(LinearLayout.VERTICAL);
        advContainer.setVisibility(View.GONE);
        timerPage.addView(advContainer);

        // Adv Card A: Behavior & Filters
        LinearLayout behCard = makeCard();
        behCard.addView(makeSectionTitle("Behavior & Log Rules"));

        LinearLayout twoCol1 = new LinearLayout(this);
        twoCol1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tc1 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tc1.topMargin = dp(10);
        twoCol1.setLayoutParams(tc1);

        modeBtn = new Button(this);
        modeBtn.setTextSize(12f);
        modeBtn.setAllCaps(false);
        LinearLayout.LayoutParams mbLp = new LinearLayout.LayoutParams(0, dp(36), 1f);
        mbLp.setMarginEnd(dp(4));
        modeBtn.setLayoutParams(mbLp);
        modeBtn.setOnClickListener(v -> {
            prefs.edit().putBoolean("count_up_mode", !prefs.getBoolean("count_up_mode", true)).apply();
            refreshUI();
        });
        twoCol1.addView(modeBtn);

        timeUpModeBtn = new Button(this);
        timeUpModeBtn.setTextSize(12f);
        timeUpModeBtn.setAllCaps(false);
        LinearLayout.LayoutParams tuLp = new LinearLayout.LayoutParams(0, dp(36), 1f);
        tuLp.setMarginStart(dp(4));
        timeUpModeBtn.setLayoutParams(tuLp);
        timeUpModeBtn.setOnClickListener(v -> {
            prefs.edit().putBoolean("strict_home_loop", !prefs.getBoolean("strict_home_loop", true)).apply();
            refreshUI();
        });
        twoCol1.addView(timeUpModeBtn);
        behCard.addView(twoCol1);

        LinearLayout twoCol2 = new LinearLayout(this);
        twoCol2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tc2 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tc2.topMargin = dp(8);
        twoCol2.setLayoutParams(tc2);

        bubbleReasonBtn = new Button(this);
        bubbleReasonBtn.setTextSize(12f);
        bubbleReasonBtn.setAllCaps(false);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(0, dp(36), 1f);
        brLp.setMarginEnd(dp(4));
        bubbleReasonBtn.setLayoutParams(brLp);
        bubbleReasonBtn.setOnClickListener(v -> {
            prefs.edit().putBoolean("show_reason_in_bubble", !prefs.getBoolean("show_reason_in_bubble", true)).apply();
            refreshUI();
            notifyStyleChanged();
        });
        twoCol2.addView(bubbleReasonBtn);

        skipNoReasonBtn = new Button(this);
        skipNoReasonBtn.setTextSize(12f);
        skipNoReasonBtn.setAllCaps(false);
        LinearLayout.LayoutParams snLp = new LinearLayout.LayoutParams(0, dp(36), 1f);
        snLp.setMarginStart(dp(4));
        skipNoReasonBtn.setLayoutParams(snLp);
        skipNoReasonBtn.setOnClickListener(v -> {
            prefs.edit().putBoolean("skip_no_reason_logs", !prefs.getBoolean("skip_no_reason_logs", true)).apply();
            refreshUI();
        });
        twoCol2.addView(skipNoReasonBtn);
        behCard.addView(twoCol2);

        behCard.addView(makeSmallLabel("Ask Reason After Unlock"));
        LinearLayout delayRow = new LinearLayout(this);
        delayRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < delayValues.length; i++) {
            final int sec = delayValues[i];
            Button b = new Button(this);
            b.setText(delayLabels[i]);
            b.setTextSize(12f);
            b.setAllCaps(false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(34), 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> {
                prefs.edit().putInt("prompt_delay_sec", sec).apply();
                refreshUI();
            });
            delayBtns[i] = b;
            delayRow.addView(b);
        }
        behCard.addView(delayRow);

        behCard.addView(makeSmallLabel("Minimum Session Time to Log"));
        LinearLayout minRow = new LinearLayout(this);
        minRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < minLogValues.length; i++) {
            final int sec = minLogValues[i];
            Button b = new Button(this);
            b.setText(minLogLabels[i]);
            b.setTextSize(12f);
            b.setAllCaps(false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(34), 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> {
                prefs.edit().putInt("min_log_sec", sec).apply();
                refreshUI();
            });
            minLogBtns[i] = b;
            minRow.addView(b);
        }
        behCard.addView(minRow);
        advContainer.addView(behCard);

        // Adv Card B: Reasons & Quick Minutes
        LinearLayout editCard = makeCard();
        editCard.addView(makeSectionTitle("Reasons & Minute Chips"));

        editCard.addView(makeSmallLabel("Reasons (Name:Min)"));
        reasonsInput = new EditText(this);
        reasonsInput.setText(prefs.getString("reason_presets", TimerService.DEFAULT_REASONS));
        reasonsInput.setTextColor(Color.WHITE);
        reasonsInput.setTextSize(12.5f);
        reasonsInput.setPadding(dp(10), dp(8), dp(10), dp(8));
        reasonsInput.setBackground(makeBox("#222226", dp(10)));
        editCard.addView(reasonsInput);

        Button saveReasonsBtn = new Button(this);
        saveReasonsBtn.setText("Save Reasons");
        saveReasonsBtn.setTextColor(Color.WHITE);
        saveReasonsBtn.setTextSize(12f);
        saveReasonsBtn.setAllCaps(false);
        saveReasonsBtn.setBackground(makeBox("#27272A", dp(10)));
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(34));
        srLp.topMargin = dp(6);
        saveReasonsBtn.setLayoutParams(srLp);
        saveReasonsBtn.setOnClickListener(v -> {
            String val = reasonsInput.getText().toString().trim();
            if (val.isEmpty()) val = TimerService.DEFAULT_REASONS;
            prefs.edit().putString("reason_presets", val).apply();
            reasonsInput.setText(val);
            Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show();
        });
        editCard.addView(saveReasonsBtn);

        editCard.addView(makeSmallLabel("Quick Minutes"));
        LinearLayout presetRow = new LinearLayout(this);
        presetRow.setOrientation(LinearLayout.HORIZONTAL);
        presetsInput = new EditText(this);
        presetsInput.setText(prefs.getString("preset_mins", "2, 5, 10, 15, 30"));
        presetsInput.setTextColor(Color.WHITE);
        presetsInput.setTextSize(12.5f);
        presetsInput.setPadding(dp(10), dp(6), dp(10), dp(6));
        presetsInput.setBackground(makeBox("#222226", dp(10)));
        presetsInput.setLayoutParams(new LinearLayout.LayoutParams(0, dp(36), 1.5f));
        presetRow.addView(presetsInput);

        Button savePresetBtn = new Button(this);
        savePresetBtn.setText("Save");
        savePresetBtn.setTextColor(Color.WHITE);
        savePresetBtn.setTextSize(12f);
        savePresetBtn.setAllCaps(false);
        savePresetBtn.setBackground(makeBox("#27272A", dp(10)));
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(0, dp(36), 0.5f);
        spLp.setMarginStart(dp(6));
        savePresetBtn.setLayoutParams(spLp);
        savePresetBtn.setOnClickListener(v -> {
            prefs.edit().putString("preset_mins", presetsInput.getText().toString().trim()).apply();
            Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show();
        });
        presetRow.addView(savePresetBtn);
        editCard.addView(presetRow);
        advContainer.addView(editCard);

        // Adv Card C: GitHub Updates
        LinearLayout updCard = makeCard();
        updCard.addView(makeSectionTitle("App Updates"));

        LinearLayout tokRow = new LinearLayout(this);
        tokRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        trLp.topMargin = dp(8);
        tokRow.setLayoutParams(trLp);

        ghTokenInput = new EditText(this);
        ghTokenInput.setHint("GitHub Token (private repo only)");
        ghTokenInput.setHintTextColor(Color.parseColor("#71717A"));
        ghTokenInput.setText(prefs.getString("gh_token", ""));
        ghTokenInput.setTextColor(Color.WHITE);
        ghTokenInput.setTextSize(12f);
        ghTokenInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        ghTokenInput.setPadding(dp(10), dp(6), dp(10), dp(6));
        ghTokenInput.setBackground(makeBox("#222226", dp(10)));
        ghTokenInput.setLayoutParams(new LinearLayout.LayoutParams(0, dp(36), 1.5f));
        tokRow.addView(ghTokenInput);

        Button saveTokBtn = new Button(this);
        saveTokBtn.setText("Save");
        saveTokBtn.setTextColor(Color.WHITE);
        saveTokBtn.setTextSize(12f);
        saveTokBtn.setAllCaps(false);
        saveTokBtn.setBackground(makeBox("#27272A", dp(10)));
        LinearLayout.LayoutParams tkLp = new LinearLayout.LayoutParams(0, dp(36), 0.5f);
        tkLp.setMarginStart(dp(6));
        saveTokBtn.setLayoutParams(tkLp);
        saveTokBtn.setOnClickListener(v -> {
            prefs.edit().putString("gh_token", ghTokenInput.getText().toString().trim()).apply();
            Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show();
        });
        tokRow.addView(saveTokBtn);
        updCard.addView(tokRow);

        checkUpdBtn = new Button(this);
        checkUpdBtn.setText("Check for Updates");
        checkUpdBtn.setTextColor(Color.WHITE);
        checkUpdBtn.setTextSize(12.5f);
        checkUpdBtn.setTypeface(Typeface.DEFAULT_BOLD);
        checkUpdBtn.setAllCaps(false);
        checkUpdBtn.setBackground(makeBox("#2563EB", dp(10)));
        LinearLayout.LayoutParams cuLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38));
        cuLp.topMargin = dp(8);
        checkUpdBtn.setLayoutParams(cuLp);
        checkUpdBtn.setOnClickListener(v -> checkForGitHubUpdate(true));
        updCard.addView(checkUpdBtn);
        advContainer.addView(updCard);
    }

    private void buildLogsTab() {
        // Summary Card
        LinearLayout sumCard = makeCard();
        reasonSummaryText = new TextView(this);
        reasonSummaryText.setTextColor(Color.parseColor("#E4E4E7"));
        reasonSummaryText.setTextSize(12.5f);
        reasonSummaryText.setLineSpacing(dp(3), 1f);
        sumCard.addView(reasonSummaryText);
        logsPage.addView(sumCard);

        // Filter & Action Strip
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bLp.bottomMargin = dp(10);
        bar.setLayoutParams(bLp);

        filterTodayBtn = new Button(this);
        filterTodayBtn.setText("Today");
        filterTodayBtn.setTextSize(12f);
        filterTodayBtn.setAllCaps(false);
        filterTodayBtn.setPadding(dp(12), 0, dp(12), 0);
        LinearLayout.LayoutParams ftLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(32));
        ftLp.setMarginEnd(dp(6));
        filterTodayBtn.setLayoutParams(ftLp);
        filterTodayBtn.setOnClickListener(v -> {
            showOnlyTodayLogs = true;
            renderLogsSection();
        });
        bar.addView(filterTodayBtn);

        filterAllBtn = new Button(this);
        filterAllBtn.setText("All");
        filterAllBtn.setTextSize(12f);
        filterAllBtn.setAllCaps(false);
        filterAllBtn.setPadding(dp(12), 0, dp(12), 0);
        LinearLayout.LayoutParams faLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(32));
        filterAllBtn.setLayoutParams(faLp);
        filterAllBtn.setOnClickListener(v -> {
            showOnlyTodayLogs = false;
            renderLogsSection();
        });
        bar.addView(filterAllBtn);

        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        bar.addView(spacer);

        Button exportBtn = makeMiniActionBtn("CSV", "#86EFAC", "#14532D");
        exportBtn.setOnClickListener(v -> exportLogsToCsv());
        bar.addView(exportBtn);

        Button cleanBtn = makeMiniActionBtn("Clean", "#FDE68A", "#78350F");
        cleanBtn.setOnClickListener(v -> cleanNoReasonLogs());
        bar.addView(cleanBtn);

        Button clearBtn = makeMiniActionBtn("Clear", "#FCA5A5", "#450A0A");
        clearBtn.setOnClickListener(v -> confirmClearLogs());
        bar.addView(clearBtn);

        logsPage.addView(bar);

        logsContainer = new LinearLayout(this);
        logsContainer.setOrientation(LinearLayout.VERTICAL);
        logsPage.addView(logsContainer);
    }

    private Button makeMiniActionBtn(String label, String fgHex, String bgHex) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(Color.parseColor(fgHex));
        b.setTextSize(11.5f);
        b.setAllCaps(false);
        b.setPadding(dp(10), 0, dp(10), 0);
        b.setBackground(makeBox(bgHex, dp(8)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(30));
        lp.setMarginStart(dp(5));
        b.setLayoutParams(lp);
        return b;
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
                if (!onlyToday || today.equals(o.optString("date", ""))) count++;
            }
        } catch (Exception ignored) {}
        return count;
    }

    private void refreshUI() {
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        boolean sameDay = today.equals(prefs.getString("stat_date", ""));
        int unlocks = sameDay ? prefs.getInt("stat_unlocks", 0) : 0;
        int mins = sameDay ? (prefs.getInt("stat_seconds", 0) / 60) : 0;
        statsText.setText("Today: " + unlocks + " unlocks • " + mins + "m screen time");
        updateTabButtonsStyle();

        boolean enabled = prefs.getBoolean("enabled", true);
        boolean canOverlay = Settings.canDrawOverlays(this);

        statusTitleText.setText(enabled ? "Timer Active" : "Timer Paused");
        statusSubText.setText(!canOverlay ? "Overlay permission required"
                : enabled ? "Tracking screen sessions" : "Tap button to resume");

        toggleBtn.setText(enabled ? "Active" : "Paused");
        toggleBtn.setTextColor(Color.WHITE);
        toggleBtn.setBackground(makeBox(enabled ? "#15803D" : "#27272A", dp(10)));

        permBtn.setVisibility(canOverlay ? View.GONE : View.VISIBLE);

        boolean countUp = prefs.getBoolean("count_up_mode", true);
        modeBtn.setText(countUp ? "Mode: Count Up" : "Mode: Countdown");
        modeBtn.setTextColor(Color.WHITE);
        modeBtn.setBackground(makeBox("#222226", dp(10)));

        boolean strictLoop = prefs.getBoolean("strict_home_loop", true);
        timeUpModeBtn.setText(strictLoop ? "Time Up: Home Loop" : "Time Up: Vibrate");
        timeUpModeBtn.setTextColor(Color.WHITE);
        timeUpModeBtn.setBackground(makeBox("#222226", dp(10)));

        boolean showReason = prefs.getBoolean("show_reason_in_bubble", true);
        bubbleReasonBtn.setText(showReason ? "Bubble Reason: ON" : "Bubble Reason: OFF");
        bubbleReasonBtn.setTextColor(Color.WHITE);
        bubbleReasonBtn.setBackground(makeBox("#222226", dp(10)));

        boolean skipNoReason = prefs.getBoolean("skip_no_reason_logs", true);
        skipNoReasonBtn.setText(skipNoReason ? "Skip No-Reason: ON" : "Skip No-Reason: OFF");
        skipNoReasonBtn.setTextColor(Color.WHITE);
        skipNoReasonBtn.setBackground(makeBox("#222226", dp(10)));

        String curRgb = prefs.getString("bubble_color_rgb", "CC1E3A");
        for (int i = 0; i < colorRgbs.length; i++) {
            boolean sel = colorRgbs[i].equalsIgnoreCase(curRgb);
            colorBtns[i].setTextColor(sel ? Color.BLACK : Color.WHITE);
            colorBtns[i].setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            colorBtns[i].setBackground(makeBox(sel ? "#FFFFFF" : "#" + colorRgbs[i], dp(9)));
        }

        int curDelay = prefs.getInt("prompt_delay_sec", 60);
        for (int i = 0; i < delayValues.length; i++) {
            boolean sel = delayValues[i] == curDelay;
            delayBtns[i].setTextColor(sel ? Color.BLACK : Color.WHITE);
            delayBtns[i].setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            delayBtns[i].setBackground(makeBox(sel ? "#FFFFFF" : "#222226", dp(9)));
        }

        int curMinLog = prefs.getInt("min_log_sec", 60);
        for (int i = 0; i < minLogValues.length; i++) {
            boolean sel = minLogValues[i] == curMinLog;
            minLogBtns[i].setTextColor(sel ? Color.BLACK : Color.WHITE);
            minLogBtns[i].setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            minLogBtns[i].setBackground(makeBox(sel ? "#FFFFFF" : "#222226", dp(9)));
        }
    }

    private void renderLogsSection() {
        filterTodayBtn.setTextColor(showOnlyTodayLogs ? Color.BLACK : Color.parseColor("#A1A1AA"));
        filterTodayBtn.setTypeface(showOnlyTodayLogs ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        filterTodayBtn.setBackground(makeBox(showOnlyTodayLogs ? "#FFFFFF" : "#161618", dp(9)));

        filterAllBtn.setTextColor(!showOnlyTodayLogs ? Color.BLACK : Color.parseColor("#A1A1AA"));
        filterAllBtn.setTypeface(!showOnlyTodayLogs ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        filterAllBtn.setBackground(makeBox(!showOnlyTodayLogs ? "#FFFFFF" : "#161618", dp(9)));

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
                reasonSummaryText.setText("No sessions logged today yet.");
            } else {
                StringBuilder sb = new StringBuilder();
                sb.append("Today");
                if (limitedCnt > 0) {
                    sb.append(" • On Time: ").append(onTimeCnt).append("/").append(limitedCnt);
                }
                sb.append("\n");
                for (Map.Entry<String, Integer> e : todaySecByReason.entrySet()) {
                    int m = Math.max(1, Math.round(e.getValue() / 60f));
                    int c = todayCntByReason.get(e.getKey());
                    sb.append(e.getKey()).append(" — ").append(m).append("m (").append(c).append("x)\n");
                }
                reasonSummaryText.setText(sb.toString().trim());
            }

            if (visible.isEmpty()) {
                TextView empty = new TextView(this);
                empty.setText("No logs found.");
                empty.setTextColor(Color.parseColor("#71717A"));
                empty.setTextSize(12.5f);
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(0, dp(24), 0, dp(12));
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
                row.setPadding(dp(12), dp(10), dp(12), dp(10));
                row.setBackground(makeBox("#161618", dp(12)));
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                rLp.bottomMargin = dp(7);
                row.setLayoutParams(rLp);

                LinearLayout left = new LinearLayout(this);
                left.setOrientation(LinearLayout.VERTICAL);
                left.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                TextView topLine = new TextView(this);
                topLine.setText(r);
                topLine.setTextColor(Color.WHITE);
                topLine.setTextSize(13.5f);
                topLine.setTypeface(Typeface.DEFAULT_BOLD);
                left.addView(topLine);

                TextView subLine = new TextView(this);
                String when = showOnlyTodayLogs ? t : (d + " • " + t);
                String planTxt = plan > 0 ? (" / " + plan + "m") : "";
                subLine.setText(when + "  •  " + formatMinSec(act) + planTxt);
                subLine.setTextColor(Color.parseColor("#8E8E93"));
                subLine.setTextSize(11.5f);
                subLine.setPadding(0, dp(2), 0, 0);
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
                    badge.setTextColor(Color.parseColor("#A1A1AA"));
                    badge.setBackground(makeBox("#222226", dp(8)));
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
                if ("No Reason".equalsIgnoreCase(o.optString("reason", "").trim())) {
                    removed++;
                } else {
                    kept.put(o);
                }
            }
            prefs.edit().putString("session_logs_json", kept.toString()).apply();
            updateTabButtonsStyle();
            renderLogsSection();
            Toast.makeText(this, removed + " removed", Toast.LENGTH_SHORT).show();
        } catch (Exception ignored) {}
    }

    private void exportLogsToCsv() {
        try {
            JSONArray arr = new JSONArray(prefs.getString("session_logs_json", "[]"));
            if (arr.length() == 0) {
                Toast.makeText(this, "No logs to export", Toast.LENGTH_SHORT).show();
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
            startActivity(Intent.createChooser(share, "Export CSV"));
        } catch (Exception e) {
            Toast.makeText(this, "Export failed", Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmClearLogs() {
        new AlertDialog.Builder(this)
                .setTitle("Clear All Logs?")
                .setMessage("Saari purani history delete ho jayegi.")
                .setPositiveButton("Delete", (d, w) -> {
                    prefs.edit().putString("session_logs_json", "[]").apply();
                    updateTabButtonsStyle();
                    renderLogsSection();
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
                if (!tok.isEmpty()) conn.setRequestProperty("Authorization", "Bearer " + tok);
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);

                int code = conn.getResponseCode();
                if (code != 200) {
                    if (manual) {
                        uiHandler.post(() -> {
                            checkUpdBtn.setEnabled(true);
                            checkUpdBtn.setText("Check for Updates");
                            Toast.makeText(this, "No release found (" + code + ")", Toast.LENGTH_SHORT).show();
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
                String notes = rel.optString("body", "Improvements").trim();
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
                        Toast.makeText(this, "Already on latest (v" + BuildConfig.VERSION_NAME + ")", Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception e) {
                if (manual) {
                    uiHandler.post(() -> {
                        checkUpdBtn.setEnabled(true);
                        checkUpdBtn.setText("Check for Updates");
                        Toast.makeText(this, "Check failed", Toast.LENGTH_SHORT).show();
                    });
                }
            }
        }).start();
    }

    private int parseRemoteBuildCode(String tag) {
        try {
            String clean = tag.replaceAll("[^0-9.]", "");
            String[] parts = clean.split("\\.");
            if (parts.length >= 2) return 100 + Integer.parseInt(parts[1]);
        } catch (Exception ignored) {}
        return 0;
    }

    private void showUpdateDialog(String tag, String notes, String browserUrl, String apiAssetUrl) {
        new AlertDialog.Builder(this)
                .setTitle("Update Available (" + tag + ")")
                .setMessage("Current: v" + BuildConfig.VERSION_NAME + "\n\nWhat's New:\n" + notes)
                .setPositiveButton("Update Now", (d, w) -> downloadAndInstallApk(browserUrl, apiAssetUrl))
                .setNegativeButton("Ignore", (d, w) -> prefs.edit().putString("ignored_release_tag", tag).apply())
                .show();
    }

    private void downloadAndInstallApk(String browserUrl, String apiAssetUrl) {
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(this, "Allow 'Install unknown apps' first", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName())));
            return;
        }

        checkUpdBtn.setEnabled(false);
        checkUpdBtn.setText("Downloading...");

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

    private LinearLayout makeLabelValRow(String label, String val) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(12), 0, dp(4));

        TextView l = new TextView(this);
        l.setText(label);
        l.setTextColor(Color.parseColor("#A1A1AA"));
        l.setTextSize(12.5f);
        l.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(l);

        TextView v = new TextView(this);
        v.setText(val);
        v.setTextColor(Color.WHITE);
        v.setTextSize(12.5f);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(v);
        return row;
    }

    private TextView makeSmallLabel(String txt) {
        TextView tv = new TextView(this);
        tv.setText(txt);
        tv.setTextColor(Color.parseColor("#8E8E93"));
        tv.setTextSize(11.5f);
        tv.setPadding(0, dp(10), 0, dp(5));
        return tv;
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
        card.setBackground(makeBox("#161618", dp(16)));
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
