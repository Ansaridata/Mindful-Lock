package com.ansaridata.mindfullock;

import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class TimerService extends Service {
    public static final String ACTION_REFRESH_STYLE = "com.ansaridata.mindfullock.REFRESH_STYLE";
    public static final String ACTION_LOG_UPDATED = "com.ansaridata.mindfullock.LOG_UPDATED";
    private static final String CHANNEL_ID = "mindful_lock_channel";
    private static final int NOTIF_ID = 101;
    public static final String DEFAULT_REASONS =
            "WhatsApp / Call:5, Payment / UPI:3, Office / Work:15, YouTube / Feeds:15, Search / Info:5, Order / Shopping:10, Maps / Travel:10, Timepass:5";

    private WindowManager wm;
    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private TextView bubbleView;
    private WindowManager.LayoutParams bubbleParams;
    private ScrollView promptView;
    private LinearLayout bannerView;

    private boolean sessionActive = false;
    private boolean promptShownThisSession = false;
    private boolean limitActive = false;
    private boolean timeUpActive = false;
    private boolean hadTimeUp = false;
    private boolean wasSkipped = false;
    private boolean extensionUsedThisSession = false;

    private String currentReason = "";
    private int plannedMinutes = 0;
    private long sessionStartMs = 0L;
    private long sessionStartWallMs = 0L;
    private long limitEndMs = 0L;

    private static class ReasonOption {
        final String label;
        final int defaultMin;

        ReasonOption(String label, int defaultMin) {
            this.label = label;
            this.defaultMin = defaultMin;
        }
    }

    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) return;
            String act = intent.getAction();
            if (Intent.ACTION_USER_PRESENT.equals(act)) {
                startSession();
            } else if (Intent.ACTION_SCREEN_OFF.equals(act)) {
                resetSession();
            }
        }
    };

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            if (!sessionActive) return;

            long now = SystemClock.elapsedRealtime();
            int elapsedSec = (int) ((now - sessionStartMs) / 1000L);
            int promptDelaySec = prefs.getInt("prompt_delay_sec", 60);
            boolean countUpMode = prefs.getBoolean("count_up_mode", true);

            if (limitActive) {
                long remMs = limitEndMs - now;
                if (remMs <= 0) {
                    triggerTimeUp();
                    return;
                }
                int remSec = (int) Math.ceil(remMs / 1000.0);
                String timePart = countUpMode ? formatMinSec(elapsedSec) : formatMinSec(remSec);
                boolean nearEnd = remSec <= 30;
                applyBubbleAppearance(buildBubbleLabel(timePart), nearEnd);
            } else if (!timeUpActive) {
                String timePart = formatMinSec(elapsedSec);
                applyBubbleAppearance(buildBubbleLabel(timePart), false);
                if (!promptShownThisSession && elapsedSec >= promptDelaySec) {
                    promptShownThisSession = true;
                    showPromptOverlay();
                }
            }

            handler.postDelayed(this, 1000L);
        }
    };

    private final Runnable homeLoopRunnable = new Runnable() {
        @Override
        public void run() {
            if (!timeUpActive || !sessionActive) return;
            if (prefs.getBoolean("strict_home_loop", true)) {
                try {
                    Intent home = new Intent(Intent.ACTION_MAIN);
                    home.addCategory(Intent.CATEGORY_HOME);
                    home.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(home);
                } catch (Exception ignored) {}
            }
            handler.postDelayed(this, 2000L);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        prefs = getSharedPreferences("mindful_prefs", MODE_PRIVATE);

        createNotificationChannel();
        startForeground(NOTIF_ID, buildNotification("Ready • Waiting for unlock"));

        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_USER_PRESENT);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(screenReceiver, filter);
        }

        if (isDeviceCurrentlyUnlocked()) {
            startSession();
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!prefs.getBoolean("enabled", true)) {
            resetSession();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (intent != null && ACTION_REFRESH_STYLE.equals(intent.getAction())) {
            if (bubbleView != null && bubbleParams != null) {
                bubbleParams.x = prefs.getInt("bubble_x", dp(24));
                bubbleParams.y = prefs.getInt("bubble_y", dp(90));
                int elapsedSec = sessionStartMs > 0 ? (int) ((SystemClock.elapsedRealtime() - sessionStartMs) / 1000L) : 0;
                applyBubbleAppearance(buildBubbleLabel(formatMinSec(elapsedSec)), false);
                try { wm.updateViewLayout(bubbleView, bubbleParams); } catch (Exception ignored) {}
            }
            return START_STICKY;
        }
        if (!sessionActive && isDeviceCurrentlyUnlocked()) {
            startSession();
        }
        return START_STICKY;
    }

    private String buildBubbleLabel(String timeStr) {
        boolean showReason = prefs.getBoolean("show_reason_in_bubble", true);
        if (!showReason || currentReason == null || currentReason.trim().isEmpty()) {
            return timeStr;
        }
        String r = currentReason.trim();
        if (r.length() > 14) {
            r = r.substring(0, 13) + "…";
        }
        return r + " • " + timeStr;
    }

    private boolean isDeviceCurrentlyUnlocked() {
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        boolean screenOn = pm != null && pm.isInteractive();
        boolean locked = km != null && km.isKeyguardLocked();
        return screenOn && !locked;
    }

    private void recordTodayUnlock() {
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        String savedDate = prefs.getString("stat_date", "");
        int unlocks = today.equals(savedDate) ? prefs.getInt("stat_unlocks", 0) : 0;
        int sec = today.equals(savedDate) ? prefs.getInt("stat_seconds", 0) : 0;
        prefs.edit()
                .putString("stat_date", today)
                .putInt("stat_unlocks", unlocks + 1)
                .putInt("stat_seconds", sec)
                .apply();
    }

    private void recordSessionDurationAndLog() {
        if (sessionStartMs <= 0) return;
        int elapsedSec = Math.max(1, (int) ((SystemClock.elapsedRealtime() - sessionStartMs) / 1000L));

        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(sessionStartWallMs));
        String timeStr = new SimpleDateFormat("HH:mm", Locale.US).format(new Date(sessionStartWallMs));

        String savedDate = prefs.getString("stat_date", "");
        int unlocks = today.equals(savedDate) ? prefs.getInt("stat_unlocks", 1) : 1;
        int sec = today.equals(savedDate) ? prefs.getInt("stat_seconds", 0) : 0;

        // Always update overall daily unlock & screen-time counters
        prefs.edit()
                .putString("stat_date", today)
                .putInt("stat_unlocks", unlocks)
                .putInt("stat_seconds", sec + elapsedSec)
                .apply();

        // Filter out short / unprompted "No Reason" clutter from detailed logs
        int minLogSec = prefs.getInt("min_log_sec", 60);
        boolean skipNoReason = prefs.getBoolean("skip_no_reason_logs", true);
        boolean hasReason = currentReason != null && !currentReason.trim().isEmpty();
        boolean hasLimit = plannedMinutes > 0;
        boolean hitTimeUp = hadTimeUp || timeUpActive;

        if (!hitTimeUp && elapsedSec < minLogSec) {
            sendBroadcast(new Intent(ACTION_LOG_UPDATED).setPackage(getPackageName()));
            return;
        }
        if (skipNoReason && !hasReason && !hasLimit && !wasSkipped && !hitTimeUp) {
            sendBroadcast(new Intent(ACTION_LOG_UPDATED).setPackage(getPackageName()));
            return;
        }

        String reasonToSave = hasReason ? currentReason.trim() : "No Reason";
        String status;
        if (wasSkipped) {
            status = "Skipped";
        } else if (hitTimeUp) {
            status = extensionUsedThisSession ? "Time Up (+2m)" : "Time Up";
        } else if (hasLimit) {
            status = extensionUsedThisSession ? "On Time (+2m)" : "On Time";
        } else {
            status = "No Limit";
        }

        try {
            JSONArray arr = new JSONArray(prefs.getString("session_logs_json", "[]"));
            JSONObject entry = new JSONObject();
            entry.put("date", today);
            entry.put("time", timeStr);
            entry.put("reason", reasonToSave);
            entry.put("plannedMin", plannedMinutes);
            entry.put("actualSec", elapsedSec);
            entry.put("status", status);
            entry.put("extended", extensionUsedThisSession);

            JSONArray nextArr = new JSONArray();
            nextArr.put(entry);
            int limit = Math.min(arr.length(), 499);
            for (int i = 0; i < limit; i++) {
                nextArr.put(arr.getJSONObject(i));
            }

            prefs.edit()
                    .putString("session_logs_json", nextArr.toString())
                    .apply();

            sendBroadcast(new Intent(ACTION_LOG_UPDATED).setPackage(getPackageName()));
        } catch (Exception ignored) {}
    }

    private void startSession() {
        if (!prefs.getBoolean("enabled", true) || !Settings.canDrawOverlays(this)) return;
        resetSession();
        sessionActive = true;
        sessionStartMs = SystemClock.elapsedRealtime();
        sessionStartWallMs = System.currentTimeMillis();
        recordTodayUnlock();
        showBubbleOverlay();
        updateNotification("Session active");
        handler.post(tickRunnable);
    }

    private void resetSession() {
        if (sessionActive) {
            recordSessionDurationAndLog();
        }
        sessionActive = false;
        sessionStartMs = 0L;
        sessionStartWallMs = 0L;
        promptShownThisSession = false;
        limitActive = false;
        timeUpActive = false;
        hadTimeUp = false;
        wasSkipped = false;
        extensionUsedThisSession = false;
        currentReason = "";
        plannedMinutes = 0;

        handler.removeCallbacks(tickRunnable);
        handler.removeCallbacks(homeLoopRunnable);
        removeViewSafe(bubbleView);
        bubbleView = null;
        removeViewSafe(promptView);
        promptView = null;
        removeViewSafe(bannerView);
        bannerView = null;
        updateNotification("Waiting for unlock");
    }

    private void showBubbleOverlay() {
        if (bubbleView != null || !Settings.canDrawOverlays(this)) return;

        bubbleView = new TextView(this);
        bubbleView.setText("00:00");
        bubbleView.setTextColor(Color.WHITE);
        bubbleView.setTypeface(Typeface.DEFAULT_BOLD);
        applyBubbleAppearance("00:00", false);

        bubbleParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
        );
        bubbleParams.gravity = Gravity.TOP | Gravity.START;
        bubbleParams.x = prefs.getInt("bubble_x", dp(24));
        bubbleParams.y = prefs.getInt("bubble_y", dp(90));

        bubbleView.setOnTouchListener(new View.OnTouchListener() {
            private int initX, initY;
            private float touchX, touchY;
            private boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initX = bubbleParams.x;
                        initY = bubbleParams.y;
                        touchX = event.getRawX();
                        touchY = event.getRawY();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (event.getRawX() - touchX);
                        int dy = (int) (event.getRawY() - touchY);
                        if (Math.abs(dx) > 10 || Math.abs(dy) > 10) moved = true;
                        bubbleParams.x = Math.max(0, initX + dx);
                        bubbleParams.y = Math.max(0, initY + dy);
                        if (bubbleView != null) {
                            try { wm.updateViewLayout(bubbleView, bubbleParams); } catch (Exception ignored) {}
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (moved) {
                            prefs.edit().putInt("bubble_x", bubbleParams.x).putInt("bubble_y", bubbleParams.y).apply();
                        } else if (!timeUpActive) {
                            showPromptOverlay();
                        }
                        return true;
                }
                return false;
            }
        });

        try {
            wm.addView(bubbleView, bubbleParams);
        } catch (Exception ignored) {}
    }

    private void applyBubbleAppearance(String text, boolean warningState) {
        if (bubbleView == null) return;
        int sizeSp = prefs.getInt("bubble_size_sp", 18);
        int opacityPct = prefs.getInt("bubble_opacity", 80);
        String baseRgb = warningState ? "D97706" : prefs.getString("bubble_color_rgb", "CC1E3A");

        int alphaInt = Math.max(25, Math.min(255, Math.round((opacityPct / 100f) * 255f)));
        String alphaHex = String.format(Locale.US, "%02X", alphaInt);
        String fillHex = "#" + alphaHex + baseRgb;

        int padH = dp(Math.max(8, Math.round(sizeSp * 0.65f)));
        int padV = dp(Math.max(4, Math.round(sizeSp * 0.35f)));
        int radius = dp(Math.max(10, Math.round(sizeSp * 0.78f)));

        bubbleView.setText(text);
        bubbleView.setTextSize((float) sizeSp);
        bubbleView.setPadding(padH, padV, padH, padV);
        bubbleView.setBackground(makeRoundedBg(fillHex, radius, "#66FFFFFF"));
    }

    private List<ReasonOption> getReasonOptions() {
        String raw = prefs.getString("reason_presets", DEFAULT_REASONS);
        List<ReasonOption> list = new ArrayList<>();
        for (String part : raw.split(",")) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) continue;
            int colon = trimmed.lastIndexOf(':');
            if (colon > 0) {
                String lbl = trimmed.substring(0, colon).trim();
                int min = 5;
                try { min = Integer.parseInt(trimmed.substring(colon + 1).trim()); } catch (Exception ignored) {}
                if (min < 1) min = 1;
                if (!lbl.isEmpty()) list.add(new ReasonOption(lbl, min));
            } else {
                list.add(new ReasonOption(trimmed, 5));
            }
        }
        if (list.isEmpty()) {
            list.add(new ReasonOption("WhatsApp / Call", 5));
            list.add(new ReasonOption("Payment / UPI", 3));
            list.add(new ReasonOption("Office / Work", 15));
            list.add(new ReasonOption("YouTube / Feeds", 15));
        }
        return list;
    }

    private int[] getCustomPresets() {
        String raw = prefs.getString("preset_mins", "2, 5, 10, 15, 30");
        List<Integer> list = new ArrayList<>();
        for (String part : raw.split(",")) {
            try {
                int v = Integer.parseInt(part.trim());
                if (v >= 1 && v <= 240) list.add(v);
            } catch (Exception ignored) {}
            if (list.size() == 5) break;
        }
        if (list.isEmpty()) return new int[]{2, 5, 10, 15, 30};
        int[] arr = new int[list.size()];
        for (int i = 0; i < list.size(); i++) arr[i] = list.get(i);
        return arr;
    }

    private void showPromptOverlay() {
        if (promptView != null || !sessionActive || !Settings.canDrawOverlays(this)) return;

        ScrollView scrollWrapper = new ScrollView(this);
        scrollWrapper.setFillViewport(true);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(makeRoundedBg("#F518181B", dp(18), "#44FFFFFF"));
        scrollWrapper.addView(card);

        TextView rTitle = new TextView(this);
        rTitle.setText("🎯 Phone kis kaam se use karna hai?");
        rTitle.setTextColor(Color.WHITE);
        rTitle.setTextSize(15f);
        rTitle.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(rTitle);

        HorizontalScrollView reasonScroll = new HorizontalScrollView(this);
        reasonScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout.LayoutParams rsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rsLp.topMargin = dp(8);
        reasonScroll.setLayoutParams(rsLp);

        LinearLayout reasonChipsRow = new LinearLayout(this);
        reasonChipsRow.setOrientation(LinearLayout.HORIZONTAL);
        reasonScroll.addView(reasonChipsRow);
        card.addView(reasonScroll);

        EditText reasonInput = new EditText(this);
        reasonInput.setHint("Ya reason likhein (e.g. Bank OTP, Ticket)...");
        reasonInput.setHintTextColor(Color.parseColor("#A1A1AA"));
        reasonInput.setTextColor(Color.WHITE);
        reasonInput.setTextSize(13.5f);
        reasonInput.setSingleLine(true);
        if (!currentReason.isEmpty()) reasonInput.setText(currentReason);
        reasonInput.setPadding(dp(12), dp(8), dp(12), dp(8));
        reasonInput.setBackground(makeRoundedBg("#27272A", dp(12), "#52525B"));
        LinearLayout.LayoutParams riLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(40));
        riLp.topMargin = dp(8);
        reasonInput.setLayoutParams(riLp);
        card.addView(reasonInput);

        TextView tTitle = new TextView(this);
        tTitle.setText("⏱️ Kitne minute use karna hai?");
        tTitle.setTextColor(Color.WHITE);
        tTitle.setTextSize(14f);
        tTitle.setTypeface(Typeface.DEFAULT_BOLD);
        tTitle.setPadding(0, dp(10), 0, 0);
        card.addView(tTitle);

        LinearLayout presetsRow = new LinearLayout(this);
        presetsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(6);
        presetsRow.setLayoutParams(rowLp);

        EditText minsInput = new EditText(this);
        minsInput.setHint("Min (e.g. 5)");
        minsInput.setHintTextColor(Color.parseColor("#A1A1AA"));
        minsInput.setTextColor(Color.WHITE);
        minsInput.setTextSize(14f);
        minsInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (plannedMinutes > 0) minsInput.setText(String.valueOf(plannedMinutes));
        minsInput.setPadding(dp(12), dp(8), dp(12), dp(8));
        minsInput.setBackground(makeRoundedBg("#27272A", dp(12), "#52525B"));

        List<ReasonOption> reasons = getReasonOptions();
        final List<Button> rBtnList = new ArrayList<>();
        for (ReasonOption opt : reasons) {
            Button rb = new Button(this);
            rb.setText(opt.label + " • " + opt.defaultMin + "m");
            rb.setTextColor(Color.WHITE);
            rb.setTextSize(12f);
            rb.setAllCaps(false);
            rb.setPadding(dp(11), dp(4), dp(11), dp(4));
            rb.setBackground(makeRoundedBg("#27272A", dp(14), "#3F3F46"));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(34));
            rlp.setMarginEnd(dp(6));
            rb.setLayoutParams(rlp);
            rb.setOnClickListener(v -> {
                reasonInput.setText(opt.label);
                minsInput.setText(String.valueOf(opt.defaultMin));
                for (Button b : rBtnList) {
                    b.setTextColor(Color.WHITE);
                    b.setBackground(makeRoundedBg("#27272A", dp(14), "#3F3F46"));
                }
                rb.setTextColor(Color.BLACK);
                rb.setBackground(makeRoundedBg("#FFFFFF", dp(14), null));
            });
            rBtnList.add(rb);
            reasonChipsRow.addView(rb);
        }

        for (int min : getCustomPresets()) {
            Button chip = new Button(this);
            chip.setText(min + "m");
            chip.setTextColor(Color.WHITE);
            chip.setTextSize(12.5f);
            chip.setAllCaps(false);
            chip.setPadding(0, dp(4), 0, dp(4));
            chip.setBackground(makeRoundedBg("#27272A", dp(12), "#3F3F46"));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, dp(36), 1f);
            clp.setMargins(dp(3), 0, dp(3), 0);
            chip.setLayoutParams(clp);
            chip.setOnClickListener(v -> {
                String rTxt = reasonInput.getText().toString().trim();
                startLimitSession(rTxt, min);
            });
            presetsRow.addView(chip);
        }
        card.addView(presetsRow);

        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams inRowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        inRowLp.topMargin = dp(8);
        inputRow.setLayoutParams(inRowLp);

        LinearLayout.LayoutParams inpLp = new LinearLayout.LayoutParams(0, dp(42), 1.25f);
        minsInput.setLayoutParams(inpLp);
        inputRow.addView(minsInput);

        Button startBtn = new Button(this);
        startBtn.setText("Start");
        startBtn.setTextColor(Color.WHITE);
        startBtn.setTextSize(13f);
        startBtn.setTypeface(Typeface.DEFAULT_BOLD);
        startBtn.setAllCaps(false);
        startBtn.setBackground(makeRoundedBg("#E11D48", dp(12), null));
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(0, dp(42), 0.9f);
        stLp.setMarginStart(dp(6));
        startBtn.setLayoutParams(stLp);
        startBtn.setOnClickListener(v -> {
            String rTxt = reasonInput.getText().toString().trim();
            String raw = minsInput.getText().toString().trim();
            int mins = 5;
            try { mins = Integer.parseInt(raw); } catch (Exception ignored) {}
            if (mins < 1) mins = 1;
            startLimitSession(rTxt, mins);
        });
        inputRow.addView(startBtn);

        Button skipBtn = new Button(this);
        skipBtn.setText("Skip");
        skipBtn.setTextColor(Color.parseColor("#D4D4D8"));
        skipBtn.setTextSize(12.5f);
        skipBtn.setAllCaps(false);
        skipBtn.setBackground(makeRoundedBg("#27272A", dp(12), "#3F3F46"));
        LinearLayout.LayoutParams skLp = new LinearLayout.LayoutParams(0, dp(42), 0.75f);
        skLp.setMarginStart(dp(6));
        skipBtn.setLayoutParams(skLp);
        skipBtn.setOnClickListener(v -> {
            String rTxt = reasonInput.getText().toString().trim();
            if (!rTxt.isEmpty()) currentReason = rTxt;
            wasSkipped = true;
            removeViewSafe(promptView);
            promptView = null;
            int elapsedSec = sessionStartMs > 0 ? (int) ((SystemClock.elapsedRealtime() - sessionStartMs) / 1000L) : 0;
            applyBubbleAppearance(buildBubbleLabel(formatMinSec(elapsedSec)), false);
        });
        inputRow.addView(skipBtn);

        card.addView(inputRow);
        promptView = scrollWrapper;

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_DIM_BEHIND,
                PixelFormat.TRANSLUCENT
        );
        lp.dimAmount = 0.45f;
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.x = 0;
        lp.y = dp(42);

        try {
            wm.addView(promptView, lp);
        } catch (Exception ignored) {}
    }

    private void startLimitSession(String reason, int minutes) {
        removeViewSafe(promptView);
        promptView = null;
        currentReason = (reason == null || reason.trim().isEmpty()) ? "General" : reason.trim();
        plannedMinutes = minutes;
        wasSkipped = false;
        limitActive = true;
        timeUpActive = false;
        limitEndMs = SystemClock.elapsedRealtime() + (minutes * 60_000L);

        int elapsedSec = sessionStartMs > 0 ? (int) ((SystemClock.elapsedRealtime() - sessionStartMs) / 1000L) : 0;
        applyBubbleAppearance(buildBubbleLabel(formatMinSec(elapsedSec)), false);
        updateNotification(currentReason + " • Limit " + minutes + "m");
    }

    private void triggerTimeUp() {
        limitActive = false;
        timeUpActive = true;
        hadTimeUp = true;
        removeViewSafe(promptView);
        promptView = null;
        removeViewSafe(bubbleView);
        bubbleView = null;

        vibrateAlert();
        showTimeUpBanner();
        updateNotification("TIME UP! Lock phone");
        handler.post(homeLoopRunnable);
    }

    private void showTimeUpBanner() {
        if (bannerView != null || !Settings.canDrawOverlays(this)) return;

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(11), dp(14), dp(11));
        row.setBackground(makeRoundedBg("#DC2626", dp(16), "#FFFFFF"));

        TextView msg = new TextView(this);
        String reasonPrefix = (!currentReason.isEmpty() && !"General".equals(currentReason))
                ? "[" + currentReason + "] " : "";
        msg.setText("🛑 " + reasonPrefix + "TIME UP! Lock Karein");
        msg.setTextColor(Color.WHITE);
        msg.setTextSize(14.5f);
        msg.setTypeface(Typeface.DEFAULT_BOLD);
        msg.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(msg);

        if (!extensionUsedThisSession) {
            Button extBtn = new Button(this);
            extBtn.setText("+2m");
            extBtn.setTextColor(Color.BLACK);
            extBtn.setTextSize(12.5f);
            extBtn.setTypeface(Typeface.DEFAULT_BOLD);
            extBtn.setAllCaps(false);
            extBtn.setPadding(dp(10), dp(4), dp(10), dp(4));
            extBtn.setBackground(makeRoundedBg("#FFFFFF", dp(12), null));
            LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(34));
            eLp.setMarginStart(dp(8));
            extBtn.setLayoutParams(eLp);
            extBtn.setOnClickListener(v -> grantTwoMinuteExtension());
            row.addView(extBtn);
        }

        bannerView = row;

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
        );
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.y = dp(64);

        try {
            wm.addView(bannerView, lp);
        } catch (Exception ignored) {}
    }

    private void grantTwoMinuteExtension() {
        if (extensionUsedThisSession || !sessionActive) return;
        extensionUsedThisSession = true;
        timeUpActive = false;
        limitActive = true;
        plannedMinutes += 2;
        limitEndMs = SystemClock.elapsedRealtime() + 120_000L;

        handler.removeCallbacks(homeLoopRunnable);
        removeViewSafe(bannerView);
        bannerView = null;
        showBubbleOverlay();
        updateNotification(currentReason + " • +2m Extra");
        handler.post(tickRunnable);
    }

    private void vibrateAlert() {
        try {
            Vibrator vib = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vib != null) {
                vib.vibrate(VibrationEffect.createOneShot(400, VibrationEffect.DEFAULT_AMPLITUDE));
            }
        } catch (Exception ignored) {}
    }

    private GradientDrawable makeRoundedBg(String fillHex, int radiusPx, String strokeHex) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(fillHex));
        gd.setCornerRadius(radiusPx);
        if (strokeHex != null) {
            gd.setStroke(dp(1), Color.parseColor(strokeHex));
        }
        return gd;
    }

    private void removeViewSafe(View v) {
        if (v != null && wm != null) {
            try { wm.removeView(v); } catch (Exception ignored) {}
        }
    }

    private String formatMinSec(int totalSec) {
        int m = Math.max(0, totalSec) / 60;
        int s = Math.max(0, totalSec) % 60;
        return String.format(Locale.US, "%02d:%02d", m, s);
    }

    private int dp(int val) {
        return Math.round(val * getResources().getDisplayMetrics().density);
    }

    private void createNotificationChannel() {
        NotificationChannel ch = new NotificationChannel(
                CHANNEL_ID, "Mindful Lock Timer", NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.createNotificationChannel(ch);
    }

    private Notification buildNotification(String text) {
        Intent openApp = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(
                this, 0, openApp, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("Mindful Lock")
                .setContentText(text)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
    }

    private void updateNotification(String text) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.notify(NOTIF_ID, buildNotification(text));
    }

    @Override
    public void onDestroy() {
        resetSession();
        try { unregisterReceiver(screenReceiver); } catch (Exception ignored) {}
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
