package com.beats.studio;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Insets;
import android.media.AudioManager;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Hosts the Beats screens (assets/www) and gives them the microphone, file picking,
 * saving to the Music folder and sharing. Only files inside the app are ever loaded.
 */
public class MainActivity extends Activity {

    private static final String HOST = "appassets.androidplatform.net";
    private static final int REQUEST_MIC = 1;
    private static final int REQUEST_FILE = 2;
    private static final int REQUEST_STORAGE = 3;

    private WebView web;
    private PermissionRequest pendingMic;
    private ValueCallback<Uri[]> pendingFile;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(11, 9, 16));
        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(11, 9, 16));
        root.addView(web, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);

        // Keep the app clear of the status bar, navigation bar and keyboard on new Android versions.
        if (Build.VERSION.SDK_INT >= 35) {
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return WindowInsets.CONSUMED;
            });
        }

        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setTextZoom(100);

        web.addJavascriptInterface(new Bridge(), "BeatsNative");
        web.setWebViewClient(new LocalClient());
        web.setWebChromeClient(new Chrome());
        web.loadUrl("https://" + HOST + "/index.html");
    }

    /** Serves the app's own files and blocks everything else. */
    private class LocalClient extends WebViewClient {
        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            Uri url = request.getUrl();
            String scheme = url.getScheme();
            if (!"http".equals(scheme) && !"https".equals(scheme)) return null; // blob: and data:
            String path = url.getPath();
            if (HOST.equals(url.getHost()) && path != null && !path.contains("..")) {
                try {
                    InputStream in = getAssets().open("www" + path);
                    String type = path.endsWith(".js") ? "application/javascript"
                            : path.endsWith(".css") ? "text/css"
                            : path.endsWith(".html") ? "text/html" : "application/octet-stream";
                    return new WebResourceResponse(type, "UTF-8", in);
                } catch (IOException ignored) {
                    // fall through to "not found"
                }
            }
            WebResourceResponse missing = new WebResourceResponse("text/plain", "UTF-8",
                    new ByteArrayInputStream(new byte[0]));
            missing.setStatusCodeAndReasonPhrase(404, "Not found");
            return missing;
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return !HOST.equals(request.getUrl().getHost());
        }
    }

    private class Chrome extends WebChromeClient {
        @Override
        public void onPermissionRequest(PermissionRequest request) {
            runOnUiThread(() -> {
                boolean wantsMic = false;
                for (String r : request.getResources()) {
                    if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)) wantsMic = true;
                }
                if (!wantsMic || !HOST.equals(request.getOrigin().getHost())) {
                    request.deny();
                } else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    request.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                } else {
                    if (pendingMic != null) pendingMic.deny();
                    pendingMic = request;
                    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_MIC);
                }
            });
        }

        @Override
        public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
            if (pendingFile != null) pendingFile.onReceiveValue(null);
            pendingFile = callback;
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            pick.setType("audio/*");
            try {
                startActivityForResult(Intent.createChooser(pick, "Choose a sound"), REQUEST_FILE);
            } catch (ActivityNotFoundException e) {
                pendingFile = null;
                return false;
            }
            return true;
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code == REQUEST_MIC && pendingMic != null) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                pendingMic.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
            } else {
                pendingMic.deny();
            }
            pendingMic = null;
        }
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code == REQUEST_FILE && pendingFile != null) {
            Uri[] chosen = null;
            if (result == RESULT_OK && data != null && data.getData() != null) {
                chosen = new Uri[]{data.getData()};
            }
            pendingFile.onReceiveValue(chosen);
            pendingFile = null;
        }
    }

    /** Functions the screens can call. They run on a background thread. */
    private class Bridge {
        private File temp;
        private String name;
        private OutputStream out;

        @JavascriptInterface
        public synchronized void beginFile(String fileName) {
            closeQuietly();
            name = fileName.replaceAll("[\\\\/:*?\"<>|]", "").trim();
            if (name.isEmpty() || name.startsWith(".")) name = "Beats song.wav";
            temp = new File(getCacheDir(), "export.tmp");
            try {
                out = new FileOutputStream(temp);
            } catch (IOException e) {
                out = null;
            }
        }

        @JavascriptInterface
        public synchronized boolean appendFile(String base64) {
            if (out == null) return false;
            try {
                out.write(Base64.decode(base64, Base64.DEFAULT));
                return true;
            } catch (IOException | IllegalArgumentException e) {
                closeQuietly();
                return false;
            }
        }

        /** Moves the finished file to Music/Beats and returns its content address. */
        @JavascriptInterface
        public synchronized String finishFile() {
            if (out == null) return "ERR:write";
            try {
                out.close();
                out = null;
                return Build.VERSION.SDK_INT >= 29 ? saveModern() : saveOlder();
            } catch (Exception e) {
                return "ERR:write";
            } finally {
                if (temp != null) temp.delete();
            }
        }

        private String saveModern() throws IOException {
            ContentResolver resolver = getContentResolver();
            ContentValues values = new ContentValues();
            values.put(MediaStore.Audio.Media.DISPLAY_NAME, name);
            values.put(MediaStore.Audio.Media.MIME_TYPE, "audio/x-wav");
            values.put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/Beats");
            values.put(MediaStore.Audio.Media.IS_PENDING, 1);
            Uri uri = resolver.insert(
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values);
            if (uri == null) throw new IOException("no entry");
            try (OutputStream target = resolver.openOutputStream(uri)) {
                copy(temp, target);
            } catch (IOException e) {
                resolver.delete(uri, null, null);
                throw e;
            }
            values.clear();
            values.put(MediaStore.Audio.Media.IS_PENDING, 0);
            resolver.update(uri, values, null, null);
            return uri.toString();
        }

        @SuppressWarnings("deprecation")
        private String saveOlder() throws IOException, InterruptedException {
            if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                runOnUiThread(() -> requestPermissions(
                        new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQUEST_STORAGE));
                return "ERR:permission";
            }
            File folder = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "Beats");
            if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("no folder");
            String base = name.endsWith(".wav") ? name.substring(0, name.length() - 4) : name;
            File file = new File(folder, base + ".wav");
            for (int i = 2; file.exists(); i++) file = new File(folder, base + " (" + i + ").wav");
            try (OutputStream target = new FileOutputStream(file)) {
                copy(temp, target);
            }
            final Uri[] found = new Uri[1];
            CountDownLatch latch = new CountDownLatch(1);
            MediaScannerConnection.scanFile(MainActivity.this, new String[]{file.getAbsolutePath()},
                    new String[]{"audio/x-wav"}, (path, uri) -> {
                        found[0] = uri;
                        latch.countDown();
                    });
            if (!latch.await(10, TimeUnit.SECONDS) || found[0] == null) throw new IOException("not listed");
            return found[0].toString();
        }

        /** True if a saved song is still on the phone. */
        @JavascriptInterface
        public boolean exists(String address) {
            try (InputStream in = getContentResolver().openInputStream(Uri.parse(address))) {
                return in != null;
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public void share(String address) {
            Uri uri = Uri.parse(address);
            if (!"content".equals(uri.getScheme())) return;
            runOnUiThread(() -> {
                Intent send = new Intent(Intent.ACTION_SEND);
                send.setType("audio/x-wav");
                send.putExtra(Intent.EXTRA_STREAM, uri);
                send.setClipData(ClipData.newRawUri("song", uri));
                send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(Intent.createChooser(send, "Share song"));
            });
        }

        @JavascriptInterface
        public void keepAwake(boolean on) {
            runOnUiThread(() -> {
                if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            });
        }

        private void closeQuietly() {
            if (out != null) {
                try {
                    out.close();
                } catch (IOException ignored) {
                    // nothing to do
                }
                out = null;
            }
        }
    }

    private static void copy(File from, OutputStream to) throws IOException {
        if (to == null) throw new IOException("no output");
        try (InputStream in = new FileInputStream(from)) {
            byte[] buffer = new byte[64 * 1024];
            for (int n; (n = in.read(buffer)) > 0; ) to.write(buffer, 0, n);
        }
    }

    @Override
    protected void onPause() {
        web.evaluateJavascript("window.beatsPause && window.beatsPause()", null);
        super.onPause();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        web.evaluateJavascript("window.beatsBack ? window.beatsBack() : false", handled -> {
            if (!"true".equals(handled)) finish();
        });
    }

    @Override
    protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }
}
