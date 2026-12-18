package es.prometeo.pmdm.ud3.p1;

import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.SoundPool;
import android.os.Bundle;
import android.widget.Button;
import android.widget.SeekBar;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.switchmaterial.SwitchMaterial;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {
    private SoundPool soundPool;
    private int sfx1Id = 0, sfx2Id = 0, sfx3Id = 0;
    private boolean sfx1Loaded = false, sfx2Loaded = false, sfx3Loaded = false;
    private MediaPlayer mediaPlayer;
    private boolean isMusicPlaying = false;
    private boolean musicWasPlayingBeforeStop = false;
    private int volumePercent = 80;
    private float effectRate = 1.0f;
    private boolean isMuted = false;
    private Button btnMusicToggle;
    private TextView tvVolumeLabel, tvRateLabel, tvInfo;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        btnMusicToggle = findViewById(R.id.btnMusicToggle);
        tvVolumeLabel = findViewById(R.id.tvVolumeLabel);
        tvRateLabel = findViewById(R.id.tvRateLabel);
        tvInfo = findViewById(R.id.tvInfo);
        SeekBar seekVolume = findViewById(R.id.seekVolume);
        SeekBar seekRate = findViewById(R.id.seekRate);
        SwitchMaterial switchMute = findViewById(R.id.switchMute);

        updateVolumeText();
        updateRateText();

        findViewById(R.id.btnSfx1).setOnClickListener(v -> playEffect(sfx1Id, sfx1Loaded, "sfx1"));
        findViewById(R.id.btnSfx2).setOnClickListener(v -> playEffect(sfx2Id, sfx2Loaded, "sfx2"));
        findViewById(R.id.btnSfx3).setOnClickListener(v -> playEffect(sfx3Id, sfx3Loaded, "sfx3"));

        btnMusicToggle.setOnClickListener(v -> {
            if (mediaPlayer == null) {
                tvInfo.setText("Falta musica_fondo en res/raw/");
                return;
            }
            if (mediaPlayer.isPlaying()) {
                mediaPlayer.pause();
                isMusicPlaying = false;
                btnMusicToggle.setText("Reproducir música");
            } else {
                mediaPlayer.start();
                isMusicPlaying = true;
                btnMusicToggle.setText("Pausar música");
            }
        });

        seekVolume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean u) { volumePercent = p; updateVolumeText(); applyAudioLevels(); }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });

        seekRate.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean u) { effectRate = (p + 5) / 10f; updateRateText(); }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });

        switchMute.setOnCheckedChangeListener((b, isChecked) -> { isMuted = isChecked; applyAudioLevels(); });
    }

    @Override
    protected void onStart() {
        super.onStart();
        initAudioResources();
        if (musicWasPlayingBeforeStop && mediaPlayer != null) {
            mediaPlayer.start();
            isMusicPlaying = true;
            btnMusicToggle.setText("Pausar música");
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        musicWasPlayingBeforeStop = (mediaPlayer != null && mediaPlayer.isPlaying()) || isMusicPlaying;
        releaseAudioResources();
    }

    private int getRawId(String name) {
        return getResources().getIdentifier(name, "raw", getPackageName());
    }

    private void initAudioResources() {
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        soundPool = new SoundPool.Builder().setMaxStreams(6).setAudioAttributes(attrs).build();
        soundPool.setOnLoadCompleteListener((pool, sampleId, status) -> {
            if (status == 0) {
                if (sampleId == sfx1Id) sfx1Loaded = true;
                else if (sampleId == sfx2Id) sfx2Loaded = true;
                else if (sampleId == sfx3Id) sfx3Loaded = true;
            }
        });
        int r1 = getRawId("sfx1"), r2 = getRawId("sfx2"), r3 = getRawId("sfx3");
        if (r1 != 0) sfx1Id = soundPool.load(this, r1, 1);
        if (r2 != 0) sfx2Id = soundPool.load(this, r2, 1);
        if (r3 != 0) sfx3Id = soundPool.load(this, r3, 1);

        int rm = getRawId("musica_fondo");
        if (rm != 0) {
            mediaPlayer = MediaPlayer.create(this, rm);
            if (mediaPlayer != null) mediaPlayer.setLooping(true);
        }
        applyAudioLevels();
    }

    private void releaseAudioResources() {
        if (soundPool != null) { soundPool.release(); soundPool = null; }
        sfx1Loaded = sfx2Loaded = sfx3Loaded = false;
        if (mediaPlayer != null) { mediaPlayer.stop(); mediaPlayer.release(); mediaPlayer = null; }
        isMusicPlaying = false;
        btnMusicToggle.setText("Reproducir música");
    }

    private void playEffect(int soundId, boolean isLoaded, String name) {
        if (!isLoaded || soundId == 0 || soundPool == null) {
            tvInfo.setText("Falta " + name + " en res/raw/ (añádelo para oírlo)");
            return;
        }
        float gain = isMuted ? 0f : (volumePercent / 100f);
        soundPool.play(soundId, gain, gain, 1, 0, effectRate);
        tvInfo.setText("Reproduciendo " + name);
    }

    private void applyAudioLevels() {
        float gain = isMuted ? 0f : (volumePercent / 100f);
        if (mediaPlayer != null) mediaPlayer.setVolume(gain, gain);
    }

    private void updateVolumeText() { tvVolumeLabel.setText("Volumen: " + volumePercent + "%"); }
    private void updateRateText() { tvRateLabel.setText(String.format(Locale.getDefault(), "Velocidad efectos: %.1fx", effectRate)); }
}
