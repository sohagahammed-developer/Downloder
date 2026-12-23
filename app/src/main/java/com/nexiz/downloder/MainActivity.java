package com.nexiz.downloder;

import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.*;
import com.yausername.ffmpeg.FFmpeg;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import java.io.*;
import java.util.regex.*;

public class MainActivity extends AppCompatActivity {
    private EditText etUrl;
    private Button btn;
    private TextView tv;
    private ProgressBar progress;
    private boolean busy, updated;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_main);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView())
                .setAppearanceLightStatusBars(true);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets s = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(s.left, s.top, s.right, s.bottom);
            return insets;
        });

        etUrl = findViewById(R.id.etUrl);
        btn = findViewById(R.id.btn);
        tv = findViewById(R.id.tv);
        progress = findViewById(R.id.progress);
        btn.setOnClickListener(v -> download());

        if (state == null) handleShare(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleShare(intent);
    }

    private void handleShare(Intent intent) {
        if (!Intent.ACTION_SEND.equals(intent.getAction())) return;
        String text = intent.getStringExtra(Intent.EXTRA_TEXT);
        if (text == null) return;
        Matcher m = Pattern.compile("https?://\\S+").matcher(text);
        if (!m.find()) return;
        if (busy) {
            Toast.makeText(this, "আগেরটা শেষ হোক", Toast.LENGTH_SHORT).show();
            return;
        }
        etUrl.setText(m.group());
        download();
    }

    private void download() {
        String url = etUrl.getText().toString().trim();
        if (url.isEmpty() || busy) return;
        busy = true;
        btn.setEnabled(false);
        btn.setAlpha(0.5f);
        progress.setIndeterminate(true);
        progress.setVisibility(View.VISIBLE);
        tv.setText("তৈরি হচ্ছে...");

        new Thread(() -> {
            String msg;
            File dir = new File(getCacheDir(), "dl_" + System.currentTimeMillis());
            try {
                ensureBinary();
                YoutubeDL.getInstance().init(getApplicationContext());
                FFmpeg.getInstance().init(getApplicationContext());
                if (!updated) {
                    try {
                        YoutubeDL.getInstance().updateYoutubeDL(
                                getApplicationContext(), YoutubeDL.UpdateChannel._STABLE);
                        updated = true;
                    } catch (Exception ignored) { }
                }

                dir.mkdirs();
                YoutubeDLRequest req = new YoutubeDLRequest(url);
                req.addOption("-f", "bv*+ba/b");
                req.addOption("--merge-output-format", "mp4");
                req.addOption("-o", dir.getAbsolutePath() + "/%(id)s.%(ext)s");
                YoutubeDL.getInstance().execute(req, null, (p, eta, line) -> {
                    runOnUiThread(() -> {
                        if (p < 0) return;
                        progress.setIndeterminate(false);
                        progress.setProgress(p.intValue());
                        tv.setText("Downloading " + p.intValue() + "%");
                    });
                    return kotlin.Unit.INSTANCE;
                });

                File[] files = dir.listFiles();
                if (files == null || files.length == 0) throw new IOException("ভিডিও পাওয়া যায়নি");
                for (File f : files) saveToGallery(f);
                msg = "✅ Saved: Movies/InstaSaver";
            } catch (Exception e) {
                android.util.Log.e("InstaSaver", "failed", e);
                msg = "❌ " + e.getMessage();
            }
            String result = msg;
            runOnUiThread(() -> {
                busy = false;
                btn.setEnabled(true);
                btn.setAlpha(1f);
                progress.setVisibility(View.GONE);
                tv.setText(result);
            });
        }).start();
    }

    private void ensureBinary() throws IOException {
        File dir = new File(getNoBackupFilesDir(), "youtubedl-android/yt-dlp");
        File bin = new File(dir, "yt-dlp");
        if (bin.length() > 0) return;
        dir.mkdirs();
        File tmp = new File(dir, "yt-dlp.tmp");
        java.net.URL u = new java.net.URL(
                "https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp");
        try (InputStream in = u.openStream(); OutputStream out = new FileOutputStream(tmp)) {
            copy(in, out);
        }
        if (!tmp.renameTo(bin)) throw new IOException("yt-dlp save হয়নি");
    }

    private void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
    }

    private void saveToGallery(File f) throws IOException {
        ContentValues cv = new ContentValues();
        cv.put(MediaStore.Video.Media.DISPLAY_NAME, f.getName());
        cv.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
        cv.put(MediaStore.Video.Media.RELATIVE_PATH,
                Environment.DIRECTORY_MOVIES + "/InstaSaver");
        Uri uri = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cv);
        if (uri == null) throw new IOException("Gallery-তে save হয়নি");
        try (InputStream in = new FileInputStream(f);
             OutputStream out = getContentResolver().openOutputStream(uri)) {
            copy(in, out);
        }
        f.delete();
    }
}