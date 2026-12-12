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
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class TimerService extends Service {
    public static final String ACTION_REFRESH_STYLE = "com.ansaridata.mindfullock.REFRESH_STYLE";
    private static final String CHANNEL_ID = "mindful_lock_channel";
    private static final int NOTIF_ID = 101;

    private WindowManager wm;
    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private TextView bubbleView;
    private WindowManager.LayoutParams bubbleParams;
    private LinearLayout promptView;
    private TextView bannerView;

    private boolean sessionActive = false;
    private boolean promptShownThisSession = false;
    private boolean limitActive = false;
    private boolean timeUpActive = false;

    private long sessionStartMs = 0L;
    private long limitEndMs = 0L;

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
                String displayTime = countUpMode ? formatMinSec(elapsedSec) : formatMinSec(remSec);
                boolean nearEnd = remSec <= 30;
                applyBubbleAppearance(displayTime, nearEnd);
            } else if (!timeUpActive) {
                applyBubbleAppearance(formatMinSec(elapsedSec), false);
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
                applyBubbleAppearance(bubbleView.getText().toString(), false);
                try { wm.updateViewLayout(bubbleView, bubbleParams); } catch (Exception ignored) {}
            }
            return START_STICKY;
        }
        if (!sessionActive && isDeviceCurrentlyUnlocked()) {
            startSession();
        }
        return START_STICKY;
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

    private void recordSessionDuration() {
        if (sessionStartMs <= 0) return;
        int elapsedSec = (int) ((SystemClock.elapsedRealtime() - sessionStartMs) / 1000L);
        if (elapsedSec <= 0) return;
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        String savedDate = prefs.getString("stat_date", "");
        int unlocks = today.equals(savedDate) ? prefs.getInt("stat_unlocks", 1) : 1;
        int sec = today.equals(savedDate) ? prefs.getInt("stat_seconds", 0) : 0;
        prefs.edit()
                .putString("stat_date", today)
                .putInt("stat_unlocks", unlocks)
                .putInt("stat_seconds", sec + elapsedSec)
                .apply();
    }

    private void startSession() {
        if (!prefs.getBoolean("enabled", true) || !Settings.canDrawOverlays(this)) return;
        resetSession();
        sessionActive = true;
        sessionStartMs = SystemClock.elapsedRealtime();
        recordTodayUnlock();
        showBubbleOverlay();
        updateNotification("Session active (Count Up)");
        handler.post(tickRunnable);
    }

    private void resetSession() {
        if (sessionActive) {
            recordSessionDuration();
        }
        sessionActive = false;
        sessionStartMs = 0L;
        promptShownThisSession = false;
        limitActive = false;
        timeUpActive = false;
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

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        card.setBackground(makeRoundedBg("#F218181B", dp(18), "#44FFFFFF"));

        TextView title = new TextView(this);
        title.setText("⏱️ Kitne minute phone use karna hai?");
        title.setTextColor(Color.WHITE);
        title.setTextSize(15.5f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);

        LinearLayout presetsRow = new LinearLayout(this);
        presetsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(12);
        presetsRow.setLayoutParams(rowLp);

        for (int min : getCustomPresets()) {
            Button chip = new Button(this);
            chip.setText(min + "m");
            chip.setTextColor(Color.WHITE);
            chip.setTextSize(12.5f);
            chip.setAllCaps(false);
            chip.setPadding(0, dp(4), 0, dp(4));
            chip.setBackground(makeRoundedBg("#27272A", dp(12), "#3F3F46"));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, dp(38), 1f);
            clp.setMargins(dp(3), 0, dp(3), 0);
            chip.setLayoutParams(clp);
            chip.setOnClickListener(v -> startLimitMinutes(min));
            presetsRow.addView(chip);
        }
        card.addView(presetsRow);

        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams inRowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        inRowLp.topMargin = dp(10);
        inputRow.setLayoutParams(inRowLp);

        EditText input = new EditText(this);
        input.setHint("Minutes (e.g. 7)");
        input.setHintTextColor(Color.parseColor("#A1A1AA"));
        input.setTextColor(Color.WHITE);
        input.setTextSize(14f);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setPadding(dp(12), dp(8), dp(12), dp(8));
        input.setBackground(makeRoundedBg("#27272A", dp(12), "#52525B"));
        LinearLayout.LayoutParams inpLp = new LinearLayout.LayoutParams(0, dp(42), 1.3f);
        input.setLayoutParams(inpLp);
        inputRow.addView(input);

        Button startBtn = new Button(this);
        startBtn.setText("Start");
        startBtn.setTextColor(Color.WHITE);
        startBtn.setTextSize(13f);
        startBtn.setTypeface(Typeface.DEFAULT_BOLD);
        startBtn.setAllCaps(false);
        startBtn.setBackground(makeRoundedBg("#E11D48", dp(12), null));
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(0, dp(42), 0.85f);
        stLp.setMarginStart(dp(6));
        startBtn.setLayoutParams(stLp);
        startBtn.setOnClickListener(v -> {
            String raw = input.getText().toString().trim();
            int mins = 5;
            try { mins = Integer.parseInt(raw); } catch (Exception ignored) {}
            if (mins < 1) mins = 1;
            startLimitMinutes(mins);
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
            removeViewSafe(promptView);
            promptView = null;
        });
        inputRow.addView(skipBtn);

        card.addView(inputRow);
        promptView = card;

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_DIM_BEHIND,
                PixelFormat.TRANSLUCENT
        );
        lp.dimAmount = 0.45f;
        lp.gravity = Gravity.CENTER;
        lp.x = 0;
        lp.y = -dp(40);

        try {
            wm.addView(promptView, lp);
        } catch (Exception ignored) {}
    }

    private void startLimitMinutes(int minutes) {
        removeViewSafe(promptView);
        promptView = null;
        limitActive = true;
        timeUpActive = false;
        limitEndMs = SystemClock.elapsedRealtime() + (minutes * 60_000L);
        updateNotification("Limit set: +" + minutes + " min (Count Up)");
    }

    private void triggerTimeUp() {
        limitActive = false;
        timeUpActive = true;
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

        bannerView = new TextView(this);
        bannerView.setText("🛑 TIME UP! Phone Lock Karein");
        bannerView.setTextColor(Color.WHITE);
        bannerView.setTextSize(16f);
        bannerView.setTypeface(Typeface.DEFAULT_BOLD);
        bannerView.setGravity(Gravity.CENTER);
        bannerView.setPadding(dp(18), dp(14), dp(18), dp(14));
        bannerView.setBackground(makeRoundedBg("#DC2626", dp(16), "#FFFFFF"));

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
        );
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.y = dp(70);

        try {
            wm.addView(bannerView, lp);
        } catch (Exception ignored) {}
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
