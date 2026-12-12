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

import java.util.Locale;

public class TimerService extends Service {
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
    private boolean countdownActive = false;
    private boolean timeUpActive = false;

    private long sessionStartMs = 0L;
    private long countdownEndMs = 0L;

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

            if (countdownActive) {
                long remMs = countdownEndMs - now;
                if (remMs <= 0) {
                    triggerTimeUp();
                    return;
                }
                int remSec = (int) Math.ceil(remMs / 1000.0);
                updateBubbleText(formatMinSec(remSec), remSec <= 30 ? "#D97706" : "#CC1E3A");
            } else if (!timeUpActive) {
                updateBubbleText(formatMinSec(elapsedSec), "#CC1E3A");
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
            try {
                Intent home = new Intent(Intent.ACTION_MAIN);
                home.addCategory(Intent.CATEGORY_HOME);
                home.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(home);
            } catch (Exception ignored) {}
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

    private void startSession() {
        if (!prefs.getBoolean("enabled", true) || !Settings.canDrawOverlays(this)) return;
        resetSession();
        sessionActive = true;
        sessionStartMs = SystemClock.elapsedRealtime();
        showBubbleOverlay();
        updateNotification("Session active");
        handler.post(tickRunnable);
    }

    private void resetSession() {
        sessionActive = false;
        promptShownThisSession = false;
        countdownActive = false;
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
        bubbleView.setTextSize(18f);
        bubbleView.setTypeface(Typeface.DEFAULT_BOLD);
        bubbleView.setPadding(dp(12), dp(6), dp(12), dp(6));
        bubbleView.setBackground(makeRoundedBg("#CC1E3A", dp(14), "#66FFFFFF"));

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

    private void updateBubbleText(String text, String hexColor) {
        if (bubbleView == null) return;
        bubbleView.setText(text);
        bubbleView.setBackground(makeRoundedBg(hexColor, dp(14), "#66FFFFFF"));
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

        // Quick Preset Row
        LinearLayout presetsRow = new LinearLayout(this);
        presetsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(12);
        presetsRow.setLayoutParams(rowLp);

        int[] presets = {2, 5, 10, 15, 30};
        for (int min : presets) {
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
            chip.setOnClickListener(v -> startCountdownMinutes(min));
            presetsRow.addView(chip);
        }
        card.addView(presetsRow);

        // Custom Input + Start / Skip Row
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
            startCountdownMinutes(mins);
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

    private void startCountdownMinutes(int minutes) {
        removeViewSafe(promptView);
        promptView = null;
        countdownActive = true;
        timeUpActive = false;
        countdownEndMs = SystemClock.elapsedRealtime() + (minutes * 60_000L);
        updateNotification("Timer running: " + minutes + " min");
    }

    private void triggerTimeUp() {
        countdownActive = false;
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
                vib.vibrate(VibrationEffect.createOneShot(350, VibrationEffect.DEFAULT_AMPLITUDE));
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
