package es.prometeo.pmdm.ud3.p4;

import android.Manifest;
import android.content.pm.PackageManager;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {
    private MediaRecorder recorder;
    private MediaPlayer player;
    private File currentRecordingFile, lastValidNoteFile;
    private boolean isRecording = false;
    private long recordingStartMs = 0L;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView tvChrono, tvNoteInfo, tvStatusE4;
    private ProgressBar pbAmplitude;
    private Button btnRecordToggle, btnPlayLast;
    private ActivityResultLauncher<String> requestAudioPermission;

    private final Runnable tickRunnable = new Runnable() {
        @Override public void run() {
            if (isRecording && recorder != null) {
                int s = (int) ((SystemClock.elapsedRealtime() - recordingStartMs) / 1000);
                tvChrono.setText(String.format(Locale.getDefault(), "%02d:%02d", s / 60, s % 60));
                pbAmplitude.setProgress(Math.max(0, Math.min(100, (int) ((recorder.getMaxAmplitude() / 32767f) * 100f))));
                handler.postDelayed(this, 100L);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        requestAudioPermission = registerForActivityResult(new ActivityResultContracts.RequestPermission(),
                g -> { if (g) startRecordingInternal(); else tvStatusE4.setText("Permiso de micrófono denegado."); });
        tvChrono = findViewById(R.id.tvChrono); pbAmplitude = findViewById(R.id.pbAmplitude);
        btnRecordToggle = findViewById(R.id.btnRecordToggle); btnPlayLast = findViewById(R.id.btnPlayLast);
        tvNoteInfo = findViewById(R.id.tvNoteInfo); tvStatusE4 = findViewById(R.id.tvStatusE4);
        btnRecordToggle.setOnClickListener(v -> { if (isRecording) stopRecording(true); else checkPermissionAndRecord(); });
        btnPlayLast.setOnClickListener(v -> playLastNote());
    }

    @Override protected void onStop() { super.onStop(); if (isRecording) stopRecording(true); releasePlayer(); }

    private void checkPermissionAndRecord() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startRecordingInternal();
        else if (shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            new AlertDialog.Builder(this).setTitle("Permiso de micrófono").setMessage("Necesitamos acceso al micrófono para grabar tus notas de voz.")
                    .setPositiveButton("Conceder", (d, w) -> requestAudioPermission.launch(Manifest.permission.RECORD_AUDIO))
                    .setNegativeButton("Cancelar", (d, w) -> tvStatusE4.setText("Grabación cancelada.")).show();
        } else requestAudioPermission.launch(Manifest.permission.RECORD_AUDIO);
    }

    @SuppressWarnings("deprecation")
    private void startRecordingInternal() {
        releasePlayer();
        String ts = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
        File dir = getExternalFilesDir(null) != null ? getExternalFilesDir(null) : getFilesDir();
        currentRecordingFile = new File(dir, "nota_" + ts + ".m4a");
        MediaRecorder mr = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) ? new MediaRecorder(this) : new MediaRecorder();
        try {
            mr.setAudioSource(MediaRecorder.AudioSource.MIC);
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            mr.setOutputFile(currentRecordingFile.getAbsolutePath());
            mr.prepare(); mr.start();
            recorder = mr; isRecording = true; recordingStartMs = SystemClock.elapsedRealtime();
            btnRecordToggle.setText("Detener"); btnPlayLast.setEnabled(false); tvStatusE4.setText("Grabando...");
            handler.post(tickRunnable);
        } catch (Exception e) { mr.release(); recorder = null; isRecording = false; tvStatusE4.setText("Error: " + e.getMessage()); }
    }

    private void stopRecording(boolean discardIfShort) {
        if (!isRecording) return;
        handler.removeCallbacks(tickRunnable);
        long dur = SystemClock.elapsedRealtime() - recordingStartMs;
        try { if (recorder != null) recorder.stop(); } catch (RuntimeException ignored) {}
        finally { if (recorder != null) recorder.release(); recorder = null; isRecording = false; }
        btnRecordToggle.setText("Grabar"); pbAmplitude.setProgress(0); tvChrono.setText("00:00");
        File f = currentRecordingFile; currentRecordingFile = null;
        if (discardIfShort && dur < 1000L) {
            if (f != null) f.delete();
            tvStatusE4.setText("Descartada (< 1 s).");
            btnPlayLast.setEnabled(lastValidNoteFile != null && lastValidNoteFile.exists());
            return;
        }
        if (f != null && f.exists()) {
            lastValidNoteFile = f;
            tvNoteInfo.setText(String.format(Locale.getDefault(), "Última nota: %s (%.1f KB)", f.getName(), Math.max(f.length() / 1024.0, 0.1)));
            tvStatusE4.setText("Guardada correctamente."); btnPlayLast.setEnabled(true);
        }
    }

    private void playLastNote() {
        if (lastValidNoteFile == null || !lastValidNoteFile.exists()) return;
        releasePlayer();
        try {
            player = new MediaPlayer(); player.setDataSource(lastValidNoteFile.getAbsolutePath());
            player.prepare(); player.start(); player.setOnCompletionListener(mp -> releasePlayer());
            tvStatusE4.setText("Reproduciendo " + lastValidNoteFile.getName() + "...");
        } catch (Exception e) { tvStatusE4.setText("Error: " + e.getMessage()); }
    }
    private void releasePlayer() { if (player != null) { player.release(); player = null; } }
}
