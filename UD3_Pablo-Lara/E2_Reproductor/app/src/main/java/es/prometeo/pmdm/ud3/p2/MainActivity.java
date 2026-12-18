package es.prometeo.pmdm.ud3.p2;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.res.AssetFileDescriptor;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.animation.LinearInterpolator;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {
    private static final String KEY_INDEX = "key_index";
    private static final String KEY_POS = "key_pos";

    private static class Track {
        final String title, rawName, brokenAssetName;
        Track(String title, String rawName, String brokenAssetName) {
            this.title = title; this.rawName = rawName; this.brokenAssetName = brokenAssetName;
        }
    }

    private List<Track> playlist;
    private int currentIndex = 0, savedPositionMs = 0;
    private boolean isUserSeeking = false;
    private MediaPlayer mediaPlayer;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private ObjectAnimator discAnimator;
    private TextView tvTrackCounter, tvTrackTitle, tvTime, tvErrorBanner;
    private ImageView ivDisc;
    private SeekBar seekProgress;
    private Button btnPlayPause;

    private final Runnable progressRunnable = new Runnable() {
        @Override public void run() {
            if (mediaPlayer != null && !isUserSeeking) {
                try {
                    int pos = mediaPlayer.getCurrentPosition();
                    int dur = Math.max(mediaPlayer.getDuration(), 1);
                    seekProgress.setMax(dur); seekProgress.setProgress(pos);
                    tvTime.setText(formatMmSs(pos) + " / " + formatMmSs(dur));
                    savedPositionMs = pos;
                } catch (IllegalStateException ignored) {}
            }
            handler.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        playlist = Arrays.asList(
                new Track("Pista 1", "pista1", null),
                new Track("Pista 2 (rota.mp3)", null, "rota.mp3"),
                new Track("Pista 3", "pista3", null)
        );
        tvTrackCounter = findViewById(R.id.tvTrackCounter);
        tvTrackTitle = findViewById(R.id.tvTrackTitle);
        tvTime = findViewById(R.id.tvTime);
        tvErrorBanner = findViewById(R.id.tvErrorBanner);
        ivDisc = findViewById(R.id.ivDisc);
        seekProgress = findViewById(R.id.seekProgress);
        btnPlayPause = findViewById(R.id.btnPlayPause);

        if (savedInstanceState != null) {
            currentIndex = savedInstanceState.getInt(KEY_INDEX, 0);
            savedPositionMs = savedInstanceState.getInt(KEY_POS, 0);
        }
        setupDiscAnimator();

        findViewById(R.id.btnPrev).setOnClickListener(v -> { savedPositionMs = 0; currentIndex = (currentIndex - 1 + playlist.size()) % playlist.size(); playCurrentTrack(true, playlist.size()); });
        findViewById(R.id.btnNext).setOnClickListener(v -> { savedPositionMs = 0; currentIndex = (currentIndex + 1) % playlist.size(); playCurrentTrack(true, playlist.size()); });
        btnPlayPause.setOnClickListener(v -> {
            if (mediaPlayer == null) return;
            if (mediaPlayer.isPlaying()) { mediaPlayer.pause(); savedPositionMs = mediaPlayer.getCurrentPosition(); btnPlayPause.setText("Reproducir"); updateDiscRotation(false); }
            else { mediaPlayer.start(); btnPlayPause.setText("Pausar"); updateDiscRotation(true); }
        });

        seekProgress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean u) { if (u) tvTime.setText(formatMmSs(p) + " / " + formatMmSs(seekProgress.getMax())); }
            @Override public void onStartTrackingTouch(SeekBar sb) { isUserSeeking = true; }
            @Override public void onStopTrackingTouch(SeekBar sb) { isUserSeeking = false; if (mediaPlayer != null) { mediaPlayer.seekTo(seekProgress.getProgress()); savedPositionMs = seekProgress.getProgress(); } }
        });

        playCurrentTrack(true, playlist.size());
        handler.post(progressRunnable);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        int pos = savedPositionMs;
        if (mediaPlayer != null) { try { pos = mediaPlayer.getCurrentPosition(); } catch (IllegalStateException ignored) {} }
        outState.putInt(KEY_INDEX, currentIndex); outState.putInt(KEY_POS, pos);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(progressRunnable);
        if (discAnimator != null) discAnimator.cancel();
        releasePlayer();
    }

    private void playCurrentTrack(boolean autoStart, int attemptsLeft) {
        if (attemptsLeft <= 0) { updateDiscRotation(false); tvErrorBanner.setText("No hay pistas válidas en res/raw/ todavía."); return; }
        Track track = playlist.get(currentIndex);
        tvTrackCounter.setText((currentIndex + 1) + "/" + playlist.size());
        tvTrackTitle.setText(track.title);
        releasePlayer();
        try {
            MediaPlayer mp = new MediaPlayer();
            if (track.brokenAssetName != null) {
                AssetFileDescriptor afd = getAssets().openFd(track.brokenAssetName);
                mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                afd.close();
            } else {
                int rawId = getResources().getIdentifier(track.rawName, "raw", getPackageName());
                if (rawId == 0) throw new IllegalStateException("No existe " + track.rawName);
                AssetFileDescriptor afd = getResources().openRawResourceFd(rawId);
                mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                afd.close();
            }
            mp.setOnErrorListener((p, what, extra) -> { handleBrokenTrack("Error en " + track.title + ". Saltando...", attemptsLeft); return true; });
            mp.setOnCompletionListener(p -> { savedPositionMs = 0; currentIndex = (currentIndex + 1) % playlist.size(); playCurrentTrack(true, playlist.size()); });
            mp.prepare();
            if (savedPositionMs > 0 && savedPositionMs < mp.getDuration()) mp.seekTo(savedPositionMs);
            seekProgress.setMax(Math.max(mp.getDuration(), 1)); seekProgress.setProgress(savedPositionMs);
            tvTime.setText(formatMmSs(savedPositionMs) + " / " + formatMmSs(mp.getDuration()));
            mediaPlayer = mp; tvErrorBanner.setText("");
            if (autoStart) { mp.start(); btnPlayPause.setText("Pausar"); updateDiscRotation(true); }
            else { btnPlayPause.setText("Reproducir"); updateDiscRotation(false); }
        } catch (Exception e) {
            handleBrokenTrack("Aviso: '" + (track.brokenAssetName != null ? track.brokenAssetName : track.rawName) + "' no encontrada. Saltando...", attemptsLeft);
        }
    }

    private void handleBrokenTrack(String msg, int attemptsLeft) {
        tvErrorBanner.setText(msg); savedPositionMs = 0; currentIndex = (currentIndex + 1) % playlist.size(); playCurrentTrack(true, attemptsLeft - 1);
    }
    private void releasePlayer() { if (mediaPlayer != null) { mediaPlayer.release(); mediaPlayer = null; } }
    private void setupDiscAnimator() {
        discAnimator = ObjectAnimator.ofFloat(ivDisc, "rotation", 0f, 360f);
        discAnimator.setDuration(4000L); discAnimator.setRepeatCount(ValueAnimator.INFINITE); discAnimator.setInterpolator(new LinearInterpolator());
    }
    private void updateDiscRotation(boolean playing) {
        if (discAnimator == null) return;
        if (playing) { if (!discAnimator.isStarted()) discAnimator.start(); else if (discAnimator.isPaused()) discAnimator.resume(); }
        else { if (discAnimator.isRunning()) discAnimator.pause(); }
    }
    private String formatMmSs(int ms) {
        int s = Math.max(ms / 1000, 0);
        return String.format(Locale.getDefault(), "%d:%02d", s / 60, s % 60);
    }
}
