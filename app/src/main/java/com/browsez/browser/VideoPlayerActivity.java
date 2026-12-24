package com.browsez.browser;

import android.app.PictureInPictureParams;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Rational;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * BrowseZ v2.0 In-Built Gesture Video Player.
 * Supports left-swipe Brightness, right-swipe Volume, double-tap +/-10s seek,
 * horizontal scrub, 0.5x-2.0x playback speed, Screen Lock, Fit/Fill aspect,
 * .srt Subtitles, Picture-in-Picture (PiP), Background Audio Play, and External handoff.
 */
public final class VideoPlayerActivity extends AppCompatActivity {

    public static final String EXTRA_URL = "video_url";
    public static final String EXTRA_TITLE = "video_title";

    private static final float[] SPEEDS = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f};

    private static final class SrtCue {
        final long startMs;
        final long endMs;
        final String text;
        SrtCue(long s, long e, String t) { this.startMs = s; this.endMs = e; this.text = t; }
    }

    private VideoView videoView;
    private MediaPlayer mediaPlayer;
    private LinearLayout topBar;
    private LinearLayout bottomBar;
    private TextView hudPill;
    private TextView subtitleView;
    private TextView playPauseBtn;
    private TextView speedBtn;
    private TextView lockBtn;
    private TextView aspectBtn;
    private TextView timeText;
    private SeekBar seekBar;

    private String videoUrl = "";
    private String videoTitle = "Video";
    private boolean controlsVisible = true;
    private boolean isLocked = false;
    private boolean isFillAspect = false;
    private boolean bgPlayEnabled = true;
    private int speedIndex = 2; // 1.0x
    private int gestureMode = 0; // 0=none, 1=bright, 2=vol, 3=seek
    private float downX, downY, startBright;
    private int startVol, maxVol, startPosMs;

    private final List<SrtCue> srtCues = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private AudioManager audioManager;

    private final ActivityResultLauncher<String[]> srtPicker =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) loadSrtFromUri(uri);
            });

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (videoView != null && videoView.isPlaying()) {
                int pos = videoView.getCurrentPosition();
                int dur = Math.max(1, videoView.getDuration());
                seekBar.setMax(dur);
                seekBar.setProgress(pos);
                timeText.setText(formatTime(pos) + " / " + formatTime(dur));
                updateSubtitle(pos);
            }
            handler.postDelayed(this, 350L);
        }
    };

    private final Runnable autoHide = () -> setControlsVisible(false);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        hideSystemUi();

        videoUrl = getIntent().getStringExtra(EXTRA_URL);
        String t = getIntent().getStringExtra(EXTRA_TITLE);
        if (t != null && !t.trim().isEmpty()) videoTitle = t.trim();
        if (videoUrl == null || videoUrl.trim().isEmpty()) {
            finish();
            return;
        }

        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        maxVol = audioManager != null ? audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) : 15;
        bgPlayEnabled = new Prefs(this).isBackgroundPlay();

        buildUi();
        startVideo();
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        videoView = new VideoView(this);
        FrameLayout.LayoutParams vlp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER);
        root.addView(videoView, vlp);

        // Subtitle overlay
        subtitleView = new TextView(this);
        subtitleView.setTextColor(Color.WHITE);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        subtitleView.setGravity(Gravity.CENTER);
        subtitleView.setPadding(UiDrawables.dp(this, 12), UiDrawables.dp(this, 6),
                UiDrawables.dp(this, 12), UiDrawables.dp(this, 6));
        subtitleView.setBackground(UiDrawables.roundRect(Color.argb(150, 0, 0, 0), UiDrawables.dp(this, 8), 0, 0));
        subtitleView.setVisibility(View.GONE);
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        slp.bottomMargin = UiDrawables.dp(this, 88);
        root.addView(subtitleView, slp);

        // Center HUD pill (Brightness / Volume / Seek)
        hudPill = new TextView(this);
        hudPill.setTextColor(Color.WHITE);
        hudPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        hudPill.setPadding(UiDrawables.dp(this, 18), UiDrawables.dp(this, 10),
                UiDrawables.dp(this, 18), UiDrawables.dp(this, 10));
        hudPill.setBackground(UiDrawables.roundRect(Color.argb(190, 12, 15, 22), UiDrawables.dp(this, 24),
                UiDrawables.dp(this, 1), Color.argb(38, 255, 255, 255)));
        hudPill.setVisibility(View.GONE);
        root.addView(hudPill, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        // Top Bar
        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(Color.argb(165, 5, 6, 8));
        topBar.setPadding(UiDrawables.dp(this, 12), UiDrawables.dp(this, 14),
                UiDrawables.dp(this, 12), UiDrawables.dp(this, 12));

        TextView backBtn = makeOverlayBtn("←");
        backBtn.setOnClickListener(v -> finish());
        topBar.addView(backBtn);

        TextView titleTv = new TextView(this);
        titleTv.setText(videoTitle);
        titleTv.setTextColor(Color.WHITE);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        titleTv.setSingleLine(true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = UiDrawables.dp(this, 10);
        topBar.addView(titleTv, tlp);

        TextView subBtn = makeOverlayBtn("CC");
        subBtn.setOnClickListener(v -> srtPicker.launch(new String[]{"*/*"}));
        topBar.addView(subBtn);

        TextView pipBtn = makeOverlayBtn("PiP");
        pipBtn.setOnClickListener(v -> triggerPip());
        topBar.addView(pipBtn);

        TextView extBtn = makeOverlayBtn("Ext");
        extBtn.setOnClickListener(v -> openExternalPlayer());
        topBar.addView(extBtn);

        root.addView(topBar, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        // Bottom Bar
        bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.VERTICAL);
        bottomBar.setBackgroundColor(Color.argb(175, 5, 6, 8));
        bottomBar.setPadding(UiDrawables.dp(this, 16), UiDrawables.dp(this, 10),
                UiDrawables.dp(this, 16), UiDrawables.dp(this, 16));

        seekBar = new SeekBar(this);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser && videoView != null) {
                    videoView.seekTo(progress);
                    timeText.setText(formatTime(progress) + " / " + formatTime(videoView.getDuration()));
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { handler.removeCallbacks(autoHide); }
            @Override public void onStopTrackingTouch(SeekBar sb) { scheduleAutoHide(); }
        });
        bottomBar.addView(seekBar);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = UiDrawables.dp(this, 6);

        playPauseBtn = makeOverlayBtn("Pause");
        playPauseBtn.setOnClickListener(v -> togglePlayPause());
        row.addView(playPauseBtn);

        timeText = new TextView(this);
        timeText.setText("0:00 / 0:00");
        timeText.setTextColor(Color.parseColor("#CBD5E1"));
        timeText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        LinearLayout.LayoutParams tml = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tml.leftMargin = UiDrawables.dp(this, 12);
        row.addView(timeText, tml);

        speedBtn = makeOverlayBtn("1.0x");
        speedBtn.setOnClickListener(v -> cycleSpeed());
        row.addView(speedBtn);

        aspectBtn = makeOverlayBtn("Fit");
        aspectBtn.setOnClickListener(v -> toggleAspect());
        row.addView(aspectBtn);

        TextView rotBtn = makeOverlayBtn("Rot");
        rotBtn.setOnClickListener(v -> toggleOrientation());
        row.addView(rotBtn);

        lockBtn = makeOverlayBtn("Lock");
        lockBtn.setOnClickListener(v -> toggleLock());
        row.addView(lockBtn);

        bottomBar.addView(row, rlp);
        root.addView(bottomBar, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        attachGestures(root);
        setContentView(root);
    }

    private TextView makeOverlayBtn(String label) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setPadding(UiDrawables.dp(this, 10), UiDrawables.dp(this, 8),
                UiDrawables.dp(this, 10), UiDrawables.dp(this, 8));
        tv.setClickable(true);
        return tv;
    }

    private void startVideo() {
        videoView.setVideoURI(Uri.parse(videoUrl));
        videoView.setOnPreparedListener(mp -> {
            mediaPlayer = mp;
            applyPlaybackSpeed();
            videoView.start();
            playPauseBtn.setText("Pause");
            handler.post(ticker);
            scheduleAutoHide();
        });
        videoView.setOnCompletionListener(mp -> {
            playPauseBtn.setText("Play");
            setControlsVisible(true);
        });
        videoView.setOnErrorListener((mp, what, extra) -> {
            Toast.makeText(this, "Cannot play stream natively — try External Player", Toast.LENGTH_SHORT).show();
            return true;
        });
    }

    private void attachGestures(View target) {
        GestureDetector gd = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                if (isLocked) {
                    showHud("Locked — tap Lock to unlock");
                    lockBtn.setVisibility(View.VISIBLE);
                    bottomBar.setVisibility(View.VISIBLE);
                } else {
                    setControlsVisible(!controlsVisible);
                }
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (isLocked || videoView == null) return true;
                int delta = e.getX() < target.getWidth() / 2f ? -10000 : 10000;
                int next = Math.max(0, Math.min(videoView.getDuration(), videoView.getCurrentPosition() + delta));
                videoView.seekTo(next);
                showHud(delta < 0 ? "-10s" : "+10s");
                return true;
            }
        });

        target.setOnTouchListener((v, ev) -> {
            gd.onTouchEvent(ev);
            if (isLocked) return true;
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = ev.getX();
                    downY = ev.getY();
                    gestureMode = 0;
                    WindowManager.LayoutParams lp = getWindow().getAttributes();
                    startBright = lp.screenBrightness < 0f ? 0.5f : lp.screenBrightness;
                    startVol = audioManager != null ? audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) : 5;
                    startPosMs = videoView != null ? videoView.getCurrentPosition() : 0;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = ev.getX() - downX;
                    float dy = downY - ev.getY();
                    float threshold = UiDrawables.dp(this, 18);
                    if (gestureMode == 0) {
                        if (Math.abs(dx) > threshold && Math.abs(dx) > Math.abs(dy)) {
                            gestureMode = 3;
                        } else if (Math.abs(dy) > threshold) {
                            gestureMode = downX < v.getWidth() / 2f ? 1 : 2;
                        }
                    }
                    if (gestureMode == 1) {
                        float nextB = Math.max(0.05f, Math.min(1.0f, startBright + (dy / (v.getHeight() * 0.7f))));
                        WindowManager.LayoutParams wlp = getWindow().getAttributes();
                        wlp.screenBrightness = nextB;
                        getWindow().setAttributes(wlp);
                        showHud("Brightness " + Math.round(nextB * 100) + "%");
                    } else if (gestureMode == 2 && audioManager != null) {
                        int deltaV = Math.round((dy / (v.getHeight() * 0.65f)) * maxVol);
                        int nextV = Math.max(0, Math.min(maxVol, startVol + deltaV));
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextV, 0);
                        showHud("Volume " + Math.round((nextV * 100f) / Math.max(1, maxVol)) + "%");
                    } else if (gestureMode == 3 && videoView != null) {
                        int deltaMs = Math.round((dx / Math.max(1f, v.getWidth())) * 90000f);
                        int nextPos = Math.max(0, Math.min(videoView.getDuration(), startPosMs + deltaMs));
                        videoView.seekTo(nextPos);
                        showHud(formatTime(nextPos));
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    gestureMode = 0;
                    handler.postDelayed(() -> hudPill.setVisibility(View.GONE), 700L);
                    return true;
                default:
                    return false;
            }
        });
    }

    private void showHud(String text) {
        hudPill.setText(text);
        hudPill.setVisibility(View.VISIBLE);
    }

    private void setControlsVisible(boolean show) {
        controlsVisible = show;
        int vis = show ? View.VISIBLE : View.GONE;
        topBar.setVisibility(isLocked ? View.GONE : vis);
        bottomBar.setVisibility(vis);
        if (show) scheduleAutoHide();
    }

    private void scheduleAutoHide() {
        handler.removeCallbacks(autoHide);
        handler.postDelayed(autoHide, 3500L);
    }

    private void togglePlayPause() {
        if (videoView == null) return;
        if (videoView.isPlaying()) {
            videoView.pause();
            playPauseBtn.setText("Play");
        } else {
            videoView.start();
            playPauseBtn.setText("Pause");
        }
        scheduleAutoHide();
    }

    private void cycleSpeed() {
        speedIndex = (speedIndex + 1) % SPEEDS.length;
        applyPlaybackSpeed();
        String label = SPEEDS[speedIndex] + "x";
        speedBtn.setText(label);
        showHud("Speed " + label);
        handler.postDelayed(() -> hudPill.setVisibility(View.GONE), 900L);
    }

    private void applyPlaybackSpeed() {
        if (mediaPlayer != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                PlaybackParams pp = mediaPlayer.getPlaybackParams();
                pp.setSpeed(SPEEDS[speedIndex]);
                mediaPlayer.setPlaybackParams(pp);
            } catch (Exception ignored) { }
        }
    }

    private void toggleAspect() {
        isFillAspect = !isFillAspect;
        aspectBtn.setText(isFillAspect ? "Fill" : "Fit");
        videoView.setScaleX(isFillAspect ? 1.18f : 1.0f);
        videoView.setScaleY(isFillAspect ? 1.18f : 1.0f);
        showHud(isFillAspect ? "Fill Screen" : "Fit Screen");
        handler.postDelayed(() -> hudPill.setVisibility(View.GONE), 800L);
    }

    private void toggleOrientation() {
        int cur = getResources().getConfiguration().orientation;
        setRequestedOrientation(cur == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                : ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
    }

    private void toggleLock() {
        isLocked = !isLocked;
        lockBtn.setText(isLocked ? "Unlock" : "Lock");
        topBar.setVisibility(isLocked ? View.GONE : View.VISIBLE);
        showHud(isLocked ? "Screen Locked" : "Unlocked");
        handler.postDelayed(() -> hudPill.setVisibility(View.GONE), 800L);
    }

    private void triggerPip() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                setControlsVisible(false);
                enterPictureInPictureMode(new PictureInPictureParams.Builder()
                        .setAspectRatio(new Rational(16, 9)).build());
            } catch (Exception e) {
                Toast.makeText(this, "PiP not supported on this device", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void openExternalPlayer() {
        try {
            Intent raw = new Intent(Intent.ACTION_VIEW);
            raw.setDataAndType(Uri.parse(videoUrl), "video/*");
            Intent safe = PrivacySecurityHelper.sanitizeExternalIntent(raw);
            if (safe != null) {
                startActivity(Intent.createChooser(safe, "Open video in"));
            } else {
                Toast.makeText(this, "Unsafe or invalid video link", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "No external video player found", Toast.LENGTH_SHORT).show();
        }
    }

    private void loadSrtFromUri(Uri uri) {
        srtCues.clear();
        try (InputStream is = getContentResolver().openInputStream(uri);
             BufferedReader br = new BufferedReader(new InputStreamReader(is))) {
            String line;
            long start = -1, end = -1;
            StringBuilder text = new StringBuilder();
            while ((line = br.readLine()) != null) {
                String t = line.trim();
                if (t.isEmpty()) {
                    if (start >= 0 && text.length() > 0) {
                        srtCues.add(new SrtCue(start, end, text.toString().trim()));
                    }
                    start = -1; end = -1; text.setLength(0);
                } else if (t.contains("-->")) {
                    String[] parts = t.split("-->");
                    if (parts.length == 2) {
                        start = parseSrtTime(parts[0].trim());
                        end = parseSrtTime(parts[1].trim());
                    }
                } else if (start >= 0) {
                    if (text.length() > 0) text.append("\n");
                    text.append(t.replaceAll("<[^>]+>", ""));
                }
            }
            Toast.makeText(this, "Loaded " + srtCues.size() + " subtitles", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Could not load subtitle file", Toast.LENGTH_SHORT).show();
        }
    }

    private static long parseSrtTime(String s) {
        try {
            String clean = s.replace(',', '.');
            String[] p = clean.split(":");
            long h = Long.parseLong(p[0]);
            long m = Long.parseLong(p[1]);
            String[] sec = p[2].split("\\.");
            long sc = Long.parseLong(sec[0]);
            long ms = sec.length > 1 ? Long.parseLong(sec[1]) : 0L;
            return ((h * 3600L) + (m * 60L) + sc) * 1000L + ms;
        } catch (Exception e) {
            return 0L;
        }
    }

    private void updateSubtitle(int posMs) {
        if (srtCues.isEmpty()) return;
        for (SrtCue cue : srtCues) {
            if (posMs >= cue.startMs && posMs <= cue.endMs) {
                subtitleView.setText(cue.text);
                subtitleView.setVisibility(View.VISIBLE);
                return;
            }
        }
        subtitleView.setVisibility(View.GONE);
    }

    private static String formatTime(int ms) {
        int totalSec = Math.max(0, ms / 1000);
        int m = totalSec / 60;
        int s = totalSec % 60;
        return String.format(Locale.US, "%d:%02d", m, s);
    }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (bgPlayEnabled && videoView != null && videoView.isPlaying()) {
            triggerPip();
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (videoView != null) videoView.stopPlayback();
        super.onDestroy();
    }
}
