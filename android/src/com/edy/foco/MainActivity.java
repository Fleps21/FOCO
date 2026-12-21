package com.edy.foco;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.provider.Settings;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.MediaStore;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.Window;
import android.webkit.JavascriptInterface;
import android.webkit.JsResult;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/**
 * FOCO — casca Android nativa em volta do index.html (assets).
 * Oferece ao JavaScript: voz nativa (pt-BR), vibração e salvar backup em Downloads.
 */
public class MainActivity extends Activity {

    private static final int REQ_MIC = 42;
    private static final int REQ_FILE = 43;
    private static final int REQ_NOTIF = 44;

    private WebView web;
    private View splash;
    private boolean splashGone = false;
    private final Runnable splashLeave = this::leaveSplash;
    private SpeechRecognizer recognizer;
    private boolean wantListening = false;
    private ValueCallback<Uri[]> fileCallback;
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Window w = getWindow();
        w.setStatusBarColor(Color.parseColor("#7c3aed"));
        w.setNavigationBarColor(Color.WHITE);
        w.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#f4f0ff"));

        FrameLayout root = new FrameLayout(this);
        root.addView(web, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        // Abertura nativa: roda antes mesmo de o WebView carregar,
        // para o FOCO. entrar deslizando em vez de só surgir parado.
        if (savedInstanceState == null) {
            splash = buildSplash();
            root.addView(splash, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
        }
        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);          // localStorage: onde os post-its moram
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setBuiltInZoomControls(false);
        s.setSupportZoom(false);
        s.setTextZoom(100);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setDefaultTextEncodingName("utf-8");

        web.addJavascriptInterface(new Bridge(), "FocoNative");
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(() -> {
                    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                            == PackageManager.PERMISSION_GRANTED) {
                        request.grant(request.getResources());
                    } else {
                        request.deny();
                        askMicPermission();
                    }
                });
            }

            @Override
            public boolean onJsConfirm(WebView view, String url, String message, final JsResult result) {
                new AlertDialog.Builder(MainActivity.this)
                        .setMessage(message)
                        .setPositiveButton("Sim", (d, i) -> result.confirm())
                        .setNegativeButton("Cancelar", (d, i) -> result.cancel())
                        .setOnCancelListener(d -> result.cancel())
                        .show();
                return true;
            }

            @Override
            public boolean onJsAlert(WebView view, String url, String message, final JsResult result) {
                new AlertDialog.Builder(MainActivity.this)
                        .setMessage(message)
                        .setPositiveButton("OK", (d, i) -> result.confirm())
                        .setOnCancelListener(d -> result.confirm())
                        .show();
                return true;
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                // Respeita o accept do input: image/* abre a galeria,
                // application/json abre o seletor de arquivos do backup.
                String[] accept = params.getAcceptTypes();
                boolean wantsImage = false;
                if (accept != null) {
                    for (String a : accept) {
                        if (a != null && a.startsWith("image/")) wantsImage = true;
                    }
                }
                if (wantsImage) {
                    intent.setType("image/*");
                } else {
                    intent.setType("*/*");
                    intent.putExtra(Intent.EXTRA_MIME_TYPES,
                            new String[]{"application/json", "text/plain"});
                }
                try {
                    startActivityForResult(intent, REQ_FILE);
                    return true;
                } catch (Exception e) {
                    fileCallback = null;
                    return false;
                }
            }
        });

        if (savedInstanceState != null) {
            web.restoreState(savedInstanceState);
        } else {
            web.loadUrl("file:///android_asset/index.html");
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /** Tela preta com FOCO. entrando da direita para a esquerda. */
    private View buildSplash() {
        final int screenWidth = getResources().getDisplayMetrics().widthPixels;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(Color.parseColor("#7c3aed"));
        box.setClickable(true);
        box.setOnClickListener(v -> leaveSplash());

        SpannableString word = new SpannableString("FOCO.");
        word.setSpan(new ForegroundColorSpan(Color.parseColor("#fbbf24")),
                4, 5, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView title = new TextView(this);
        title.setText(word);
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 64);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLetterSpacing(0.08f);
        title.setGravity(Gravity.CENTER);
        // Começa fora da tela, à direita, e desliza para o centro.
        title.setTranslationX(screenWidth);
        title.setAlpha(0f);
        box.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout bar = new FrameLayout(this);
        bar.setBackgroundColor(Color.parseColor("#ffffff55"));
        View fill = new View(this);
        fill.setBackgroundColor(Color.parseColor("#fbbf24"));
        fill.setPivotX(0f);
        fill.setScaleX(0f);
        bar.addView(fill, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(dp(128), dp(4));
        barParams.topMargin = dp(20);
        barParams.gravity = Gravity.CENTER_HORIZONTAL;
        box.addView(bar, barParams);

        box.post(() -> {
            title.animate().translationX(0f).alpha(1f).setDuration(750)
                    .setInterpolator(new DecelerateInterpolator(1.6f)).start();
            fill.animate().scaleX(1f).setStartDelay(350).setDuration(850).start();
        });
        main.postDelayed(splashLeave, 1450);
        return box;
    }

    private void leaveSplash() {
        if (splash == null || splashGone) return;
        splashGone = true;
        main.removeCallbacks(splashLeave);
        final int screenWidth = getResources().getDisplayMetrics().widthPixels;
        // Continua o movimento: a tela inteira sai para a esquerda.
        splash.animate().translationX(-screenWidth).setDuration(450)
                .setInterpolator(new AccelerateInterpolator(1.4f))
                .withEndAction(() -> splash.setVisibility(View.GONE))
                .start();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        web.saveState(outState);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE) {
            Uri[] result = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                result = new Uri[]{data.getData()};
            }
            if (fileCallback != null) {
                fileCallback.onReceiveValue(result);
                fileCallback = null;
            }
        }
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript(
                "window.__focoBack ? window.__focoBack() : false",
                value -> {
                    if (!"true".equals(value)) {
                        MainActivity.super.onBackPressed();
                    }
                });
    }

    @Override
    protected void onDestroy() {
        wantListening = false;
        if (recognizer != null) {
            recognizer.destroy();
            recognizer = null;
        }
        if (web != null) web.destroy();
        super.onDestroy();
    }

    /* ---------------- ponte JavaScript ---------------- */

    private class Bridge {
        @JavascriptInterface
        public void startVoice() {
            runOnUiThread(() -> {
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                        != PackageManager.PERMISSION_GRANTED) {
                    askMicPermission();
                } else {
                    beginListening();
                }
            });
        }

        @JavascriptInterface
        public void stopVoice() {
            runOnUiThread(() -> stopListening());
        }

        @JavascriptInterface
        public void haptic(int ms) {
            try {
                Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
                if (v == null) return;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createOneShot(
                            Math.max(5, Math.min(ms, 200)), VibrationEffect.DEFAULT_AMPLITUDE));
                } else {
                    v.vibrate(Math.max(5, Math.min(ms, 200)));
                }
            } catch (Exception ignored) {
            }
        }

        /** Salva o backup JSON na pasta Downloads. Retorna true se conseguiu. */
        @JavascriptInterface
        public boolean saveBackup(String json, String filename) {
            try {
                byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.Downloads.DISPLAY_NAME, filename);
                    values.put(MediaStore.Downloads.MIME_TYPE, "application/json");
                    values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                    Uri uri = getContentResolver().insert(
                            MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                    if (uri == null) return false;
                    try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                        if (out == null) return false;
                        out.write(bytes);
                    }
                    return true;
                } else {
                    File dir = Environment.getExternalStoragePublicDirectory(
                            Environment.DIRECTORY_DOWNLOADS);
                    if (!dir.exists()) dir.mkdirs();
                    try (FileOutputStream out = new FileOutputStream(new File(dir, filename))) {
                        out.write(bytes);
                    }
                    return true;
                }
            } catch (Exception e) {
                return false;
            }
        }

        /** Baixa a foto de fundo de um post-it (data URL) para a pasta Downloads. */
        @JavascriptInterface
        public boolean savePhoto(String dataUrl, String filename) {
            try {
                int comma = dataUrl.indexOf(',');
                if (comma < 0) return false;
                byte[] bytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.Downloads.DISPLAY_NAME, filename);
                    values.put(MediaStore.Downloads.MIME_TYPE, "image/jpeg");
                    values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                    Uri uri = getContentResolver().insert(
                            MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                    if (uri == null) return false;
                    try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                        if (out == null) return false;
                        out.write(bytes);
                    }
                    return true;
                } else {
                    File dir = Environment.getExternalStoragePublicDirectory(
                            Environment.DIRECTORY_DOWNLOADS);
                    if (!dir.exists()) dir.mkdirs();
                    try (FileOutputStream out = new FileOutputStream(new File(dir, filename))) {
                        out.write(bytes);
                    }
                    return true;
                }
            } catch (Exception e) {
                return false;
            }
        }

        /**
         * Abre a folha de compartilhamento com um arquivo de texto
         * (ideias .md para o Drive, agenda .ics para o Google Agenda).
         */
        @JavascriptInterface
        public boolean shareFile(String filename, String mime, String content) {
            try {
                File dir = new File(getCacheDir(), "shared");
                if (!dir.exists()) dir.mkdirs();
                File file = new File(dir, new File(filename).getName());
                try (FileOutputStream out = new FileOutputStream(file)) {
                    out.write(content.getBytes(StandardCharsets.UTF_8));
                }
                Uri uri = Uri.parse("content://" + ShareProvider.AUTHORITY
                        + "/" + Uri.encode(file.getName()));
                Intent send = new Intent(Intent.ACTION_SEND);
                send.setType(mime);
                send.putExtra(Intent.EXTRA_STREAM, uri);
                send.putExtra(Intent.EXTRA_SUBJECT, file.getName());
                send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                Intent chooser = Intent.createChooser(send, "Enviar para...");
                chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                runOnUiThread(() -> startActivity(chooser));
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        /** Agenda as notificações de lembrete. Retorna quantas ficaram. */
        @JavascriptInterface
        public int scheduleReminders(String json) {
            return ReminderReceiver.scheduleAll(MainActivity.this, json);
        }

        /**
         * Busca o update.json no endereço configurado e devolve o conteúdo
         * para o JavaScript em window.__focoUpdateResult(textoOuVazio).
         */
        @JavascriptInterface
        public void checkUpdate(String url) {
            new Thread(() -> {
                String result = "";
                HttpURLConnection conn = null;
                try {
                    conn = (HttpURLConnection) new URL(url).openConnection();
                    conn.setConnectTimeout(8000);
                    conn.setReadTimeout(8000);
                    conn.setRequestProperty("User-Agent", "foco-app");
                    if (conn.getResponseCode() == 200) {
                        StringBuilder sb = new StringBuilder();
                        try (BufferedReader reader = new BufferedReader(
                                new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                            String line;
                            while ((line = reader.readLine()) != null) sb.append(line);
                        }
                        result = sb.toString();
                    }
                } catch (Exception ignored) {
                } finally {
                    if (conn != null) conn.disconnect();
                }
                final String json = result;
                runOnUiThread(() -> web.evaluateJavascript(
                        "window.__focoUpdateResult && window.__focoUpdateResult("
                                + JSONObject.quote(json) + ")", null));
            }).start();
        }

        /**
         * Baixa o APK novo e abre o instalador.
         * Retorna "baixando", "permissao" (precisa liberar instalação) ou "erro".
         */
        @JavascriptInterface
        public String downloadAndInstall(String url) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                        && !getPackageManager().canRequestPackageInstalls()) {
                    Intent settings = new Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + getPackageName()));
                    runOnUiThread(() -> startActivity(settings));
                    return "permissao";
                }
                if (url.endsWith(".b64")) {
                    // APK publicado como texto base64 no repositório:
                    // baixa, decodifica e abre o instalador.
                    new Thread(() -> {
                        HttpURLConnection conn = null;
                        try {
                            conn = (HttpURLConnection) new URL(url).openConnection();
                            conn.setConnectTimeout(15000);
                            conn.setReadTimeout(30000);
                            conn.setRequestProperty("User-Agent", "foco-app");
                            StringBuilder sb = new StringBuilder();
                            try (BufferedReader reader = new BufferedReader(
                                    new InputStreamReader(conn.getInputStream(),
                                            StandardCharsets.UTF_8))) {
                                String line;
                                while ((line = reader.readLine()) != null) sb.append(line.trim());
                            }
                            byte[] apkBytes = Base64.decode(sb.toString(), Base64.DEFAULT);
                            File dir = new File(getCacheDir(), "shared");
                            if (!dir.exists()) dir.mkdirs();
                            File apkFile = new File(dir, "FOCO-update.apk");
                            try (FileOutputStream out = new FileOutputStream(apkFile)) {
                                out.write(apkBytes);
                            }
                            Uri apk = Uri.parse("content://" + ShareProvider.AUTHORITY
                                    + "/" + Uri.encode(apkFile.getName()));
                            Intent install = new Intent(Intent.ACTION_VIEW);
                            install.setDataAndType(apk,
                                    "application/vnd.android.package-archive");
                            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                                    | Intent.FLAG_ACTIVITY_NEW_TASK);
                            runOnUiThread(() -> startActivity(install));
                        } catch (Exception ignored) {
                        } finally {
                            if (conn != null) conn.disconnect();
                        }
                    }).start();
                    return "baixando";
                }
                DownloadManager manager =
                        (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                if (manager == null) return "erro";
                DownloadManager.Request request =
                        new DownloadManager.Request(Uri.parse(url));
                request.setTitle("Atualização do foco");
                request.setMimeType("application/vnd.android.package-archive");
                request.setNotificationVisibility(
                        DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                request.setDestinationInExternalPublicDir(
                        Environment.DIRECTORY_DOWNLOADS, "FOCO-update.apk");
                final long downloadId = manager.enqueue(request);

                BroadcastReceiver onComplete = new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context context, Intent intent) {
                        long id = intent.getLongExtra(
                                DownloadManager.EXTRA_DOWNLOAD_ID, -1);
                        if (id != downloadId) return;
                        try { unregisterReceiver(this); } catch (Exception ignored) { }
                        Uri apk = manager.getUriForDownloadedFile(downloadId);
                        if (apk == null) return;
                        Intent install = new Intent(Intent.ACTION_VIEW);
                        install.setDataAndType(apk,
                                "application/vnd.android.package-archive");
                        install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                                | Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(install);
                    }
                };
                if (Build.VERSION.SDK_INT >= 33) {
                    registerReceiver(onComplete,
                            new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                            Context.RECEIVER_EXPORTED);
                } else {
                    registerReceiver(onComplete,
                            new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE));
                }
                return "baixando";
            } catch (Exception e) {
                return "erro";
            }
        }

        /** Pede a permissão de notificação (Android 13+). */
        @JavascriptInterface
        public void requestNotifications() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 33
                        && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                        != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(
                            new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
                } else {
                    jsNotifPermission(true);
                }
            });
        }
    }

    private void jsNotifPermission(boolean granted) {
        web.evaluateJavascript(
                "window.__focoNotifPermission && window.__focoNotifPermission(" + granted + ")",
                null);
    }

    /* ---------------- voz nativa ---------------- */

    private void askMicPermission() {
        wantListening = true; // começa a ouvir assim que a permissão for concedida
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_MIC) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                if (wantListening) beginListening();
            } else {
                wantListening = false;
                jsError("Permissão do microfone negada. Libere em Configurações > Apps > FOCO > Permissões, ou dite pelo teclado.");
            }
        }
        if (requestCode == REQ_NOTIF) {
            jsNotifPermission(grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED);
        }
    }

    private void beginListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            jsError("Reconhecimento de voz indisponível neste aparelho. Use o microfone do teclado.");
            return;
        }
        wantListening = true;
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            recognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle params) { jsState(true); }
                @Override public void onBeginningOfSpeech() { }
                @Override public void onRmsChanged(float rmsdB) { }
                @Override public void onBufferReceived(byte[] buffer) { }
                @Override public void onEndOfSpeech() { }
                @Override public void onPartialResults(Bundle partialResults) { }
                @Override public void onEvent(int eventType, Bundle params) { }

                @Override
                public void onResults(Bundle results) {
                    ArrayList<String> matches =
                            results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (matches != null && !matches.isEmpty()) {
                        String text = matches.get(0);
                        if (text != null && !text.trim().isEmpty()) {
                            web.evaluateJavascript(
                                    "window.__focoVoice && window.__focoVoice("
                                            + JSONObject.quote(text) + ")", null);
                        }
                    }
                    restartIfWanted();
                }

                @Override
                public void onError(int error) {
                    if (error == SpeechRecognizer.ERROR_NO_MATCH
                            || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        restartIfWanted(); // silêncio: continua ouvindo
                        return;
                    }
                    wantListening = false;
                    jsState(false);
                    jsError(errorMessage(error));
                }
            });
        }
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR");
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "pt-BR");
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        try {
            recognizer.startListening(intent);
        } catch (Exception e) {
            wantListening = false;
            jsState(false);
            jsError("Não consegui iniciar o microfone. Tente de novo.");
        }
    }

    private void restartIfWanted() {
        if (!wantListening) {
            jsState(false);
            return;
        }
        // Pequena pausa e volta a ouvir, para ditar frases seguidas.
        main.postDelayed(() -> {
            if (wantListening) beginListening();
        }, 350);
    }

    private void stopListening() {
        wantListening = false;
        if (recognizer != null) {
            try { recognizer.stopListening(); } catch (Exception ignored) { }
        }
        jsState(false);
    }

    private String errorMessage(int error) {
        switch (error) {
            case SpeechRecognizer.ERROR_AUDIO:
                return "Problema no microfone. Verifique se outro app está usando ele.";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return "Sem permissão para o microfone. Libere em Configurações > Apps > FOCO.";
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
            case SpeechRecognizer.ERROR_SERVER:
                return "A voz precisa de internet neste aparelho. Conecte-se ou dite pelo teclado.";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                return "Microfone ocupado. Toque de novo em instantes.";
            default:
                return "Não consegui ouvir. Tente de novo ou use o microfone do teclado.";
        }
    }

    private void jsState(boolean on) {
        web.evaluateJavascript(
                "window.__focoVoiceState && window.__focoVoiceState(" + on + ")", null);
    }

    private void jsError(String message) {
        web.evaluateJavascript(
                "window.__focoVoiceError && window.__focoVoiceError("
                        + JSONObject.quote(message) + ")", null);
    }
}
