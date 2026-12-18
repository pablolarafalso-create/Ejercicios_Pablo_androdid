package es.prometeo.pmdm.ud3.p3;

import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MainActivity extends AppCompatActivity {
    private static final String TAG = "E3_Video";
    private static final String KEY_INDEX = "key_video_index";
    private static final String KEY_POS = "key_video_pos";

    private static class VideoEntry {
        final String title; final Uri uri, subtitleUri;
        VideoEntry(String title, Uri uri, Uri subtitleUri) { this.title = title; this.uri = uri; this.subtitleUri = subtitleUri; }
    }

    private ExoPlayer player;
    private PlayerView playerView;
    private TextView tvStatus, tvVideoTitle, tvErrorMsg;
    private Button btnRetry;
    private List<VideoEntry> videos = new ArrayList<>();
    private int currentIndex = 0;
    private long savedPositionMs = 0L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        playerView = findViewById(R.id.playerView);
        tvStatus = findViewById(R.id.tvStatus);
        tvVideoTitle = findViewById(R.id.tvVideoTitle);
        tvErrorMsg = findViewById(R.id.tvErrorMsg);
        btnRetry = findViewById(R.id.btnRetry);

        int localId = getResources().getIdentifier("video_prueba", "raw", getPackageName());
        int subId = getResources().getIdentifier("subtitulos", "raw", getPackageName());
        Uri subUri = subId != 0 ? Uri.parse("android.resource://" + getPackageName() + "/" + subId) : null;
        if (localId != 0) {
            videos.add(new VideoEntry("Local: video_prueba.mp4", Uri.parse("android.resource://" + getPackageName() + "/" + localId), subUri));
        }
        videos.add(new VideoEntry("Red: BigBuckBunny.mp4", Uri.parse("https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"), null));

        if (savedInstanceState != null) {
            currentIndex = savedInstanceState.getInt(KEY_INDEX, 0);
            savedPositionMs = savedInstanceState.getLong(KEY_POS, 0L);
        }

        findViewById(R.id.btnPrevVideo).setOnClickListener(v -> { savedPositionMs = 0L; currentIndex = (currentIndex - 1 + videos.size()) % videos.size(); bindMediaItem(0L); });
        findViewById(R.id.btnNextVideo).setOnClickListener(v -> { savedPositionMs = 0L; currentIndex = (currentIndex + 1) % videos.size(); bindMediaItem(0L); });
        btnRetry.setOnClickListener(v -> { hideError(); bindMediaItem(player != null ? player.getCurrentPosition() : savedPositionMs); });
    }

    @Override protected void onStart() { super.onStart(); initPlayer(); }
    @Override protected void onStop() { super.onStop(); if (player != null) savedPositionMs = player.getCurrentPosition(); releasePlayer(); }
    @Override protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(KEY_INDEX, currentIndex);
        outState.putLong(KEY_POS, player != null ? player.getCurrentPosition() : savedPositionMs);
    }

    private void initPlayer() {
        if (player != null) return;
        player = new ExoPlayer.Builder(this).build();
        player.addListener(new Player.Listener() {
            @Override public void onPlaybackStateChanged(int s) {
                String label = (s == Player.STATE_READY) ? "Listo" : (s == Player.STATE_ENDED ? "Terminado" : "Cargando...");
                tvStatus.setText(label); Log.d(TAG, "State=" + s + " -> " + label);
            }
            @Override public void onPlayerError(@NonNull PlaybackException e) {
                Log.e(TAG, "Error: " + e.getErrorCodeName(), e);
                tvErrorMsg.setText("No se pudo reproducir el vídeo. Revisa la conexión o el archivo.");
                tvErrorMsg.setVisibility(View.VISIBLE); btnRetry.setVisibility(View.VISIBLE);
            }
        });
        playerView.setPlayer(player);
        bindMediaItem(savedPositionMs);
    }

    private void bindMediaItem(long startPos) {
        if (player == null || videos.isEmpty()) return;
        VideoEntry entry = videos.get(currentIndex);
        tvVideoTitle.setText(entry.title); hideError(); tvStatus.setText("Cargando...");
        MediaItem.Builder b = new MediaItem.Builder().setUri(entry.uri);
        if (entry.subtitleUri != null) {
            b.setSubtitleConfigurations(Collections.singletonList(
                    new MediaItem.SubtitleConfiguration.Builder(entry.subtitleUri)
                            .setMimeType(MimeTypes.TEXT_VTT).setLanguage("es").setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()));
        }
        player.setMediaItem(b.build(), startPos); player.prepare(); player.setPlayWhenReady(true);
    }

    private void releasePlayer() { if (player != null) { player.release(); player = null; } playerView.setPlayer(null); }
    private void hideError() { tvErrorMsg.setVisibility(View.GONE); btnRetry.setVisibility(View.GONE); }
}
