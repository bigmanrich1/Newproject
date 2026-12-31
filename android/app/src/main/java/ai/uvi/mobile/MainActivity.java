package ai.uvi.mobile;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.view.WindowInsets;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int REQUEST_AUDIO = 4;
    private static final int COLOR_INK = 0xFF25213A;
    private static final int COLOR_MUTED = 0xFF716C80;
    private static final int COLOR_ACCENT = 0xFF7157D9;
    private static final int COLOR_BACKGROUND = 0xFFF7F5FC;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler();
    private AppRepository repository;
    private AiClient aiClient;
    private TextToSpeech textToSpeech;
    private SpeechRecognizer speechRecognizer;
    private AppUpdater appUpdater;
    private LinearLayout conversation;
    private ScrollView scrollView;
    private EditText composer;
    private Button sendButton;
    private Button microphoneButton;
    private Button clearButton;
    private TextView profileLabel;
    private String activeProfile;
    private List<ChatMessage> messages;
    private boolean sending;
    private boolean speechReady;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        repository = new AppRepository(this);
        aiClient = new AiClient();
        appUpdater = new AppUpdater(this);
        appUpdater.registerReceiver();
        activeProfile = repository.getActiveProfile();
        messages = repository.getMessages(activeProfile);
        textToSpeech = new TextToSpeech(this, status -> {
            speechReady = status == TextToSpeech.SUCCESS;
            if (speechReady) textToSpeech.setLanguage(Locale.getDefault());
        });
        buildScreen();
        renderMessages();
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(12), dp(18), dp(12));
        root.setBackgroundColor(COLOR_BACKGROUND);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(
                    dp(18) + insets.getSystemWindowInsetLeft(),
                    dp(12) + insets.getSystemWindowInsetTop(),
                    dp(18) + insets.getSystemWindowInsetRight(),
                    dp(12) + insets.getSystemWindowInsetBottom());
            return insets;
        });

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("Uvi");
        title.setTextColor(COLOR_INK);
        title.setTextSize(25);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        profileLabel = new TextView(this);
        profileLabel.setText(activeProfile);
        profileLabel.setTextColor(COLOR_MUTED);
        profileLabel.setTextSize(14);
        profileLabel.setPadding(dp(10), dp(9), dp(10), dp(9));
        profileLabel.setOnClickListener(view -> {
            if (!sending) showProfiles();
        });
        header.addView(profileLabel);
        Button settingsButton = iconButton("Settings", android.R.drawable.ic_menu_preferences);
        settingsButton.setOnClickListener(view -> showSettings());
        header.addView(settingsButton);
        clearButton = iconButton("Clear chat", android.R.drawable.ic_menu_delete);
        clearButton.setOnClickListener(view -> confirmClearChat());
        header.addView(clearButton);
        root.addView(header);

        TextView subtitle = new TextView(this);
        subtitle.setText("Your AI companion");
        subtitle.setTextColor(COLOR_MUTED);
        subtitle.setTextSize(13);
        subtitle.setPadding(0, 0, 0, dp(10));
        root.addView(subtitle);

        scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        conversation = new LinearLayout(this);
        conversation.setOrientation(LinearLayout.VERTICAL);
        conversation.setPadding(dp(2), dp(6), dp(2), dp(14));
        scrollView.addView(conversation);
        root.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        inputRow.setPadding(0, dp(8), 0, 0);
        composer = new EditText(this);
        composer.setHint("Message Uvi");
        composer.setTextSize(16);
        composer.setMinHeight(dp(48));
        composer.setMaxLines(4);
        composer.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        composer.setImeOptions(EditorInfo.IME_ACTION_SEND);
        composer.setBackground(roundRect(0xFFFFFFFF, 16, 0xFFE6E1F1));
        composer.setPadding(dp(14), dp(8), dp(14), dp(8));
        composer.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendMessage();
                return true;
            }
            return false;
        });
        inputRow.addView(composer, new LinearLayout.LayoutParams(0, -2, 1));
        microphoneButton = iconButton("Speak", android.R.drawable.ic_btn_speak_now);
        microphoneButton.setOnClickListener(view -> beginVoiceInput());
        inputRow.addView(microphoneButton);
        sendButton = textButton("Send", true);
        sendButton.setOnClickListener(view -> sendMessage());
        inputRow.addView(sendButton);
        root.addView(inputRow);

        setContentView(root);
    }

    private void renderMessages() {
        conversation.removeAllViews();
        if (messages.isEmpty()) {
            TextView welcome = new TextView(this);
            welcome.setText("Hi! Set up an AI provider in Settings, then send a message to get started.");
            welcome.setTextColor(COLOR_MUTED);
            welcome.setTextSize(16);
            welcome.setGravity(Gravity.CENTER);
            welcome.setPadding(dp(24), dp(30), dp(24), dp(30));
            conversation.addView(welcome, new LinearLayout.LayoutParams(-1, -1));
            return;
        }
        for (ChatMessage message : messages) {
            boolean user = "user".equals(message.role);
            TextView bubble = new TextView(this);
            bubble.setText(message.content);
            bubble.setTextSize(16);
            bubble.setTextColor(user ? 0xFFFFFFFF : COLOR_INK);
            bubble.setPadding(dp(14), dp(11), dp(14), dp(11));
            bubble.setBackground(roundRect(user ? COLOR_ACCENT : 0xFFFFFFFF, 18,
                    user ? COLOR_ACCENT : 0xFFE9E5F0));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.gravity = user ? Gravity.END : Gravity.START;
            params.setMargins(dp(user ? 52 : 0), dp(5), dp(user ? 0 : 52), dp(5));
            conversation.addView(bubble, params);
        }
        scrollView.post(() -> scrollView.fullScroll(View.FOCUS_DOWN));
    }

    private void sendMessage() {
        String text = composer.getText().toString().trim();
        if (text.isEmpty() || sending) return;
        composer.setText("");
        messages.add(new ChatMessage("user", text));
        repository.saveMessages(activeProfile, messages);
        renderMessages();
        setSending(true);
        List<ChatMessage> requestMessages = new ArrayList<>(messages);
        String profileForRequest = activeProfile;
        executor.execute(() -> {
            try {
                String response = aiClient.reply(
                        repository.getEndpoint(), repository.getApiKey(), repository.getModel(), requestMessages);
                mainHandler.post(() -> {
                    if (repository.getProfiles().contains(profileForRequest)) {
                        List<ChatMessage> resultMessages = repository.getMessages(profileForRequest);
                        resultMessages.add(new ChatMessage("assistant", response));
                        repository.saveMessages(profileForRequest, resultMessages);
                        if (profileForRequest.equals(activeProfile)) {
                            messages = resultMessages;
                            renderMessages();
                        }
                    }
                    setSending(false);
                    if (repository.getSpeakReplies() && speechReady) {
                        textToSpeech.speak(response, TextToSpeech.QUEUE_FLUSH, null, "uvi-reply");
                    }
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    setSending(false);
                    showError(e.getMessage() == null ? "Could not reach the AI provider." : e.getMessage());
                });
            }
        });
    }

    private void setSending(boolean value) {
        sending = value;
        sendButton.setEnabled(!value);
        clearButton.setEnabled(!value);
        profileLabel.setEnabled(!value);
        sendButton.setText(value ? "…" : "Send");
    }

    private void showProfiles() {
        List<String> profiles = repository.getProfiles();
        String[] names = profiles.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle("Profiles")
                .setSingleChoiceItems(names, profiles.indexOf(activeProfile), (dialog, which) -> {
                    activeProfile = names[which];
                    repository.setActiveProfile(activeProfile);
                    messages = repository.getMessages(activeProfile);
                    profileLabel.setText(activeProfile);
                    dialog.dismiss();
                    renderMessages();
                })
                .setNeutralButton("Add", (dialog, which) -> {
                    activeProfile = repository.addProfile();
                    repository.setActiveProfile(activeProfile);
                    messages = repository.getMessages(activeProfile);
                    profileLabel.setText(activeProfile);
                    renderMessages();
                    showProfiles();
                })
                .setNegativeButton("Manage", (dialog, which) -> showManageProfiles())
                .setPositiveButton("Done", null)
                .show();
    }

    private void showManageProfiles() {
        List<String> profiles = repository.getProfiles();
        String[] names = profiles.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle("Delete profile")
                .setItems(names, (dialog, which) -> {
                    if (profiles.size() <= 1) {
                        showError("Keep at least one profile.");
                        return;
                    }
                    String deleted = names[which];
                    new AlertDialog.Builder(this)
                            .setMessage("Delete “" + deleted + "” and its conversation?")
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton("Delete", (confirm, result) -> {
                                repository.deleteProfile(deleted);
                                activeProfile = repository.getActiveProfile();
                                messages = repository.getMessages(activeProfile);
                                profileLabel.setText(activeProfile);
                                renderMessages();
                            })
                            .show();
                })
                .setNegativeButton("Back", (dialog, which) -> showProfiles())
                .show();
    }

    private void showSettings() {
        LinearLayout fields = new LinearLayout(this);
        fields.setPadding(dp(22), dp(4), dp(22), 0);
        fields.setOrientation(LinearLayout.VERTICAL);
        EditText endpoint = settingField("OpenAI-compatible API URL", repository.getEndpoint(),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        EditText model = settingField("Model", repository.getModel(), InputType.TYPE_CLASS_TEXT);
        EditText key = settingField("API key (stored encrypted on this device)", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setHint("Leave blank to keep the saved key");
        fields.addView(endpoint);
        fields.addView(model);
        fields.addView(key);
        Button updateButton = textButton("Download and install update", false);
        updateButton.setOnClickListener(view -> appUpdater.downloadAndInstall());
        fields.addView(updateButton);
        Switch speakReplies = new Switch(this);
        speakReplies.setText("Speak replies aloud");
        speakReplies.setTextColor(COLOR_INK);
        speakReplies.setChecked(repository.getSpeakReplies());
        fields.addView(speakReplies);
        new AlertDialog.Builder(this)
                .setTitle("Provider settings")
                .setView(fields)
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Clear API key", (dialog, which) -> {
                    try {
                        repository.setApiKey("");
                        Toast.makeText(this, "API key cleared.", Toast.LENGTH_SHORT).show();
                    } catch (GeneralSecurityException e) {
                        showError("Could not clear secure API key storage.");
                    }
                })
                .setPositiveButton("Save", (dialog, which) -> {
                    String url = endpoint.getText().toString().trim();
                    if (!url.startsWith("https://")) {
                        showError("The API endpoint must use HTTPS.");
                        return;
                    }
                    String enteredKey = key.getText().toString();
                    if (!enteredKey.trim().isEmpty()) {
                        try {
                            repository.setApiKey(enteredKey);
                        } catch (GeneralSecurityException e) {
                            showError("Could not securely save the API key.");
                            return;
                        }
                    }
                    repository.setEndpoint(url);
                    repository.setModel(model.getText().toString());
                    repository.setSpeakReplies(speakReplies.isChecked());
                    Toast.makeText(this, "Settings saved.", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private EditText settingField(String label, String value, int inputType) {
        EditText field = new EditText(this);
        field.setHint(label);
        field.setText(value);
        field.setInputType(inputType);
        field.setSingleLine(true);
        field.setTextSize(15);
        return field;
    }

    private void confirmClearChat() {
        new AlertDialog.Builder(this)
                .setMessage("Clear this profile’s conversation?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Clear", (dialog, which) -> {
                    messages.clear();
                    repository.clearMessages(activeProfile);
                    renderMessages();
                })
                .show();
    }

    private void beginVoiceInput() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            showError("Speech recognition is not available on this device.");
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_AUDIO);
            return;
        }
        startSpeechRecognition();
    }

    private void startSpeechRecognition() {
        if (speechRecognizer != null) speechRecognizer.destroy();
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
        speechRecognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) {
                microphoneButton.setText("Listening");
            }
            @Override public void onBeginningOfSpeech() { }
            @Override public void onRmsChanged(float rmsdB) { }
            @Override public void onBufferReceived(byte[] buffer) { }
            @Override public void onEndOfSpeech() { microphoneButton.setText("Speak"); }
            @Override public void onError(int error) {
                microphoneButton.setText("Speak");
                if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    showError("Speech recognition failed. Please try again.");
                }
            }
            @Override public void onResults(Bundle results) {
                ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (matches != null && !matches.isEmpty()) {
                    composer.setText(matches.get(0));
                    composer.setSelection(composer.length());
                }
                microphoneButton.setText("Speak");
            }
            @Override public void onPartialResults(Bundle partialResults) { }
            @Override public void onEvent(int eventType, Bundle params) { }
        });
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
        speechRecognizer.startListening(intent);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_AUDIO && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startSpeechRecognition();
        } else if (requestCode == REQUEST_AUDIO) {
            showError("Microphone access is needed for voice input.");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == AppUpdater.installPermissionRequestCode()) {
            appUpdater.onInstallPermissionResult();
        }
    }

    private Button iconButton(String label, int icon) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(11);
        button.setCompoundDrawablesWithIntrinsicBounds(0, icon, 0, 0);
        button.setMinWidth(dp(48));
        button.setPadding(dp(4), 0, dp(4), 0);
        return button;
    }

    private Button textButton(String label, boolean primary) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextColor(primary ? 0xFFFFFFFF : COLOR_ACCENT);
        button.setBackground(roundRect(primary ? COLOR_ACCENT : 0xFFFFFFFF, 14, COLOR_ACCENT));
        button.setPadding(dp(10), dp(4), dp(10), dp(4));
        return button;
    }

    private GradientDrawable roundRect(int color, int radiusDp, int strokeColor) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));
        drawable.setStroke(dp(1), strokeColor);
        return drawable;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void showError(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (appUpdater != null) appUpdater.unregisterReceiver();
        if (speechRecognizer != null) speechRecognizer.destroy();
        if (textToSpeech != null) textToSpeech.shutdown();
        executor.shutdownNow();
    }
}
