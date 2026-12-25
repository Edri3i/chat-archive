package com.edri3i.chatarchive;

import android.app.Activity;
import android.content.ContentValues;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executor;

public class MainActivity extends Activity {
    private WebView webView;
    private FrameLayout lockScreen;
    private ValueCallback<Uri[]> fileCallback;
    private boolean unlocked = false;
    private boolean promptShowing = false;
    private static final int FILE_CHOOSER = 1001;
    private static final String PREFS = "chat_archive_settings";
    private static final String KEY_BIO_LOCK = "biometric_lock";

    private SharedPreferences prefs() {
        return getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private boolean biometricLockEnabled() {
        return prefs().getBoolean(KEY_BIO_LOCK, false);
    }

    private boolean biometricAvailable() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false;
        BiometricManager manager = getSystemService(BiometricManager.class);
        if (manager == null) return false;
        int result = manager.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_STRONG
                        | BiometricManager.Authenticators.DEVICE_CREDENTIAL);
        return result == BiometricManager.BIOMETRIC_SUCCESS;
    }

    private void applyFullscreen() {
      try {
        Window window = getWindow();
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false);
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                controller.hide(WindowInsets.Type.statusBars()
                        | WindowInsets.Type.navigationBars());
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            window.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams params = window.getAttributes();
            params.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            window.setAttributes(params);
        }
      } catch (Exception ignored) {
        // Fullscreen is cosmetic; never block app startup for it.
      }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyFullscreen();
    }

    private View buildLockScreen() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setPadding(64, 64, 64, 64);
        layout.setBackgroundColor(Color.rgb(255, 248, 236));

        TextView title = new TextView(this);
        title.setText("Chat Archive");
        title.setTextSize(28);
        title.setTextColor(Color.rgb(20, 20, 20));
        title.setGravity(Gravity.CENTER);
        layout.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("برای ورود، اثر انگشت یا رمز گوشی را وارد کن");
        subtitle.setTextSize(16);
        subtitle.setTextColor(Color.rgb(111, 106, 97));
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, 24, 0, 48);
        layout.addView(subtitle);

        Button button = new Button(this);
        button.setText("ورود با اثر انگشت");
        button.setTextSize(17);
        button.setTextColor(Color.rgb(20, 20, 20));
        button.setBackgroundColor(Color.rgb(255, 210, 31));
        button.setPadding(48, 32, 48, 32);
        button.setOnClickListener(v -> showBiometricPrompt());
        layout.addView(button);
        return layout;
    }

    private void lockApp() {
        unlocked = false;
        if (webView != null) webView.setVisibility(View.INVISIBLE);
        if (lockScreen != null) lockScreen.setVisibility(View.VISIBLE);
    }

    private void unlockApp() {
        unlocked = true;
        promptShowing = false;
        if (lockScreen != null) lockScreen.setVisibility(View.GONE);
        if (webView != null) webView.setVisibility(View.VISIBLE);
        applyFullscreen();
    }

    private void showBiometricPrompt() {
        if (promptShowing || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) unlockApp();
            return;
        }
        promptShowing = true;
        Executor executor = getMainExecutor();
        BiometricPrompt prompt = new BiometricPrompt.Builder(this)
                .setTitle("ورود به Chat Archive")
                .setSubtitle("اثر انگشت یا رمز گوشی")
                .setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG
                                | BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build();
        prompt.authenticate(new CancellationSignal(), executor,
                new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(
                            BiometricPrompt.AuthenticationResult result) {
                        unlockApp();
                    }

                    @Override
                    public void onAuthenticationError(int errorCode, CharSequence errString) {
                        promptShowing = false;
                    }

                    @Override
                    public void onAuthenticationFailed() {
                        // Keep the prompt open for another try.
                    }
                });
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        applyFullscreen();

        FrameLayout root = new FrameLayout(this);
        webView = new WebView(this);
        root.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        lockScreen = new FrameLayout(this);
        lockScreen.addView(buildLockScreen(), new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        lockScreen.setVisibility(View.GONE);
        root.addView(lockScreen, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(false);
        settings.setTextZoom(100);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        webView.setBackgroundColor(Color.rgb(255, 248, 236));

        final String sharedText = getIntent() != null
                ? getIntent().getStringExtra(Intent.EXTRA_TEXT) : null;
        webView.setWebViewClient(new WebViewClient() {
            private boolean injected = false;
            @Override
            public void onPageFinished(WebView view, String url) {
                if (!injected && sharedText != null && !sharedText.isEmpty()) {
                    injected = true;
                    String escaped = sharedText
                            .replace("\\", "\\\\")
                            .replace("'", "\\'")
                            .replace("\n", "\\n")
                            .replace("\r", "");
                    view.evaluateJavascript(
                            "localStorage.setItem('chatArchivePendingShare','" + escaped + "');"
                            + "openSheet();document.getElementById('pasteText').value='"
                            + escaped + "';", null);
                }
            }
        });
        webView.addJavascriptInterface(new Bridge(), "AndroidBridge");
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                Intent intent = params.createIntent();
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                try {
                    startActivityForResult(intent, FILE_CHOOSER);
                } catch (Exception e) {
                    fileCallback = null;
                    return false;
                }
                return true;
            }
        });

        webView.loadUrl("file:///android_asset/index.html");

        if (biometricLockEnabled()) {
            lockApp();
            showBiometricPrompt();
        } else {
            unlocked = true;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyFullscreen();
        if (biometricLockEnabled() && !unlocked) {
            lockApp();
            showBiometricPrompt();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (biometricLockEnabled()) unlocked = false;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != FILE_CHOOSER || fileCallback == null) return;
        Uri[] result = null;
        if (resultCode == RESULT_OK && data != null) {
            if (data.getClipData() != null) {
                int count = data.getClipData().getItemCount();
                result = new Uri[count];
                for (int i = 0; i < count; i++) {
                    result[i] = data.getClipData().getItemAt(i).getUri();
                }
            } else if (data.getData() != null) {
                result = new Uri[]{data.getData()};
            }
        }
        fileCallback.onReceiveValue(result);
        fileCallback = null;
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    public class Bridge {
        @JavascriptInterface
        public boolean getBiometricLock() {
            return biometricLockEnabled();
        }

        @JavascriptInterface
        public boolean isBiometricAvailable() {
            return biometricAvailable();
        }

        @JavascriptInterface
        public void setBiometricLock(boolean enabled) {
            prefs().edit().putBoolean(KEY_BIO_LOCK, enabled).apply();
            if (enabled) unlocked = true;
        }

        @JavascriptInterface
        public String getClipboardText() {
            ClipboardManager clipboard =
                    (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard == null || !clipboard.hasPrimaryClip()) return "";
            ClipData clip = clipboard.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return "";
            CharSequence text = clip.getItemAt(0).coerceToText(MainActivity.this);
            return text == null ? "" : text.toString();
        }

        @JavascriptInterface
        public void saveFile(String name, String content) {
            runOnUiThread(() -> {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        ContentValues values = new ContentValues();
                        values.put(MediaStore.Downloads.DISPLAY_NAME, name);
                        values.put(MediaStore.Downloads.MIME_TYPE, "application/json");
                        Uri uri = getContentResolver().insert(
                                MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                        if (uri == null) throw new IllegalStateException("no uri");
                        try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                            out.write(content.getBytes(StandardCharsets.UTF_8));
                        }
                    } else {
                        File dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                        try (FileOutputStream out = new FileOutputStream(new File(dir, name))) {
                            out.write(content.getBytes(StandardCharsets.UTF_8));
                        }
                    }
                    Toast.makeText(MainActivity.this, "ذخیره شد: " + name, Toast.LENGTH_LONG).show();
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "ذخیره نشد: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            });
        }
    }
}
