package com.nazim.translate;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class MainActivity extends AppCompatActivity {
    private EditText inputText;
    private Spinner targetSpinner;
    private Button swapBtn, translateBtn, copyBtn;
    private TextView resultView;
    private final OkHttpClient client = new OkHttpClient();
    private final Executor bg = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    // Put your OpenAI API key in res/values/strings.xml under openai_api_key
    private String getApiKey() {
        return getString(R.string.openai_api_key);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        inputText = findViewById(R.id.inputText);
        targetSpinner = findViewById(R.id.targetLang);
        swapBtn = findViewById(R.id.swapBtn);
        translateBtn = findViewById(R.id.translateBtn);
        copyBtn = findViewById(R.id.copyBtn);
        resultView = findViewById(R.id.resultView);

        String[] langs = new String[] {"auto (détection)", "en", "fr", "es", "de", "ar", "it", "pt"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, langs);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        targetSpinner.setAdapter(adapter);
        targetSpinner.setSelection(1); // default english

        swapBtn.setOnClickListener(v -> {
            // Simple swap: put result back into input, clear result
            String res = resultView.getText().toString();
            if (!res.isEmpty()) {
                inputText.setText(res);
                resultView.setText("");
            }
        });

        translateBtn.setOnClickListener(v -> {
            String text = inputText.getText().toString().trim();
            if (text.isEmpty()) return;
            String target = targetSpinner.getSelectedItem().toString();
            if (target.startsWith("auto")) target = "en"; // fallback
            resultView.setText("⏳ Traduction en cours...");
            callOpenAITranslate(text, target);
        });

        copyBtn.setOnClickListener(v -> {
            android.content.ClipboardManager clipboard = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            android.content.ClipData clip = android.content.ClipData.newPlainText("translated", resultView.getText().toString());
            clipboard.setPrimaryClip(clip);
        });
    }

    private void callOpenAITranslate(String text, String targetLang) {
        bg.execute(() -> {
            try {
                String apiKey = getApiKey();
                if (apiKey == null || apiKey.isEmpty() || apiKey.equals("VOTRE_CLE_ICI")) {
                    ui.post(() -> resultView.setText("❌ Veuillez ajouter votre clé OpenAI dans res/values/strings.xml (openai_api_key)." ));
                    return;
                }

                JSONObject message = new JSONObject();
                message.put("role", "user");
                String prompt = "Detect the language of the following text and translate it into " + targetLang + ". Return only the translation. Text: \"\"\"" + text + "\"\"\".";
                message.put("content", prompt);
                JSONArray messages = new JSONArray();
                messages.put(message);

                JSONObject json = new JSONObject();
                json.put("model", "gpt-4o");
                json.put("messages", messages);

                MediaType JSON = MediaType.parse("application/json; charset=utf-8");
                RequestBody body = RequestBody.create(json.toString(), JSON);
                Request request = new Request.Builder()
                        .url("https://api.openai.com/v1/chat/completions")
                        .addHeader("Authorization", "Bearer " + apiKey)
                        .post(body)
                        .build();

                Response response = client.newCall(request).execute();
                if (!response.isSuccessful()) {
                    final String err = response.body() != null ? response.body().string() : "Unexpected error";
                    ui.post(() -> resultView.setText("❌ Erreur API: " + err));
                    return;
                }
                String respStr = response.body() != null ? response.body().string() : "";
                JSONObject respJson = new JSONObject(respStr);
                String translated = "";
                if (respJson.has("choices")) {
                    translated = respJson.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content").trim();
                } else if (respJson.has("output")) {
                    // fallback for Responses API
                    translated = respJson.getJSONArray("output").getJSONObject(0).getString("content").trim();
                }
                final String out = translated;
                ui.post(() -> resultView.setText(out));

            } catch (IOException e) {
                ui.post(() -> resultView.setText("❌ Erreur réseau: " + e.getMessage()));
            } catch (Exception e) {
                ui.post(() -> resultView.setText("❌ Erreur: " + e.getMessage()));
            }
        });
    }
}
