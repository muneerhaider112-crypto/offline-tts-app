package com.aktts.app;

import android.content.Intent;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends AppCompatActivity implements TextToSpeech.OnInitListener {

    private WebView webView;
    private TextToSpeech tts;
    private boolean ttsReady = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        webView = new WebView(this);
        setContentView(webView);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);

        webView.addJavascriptInterface(new TtsBridge(), "AndroidTTS");
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                if (ttsReady) {
                    pushVoicesToWeb();
                }
            }
        });

        tts = new TextToSpeech(this, this);
        webView.loadUrl("file:///android_asset/index.html");
    }

    @Override
    public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true;
            tts.setLanguage(Locale.getDefault());
            pushVoicesToWeb();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (ttsReady) {
            pushVoicesToWeb();
        }
    }

    private void pushVoicesToWeb() {
        if (!ttsReady || webView == null) return;
        JSONArray arr = new JSONArray();
        try {
            Set<Voice> voices = tts.getVoices();
            if (voices != null) {
                for (Voice v : voices) {
                    JSONObject obj = new JSONObject();
                    obj.put("name", v.getName());
                    obj.put("locale", v.getLocale() != null ? v.getLocale().toString() : "");
                    arr.put(obj);
                }
            }
        } catch (Exception ignored) {
        }
        String json = JSONObject.quote(arr.toString());
        webView.post(() -> webView.evaluateJavascript("window.populateVoices(" + json + ");", null));
    }

    private List<String> splitChunks(String text, int maxLen) {
        List<String> chunks = new ArrayList<>();
        int len = text.length();
        int i = 0;
        while (i < len) {
            int end = Math.min(len, i + maxLen);
            if (end < len) {
                int lastSpace = text.lastIndexOf(' ', end);
                if (lastSpace > i + 40) {
                    end = lastSpace;
                }
            }
            String part = text.substring(i, end).trim();
            if (!part.isEmpty()) {
                chunks.add(part);
            }
            i = end;
        }
        return chunks;
    }

    private class TtsBridge {
        @JavascriptInterface
        public void speak(String text, String voiceName, float rate, float pitch) {
            if (!ttsReady || text == null || text.trim().isEmpty()) return;
            tts.stop();
            tts.setSpeechRate(rate > 0 ? rate : 1.0f);
            tts.setPitch(pitch > 0 ? pitch : 1.0f);

            if (voiceName != null && !voiceName.isEmpty()) {
                Set<Voice> voices = tts.getVoices();
                if (voices != null) {
                    for (Voice v : voices) {
                        if (voiceName.equals(v.getName())) {
                            tts.setVoice(v);
                            break;
                        }
                    }
                }
            }

            List<String> chunks = splitChunks(text.trim(), 220);
            for (int idx = 0; idx < chunks.size(); idx++) {
                int mode = (idx == 0) ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD;
                tts.speak(chunks.get(idx), mode, null, "chunk_" + idx);
            }
        }

        @JavascriptInterface
        public void stop() {
            if (tts != null) {
                tts.stop();
            }
        }

        @JavascriptInterface
        public void openTtsSettings() {
            Intent intent = new Intent("com.android.settings.TTS_SETTINGS");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        }
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        if (webView != null) {
            webView.destroy();
        }
        super.onDestroy();
    }
}
