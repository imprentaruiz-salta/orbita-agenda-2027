package com.orbita.agenda;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.RecognitionListener;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import androidx.webkit.WebViewAssetLoader;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import java.util.Calendar;

public class MainActivity extends Activity {
    private static final int REQ_MIC = 2001;
    private static final int REQ_SPEECH = 2002;
    private static final int REQ_NOTIF = 2003;
    private WebView web;
    private WebViewAssetLoader assetLoader;
    private String dictationTarget = "";
    private SpeechRecognizer speech;
    private boolean askedWebAudio = false;
    private PermissionRequest pendingWebRequest;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(android.graphics.Color.rgb(24,38,61));
        getWindow().setNavigationBarColor(android.graphics.Color.rgb(24,38,61));
        web = new WebView(this);
        assetLoader = new WebViewAssetLoader.Builder().addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this)).build();
        web.setBackgroundColor(android.graphics.Color.rgb(245,246,243));
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setDatabaseEnabled(true);
        web.getSettings().setAllowFileAccess(true);
        web.getSettings().setAllowContentAccess(false);
        web.getSettings().setMediaPlaybackRequiresUserGesture(true);
        web.addJavascriptInterface(new AgendaBridge(), "AndroidAgenda");
        web.setWebViewClient(new WebViewClient() {
            @Override public android.webkit.WebResourceResponse shouldInterceptRequest(WebView view, android.webkit.WebResourceRequest request) {
                return assetLoader.shouldInterceptRequest(request.getUrl());
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onPermissionRequest(PermissionRequest request) {
                runOnUiThread(() -> {
                    boolean audio = false;
                    for (String r : request.getResources()) if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)) audio = true;
                    if (audio && Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                        pendingWebRequest = request;
                        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
                    } else request.grant(request.getResources());
                });
            }
        });
        setContentView(web);
        web.loadUrl("https://appassets.androidplatform.net/assets/index.html");
        createNotificationChannel();
        askNotificationPermission();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            android.app.NotificationChannel channel = new android.app.NotificationChannel("orbita_reminders", "Recordatorios Órbita", android.app.NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Avisos de tareas y papelitos de tu agenda");
            channel.enableVibration(true);
            channel.setSound(android.provider.Settings.System.DEFAULT_NOTIFICATION_URI, android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION).build());
            getSystemService(android.app.NotificationManager.class).createNotificationChannel(channel);
        }
    }
    private void askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
    }
    private void askMic() {
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
    }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQ_MIC) {
            boolean ok = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
            if (pendingWebRequest != null) {
                if (ok) pendingWebRequest.grant(pendingWebRequest.getResources()); else pendingWebRequest.deny();
                pendingWebRequest = null;
            }
            if (dictationTarget.length() > 0) { if (ok) startSpeech(); else js("window.onNativeSpeechError && window.onNativeSpeechError('No diste permiso al micrófono.')"); }
        }
    }
    private void js(String code) { runOnUiThread(() -> { if (web != null) web.evaluateJavascript(code, null); }); }
    private void startSpeech() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { js("window.onNativeSpeechError && window.onNativeSpeechError('El dictado de voz no está disponible en este teléfono.')"); return; }
        if (speech != null) { try { speech.destroy(); } catch(Exception ignored){} }
        speech = SpeechRecognizer.createSpeechRecognizer(this);
        speech.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) { js("window.onNativeSpeechStatus && window.onNativeSpeechStatus('Te escucho…')"); }
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float rmsdB) {}
            @Override public void onBufferReceived(byte[] buffer) {}
            @Override public void onEndOfSpeech() { js("window.onNativeSpeechStatus && window.onNativeSpeechStatus('Procesando lo que dijiste…')"); }
            @Override public void onError(int error) { js("window.onNativeSpeechError && window.onNativeSpeechError('No pude transcribir. Tocá el micrófono y probá otra vez.')"); }
            @Override public void onResults(Bundle results) { deliver(results); }
            @Override public void onPartialResults(Bundle results) { deliver(results); }
            private void deliver(Bundle results) {
                ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (matches != null && !matches.isEmpty()) js("window.onNativeSpeechResult && window.onNativeSpeechResult(" + JSONObject.quote(dictationTarget) + "," + JSONObject.quote(matches.get(0)) + ")");
            }
            @Override public void onEvent(int eventType, Bundle params) {}
        });
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-AR");
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "es-AR");
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        speech.startListening(i);
    }
    private int requestCode(String id) { int n = id.hashCode() & 0x7fffffff; return n == 0 ? 1 : n; }
    private PendingIntent alarmPending(String id, String title, String body, boolean cancel) {
        Intent i = new Intent(this, ReminderReceiver.class).putExtra("title", title).putExtra("body", body);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        return PendingIntent.getBroadcast(this, requestCode(id), i, flags);
    }
    private void schedule(String id, String date, String time, String title, String body) {
        try {
            SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
            fmt.setLenient(false);
            Date when = fmt.parse(date + " " + time);
            if (when == null || when.getTime() <= System.currentTimeMillis()) return;
            AlarmManager am = (AlarmManager)getSystemService(ALARM_SERVICE);
            PendingIntent pi = alarmPending(id, title, body, false);
            if (Build.VERSION.SDK_INT >= 31 && am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when.getTime(), pi);
            else if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when.getTime(), pi);
            else am.set(AlarmManager.RTC_WAKEUP, when.getTime(), pi);
        } catch (Exception e) { runOnUiThread(() -> Toast.makeText(this, "No pude programar ese aviso. Revisá fecha y hora.", Toast.LENGTH_LONG).show()); }
    }
    private void cancel(String id) { AlarmManager am=(AlarmManager)getSystemService(ALARM_SERVICE); PendingIntent pi=alarmPending(id,"", "", true); am.cancel(pi); pi.cancel(); }
    private class AgendaBridge {
        @JavascriptInterface public void startDictation(String target) {
            dictationTarget = target == null ? "" : target.replaceAll("[^A-Za-z0-9_-]", "");
            runOnUiThread(() -> { if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) askMic(); else startSpeech(); });
        }
        @JavascriptInterface public void stopDictation() { runOnUiThread(() -> { if (speech != null) { try { speech.stopListening(); } catch(Exception ignored){} } }); }
        @JavascriptInterface public void scheduleReminder(String id, String date, String time, String title, String body) { schedule(id,date,time,title,body); }
        @JavascriptInterface public void cancelReminder(String id) { cancel(id); }
        @JavascriptInterface public void requestAlarmAccess() {
            runOnUiThread(() -> { askNotificationPermission(); if (Build.VERSION.SDK_INT >= 31) { AlarmManager am=(AlarmManager)getSystemService(ALARM_SERVICE); if (!am.canScheduleExactAlarms()) { try { startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:"+getPackageName()))); } catch(Exception ignored){} } } });
        }
        @JavascriptInterface public void toast(String text) { runOnUiThread(() -> Toast.makeText(MainActivity.this, text, Toast.LENGTH_SHORT).show()); }
    }
    @Override public void onBackPressed() { if (web != null && web.canGoBack()) web.goBack(); else super.onBackPressed(); }
    @Override protected void onDestroy() { if (speech != null) speech.destroy(); if (web != null) web.destroy(); super.onDestroy(); }
}
