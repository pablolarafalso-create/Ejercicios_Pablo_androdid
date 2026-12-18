package es.prometeo.pmdm.ud3.p5;

import android.content.ContentValues;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.util.Log;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.switchmaterial.SwitchMaterial;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {
    private static final String TAG = "E5_Imagenes";
    private Bitmap baseBitmap, currentBitmap;
    private boolean grayscale = false;
    private float brightnessOffset = 0f, contrastFactor = 1.0f;
    private ImageView ivPhoto;
    private TextView tvBrightness, tvContrast, tvBenchmarkResult;
    private ActivityResultLauncher<PickVisualMediaRequest> pickMedia;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        pickMedia = registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> { if (uri != null) loadReducedBitmap(uri); });
        ivPhoto = findViewById(R.id.ivPhoto); tvBrightness = findViewById(R.id.tvBrightness);
        tvContrast = findViewById(R.id.tvContrast); tvBenchmarkResult = findViewById(R.id.tvBenchmarkResult);
        findViewById(R.id.btnPickPhoto).setOnClickListener(v -> pickMedia.launch(new PickVisualMediaRequest.Builder().setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build()));
        ((SwitchMaterial) findViewById(R.id.switchGrayscale)).setOnCheckedChangeListener((b, c) -> { grayscale = c; renderEdits(); });
        ((SeekBar) findViewById(R.id.seekBrightness)).setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean u) { brightnessOffset = p - 100f; tvBrightness.setText("Brillo: " + (int) brightnessOffset); renderEdits(); }
            @Override public void onStartTrackingTouch(SeekBar sb) {} @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        ((SeekBar) findViewById(R.id.seekContrast)).setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean u) { contrastFactor = 0.5f + (p / 100f); tvContrast.setText(String.format(Locale.getDefault(), "Contraste: %.1fx", contrastFactor)); renderEdits(); }
            @Override public void onStartTrackingTouch(SeekBar sb) {} @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        findViewById(R.id.btnRotate90).setOnClickListener(v -> {
            if (baseBitmap == null) return;
            Matrix m = new Matrix(); m.postRotate(90f);
            baseBitmap = Bitmap.createBitmap(baseBitmap, 0, 0, baseBitmap.getWidth(), baseBitmap.getHeight(), m, true);
            renderEdits();
        });
        findViewById(R.id.btnBenchmark).setOnClickListener(v -> runFormatComparison());
        findViewById(R.id.btnSaveGallery).setOnClickListener(v -> saveToGallery());
    }

    private void loadReducedBitmap(Uri uri) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
            try (InputStream s = getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(s, null, o); }
            int maxSide = 1079, sample = 1;
            while ((o.outWidth / sample) > maxSide || (o.outHeight / sample) > maxSide) sample *= 2;
            BitmapFactory.Options d = new BitmapFactory.Options(); d.inSampleSize = sample;
            Bitmap dec;
            try (InputStream s = getContentResolver().openInputStream(uri)) { dec = BitmapFactory.decodeStream(s, null, d); }
            if (dec == null) return;
            if (dec.getWidth() > maxSide || dec.getHeight() > maxSide) {
                float r = (float) maxSide / Math.max(dec.getWidth(), dec.getHeight());
                dec = Bitmap.createScaledBitmap(dec, Math.max(1, (int) (dec.getWidth() * r)), Math.max(1, (int) (dec.getHeight() * r)), true);
            }
            Log.d(TAG, "Original=" + o.outWidth + "x" + o.outHeight + ", inSampleSize=" + sample + ", Final=" + dec.getWidth() + "x" + dec.getHeight());
            baseBitmap = dec; renderEdits();
        } catch (Exception e) { Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_SHORT).show(); }
    }

    private void renderEdits() {
        if (baseBitmap == null) return;
        Bitmap out = Bitmap.createBitmap(baseBitmap.getWidth(), baseBitmap.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        float s = contrastFactor, t = brightnessOffset;
        ColorMatrix cm = new ColorMatrix(new float[]{ s,0,0,0,t, 0,s,0,0,t, 0,0,s,0,t, 0,0,0,1,0 });
        if (grayscale) { ColorMatrix g = new ColorMatrix(); g.setSaturation(0f); cm.postConcat(g); }
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColorFilter(new ColorMatrixColorFilter(cm));
        c.drawBitmap(baseBitmap, 0f, 0f, p); currentBitmap = out; ivPhoto.setImageBitmap(out);
    }

    @SuppressWarnings("deprecation")
    private void runFormatComparison() {
        Bitmap bmp = currentBitmap != null ? currentBitmap : baseBitmap; if (bmp == null) return;
        StringBuilder sb = new StringBuilder();
        Bitmap.CompressFormat webp = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ? Bitmap.CompressFormat.WEBP_LOSSY : Bitmap.CompressFormat.WEBP;
        for (int q : new int[]{50, 80, 95}) {
            sb.append(measure("JPEG", Bitmap.CompressFormat.JPEG, q, bmp)).append("\n");
            sb.append(measure("WebP", webp, q, bmp)).append("\n");
        }
        sb.append(measure("PNG", Bitmap.CompressFormat.PNG, 100, bmp));
        Log.d(TAG, sb.toString()); tvBenchmarkResult.setText(sb.toString());
    }

    private String measure(String label, Bitmap.CompressFormat fmt, int q, Bitmap bmp) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        long t0 = SystemClock.elapsedRealtime(); bmp.compress(fmt, q, baos);
        return String.format(Locale.getDefault(), "%s (q=%d): %.1f KB en %d ms", label, q, baos.size() / 1024.0, SystemClock.elapsedRealtime() - t0);
    }

    private void saveToGallery() {
        Bitmap bmp = currentBitmap != null ? currentBitmap : baseBitmap; if (bmp == null) return;
        String name = "ud3_edit_" + System.currentTimeMillis() + ".jpg";
        ContentValues v = new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME, name); v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) { v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/UD3"); v.put(MediaStore.Images.Media.IS_PENDING, 1); }
        Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v); if (uri == null) return;
        try (OutputStream out = getContentResolver().openOutputStream(uri)) { if (out != null) bmp.compress(Bitmap.CompressFormat.JPEG, 90, out); }
        catch (Exception e) { Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_SHORT).show(); return; }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) { v.clear(); v.put(MediaStore.Images.Media.IS_PENDING, 0); getContentResolver().update(uri, v, null, null); }
        Toast.makeText(this, "Guardado en Pictures/UD3/" + name, Toast.LENGTH_SHORT).show();
    }
}
