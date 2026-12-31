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
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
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
    private EditText composer;
    private Button sendButton;
    private Button microphoneButton;
    private TextView profileLabel;
    private TextView subtitleView;
    private TextView avatarStatusView;
    private AvatarSceneView avatarSceneView;
    private String activeProfile;
    private String activeSessionId;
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
        activeSessionId = repository.getActiveSessionId(activeProfile);
        messages = repository.getMessages(activeProfile, activeSessionId);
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
        root.setPadding(dp(14), dp(8), dp(14), dp(10));
        root.setBackgroundColor(0xFF070609);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(
                    dp(14) + insets.getSystemWindowInsetLeft(),
                    dp(8) + insets.getSystemWindowInsetTop(),
                    dp(14) + insets.getSystemWindowInsetRight(),
                    dp(10) + insets.getSystemWindowInsetBottom());
            return insets;
        });

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("uvi");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(27);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        profileLabel = new TextView(this);
        profileLabel.setText(repository.getCharacterName(activeProfile) + "  ▾");
        profileLabel.setTextColor(0xFFE8E0F4);
        profileLabel.setTextSize(14);
        profileLabel.setPadding(dp(10), dp(9), dp(10), dp(9));
        profileLabel.setOnClickListener(view -> {
            if (!sending) showProfiles();
        });
        header.addView(profileLabel);
        Button historyButton = iconButton("Chat", android.R.drawable.ic_menu_recent_history);
        historyButton.setOnClickListener(view -> showChatHistory());
        header.addView(historyButton);
        Button newSessionButton = iconButton("New", android.R.drawable.ic_menu_add);
        newSessionButton.setOnClickListener(view -> startNewSession());
        header.addView(newSessionButton);
        Button settingsButton = iconButton("Settings", android.R.drawable.ic_menu_preferences);
        settingsButton.setOnClickListener(view -> showSettings());
        header.addView(settingsButton);
        root.addView(header);

        FrameLayout stage = new FrameLayout(this);
        stage.setBackgroundColor(0xFF070609);
        avatarSceneView = new AvatarSceneView(this, (state, detail) -> {
            if (avatarStatusView == null) return;
            if ("ready".equals(state)) {
                avatarStatusView.setVisibility(View.GONE);
            } else if ("error".equals(state)) {
                avatarStatusView.setText(detail.isEmpty()
                        ? "The 3D avatar could not be loaded."
                        : "The 3D avatar could not be loaded.\n" + detail);
                avatarStatusView.setVisibility(View.VISIBLE);
            } else {
                avatarStatusView.setText("Loading Uvi's 3D avatar…");
                avatarStatusView.setVisibility(View.VISIBLE);
            }
        });
        FrameLayout.LayoutParams avatarParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        stage.addView(avatarSceneView, avatarParams);
        avatarStatusView = new TextView(this);
        avatarStatusView.setTextColor(0xFFFFFFFF);
        avatarStatusView.setTextSize(14);
        avatarStatusView.setGravity(Gravity.CENTER);
        avatarStatusView.setText("Loading Uvi's 3D avatar…");
        avatarStatusView.setPadding(dp(20), dp(10), dp(20), dp(10));
        FrameLayout.LayoutParams avatarStatusParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        stage.addView(avatarStatusView, avatarStatusParams);
        subtitleView = new TextView(this);
        subtitleView.setTextColor(0xFFFFFFFF);
        subtitleView.setTextSize(17);
        subtitleView.setGravity(Gravity.CENTER);
        subtitleView.setMaxLines(4);
        subtitleView.setPadding(dp(20), dp(12), dp(20), dp(12));
        subtitleView.setBackground(roundRect(0xB9161420, 18, 0x553F354C));
        FrameLayout.LayoutParams subtitleParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        subtitleParams.setMargins(dp(8), 0, dp(8), dp(18));
        stage.addView(subtitleView, subtitleParams);
        root.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));
        avatarSceneView.loadAvatar();

        conversation = new LinearLayout(this);
        conversation.setOrientation(LinearLayout.VERTICAL);
        conversation.setPadding(dp(2), dp(6), dp(2), dp(14));

        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        inputRow.setPadding(0, dp(8), 0, 0);
        composer = new EditText(this);
        composer.setHint("Message " + repository.getCharacterName(activeProfile));
        composer.setTextSize(16);
        composer.setMinHeight(dp(48));
        composer.setMaxLines(4);
        composer.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        composer.setImeOptions(EditorInfo.IME_ACTION_SEND);
        composer.setTextColor(0xFFFFFFFF);
        composer.setHintTextColor(0xFFAEA8B8);
        composer.setBackground(roundRect(0xFF1A1720, 16, 0xFF393342));
        composer.setPadding(dp(14), dp(8), dp(14), dp(8));
        composer.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendMessage();
                return true;
            }
            return false;
        });
        inputRow.addView(composer, new LinearLayout.LayoutParams(0, -2, 1));
        microphoneButton = iconButton("Talk", android.R.drawable.ic_btn_speak_now);
        microphoneButton.setOnClickListener(view -> beginVoiceInput());
        inputRow.addView(microphoneButton);
        sendButton = textButton("Send", true);
        sendButton.setOnClickListener(view -> sendMessage());
        inputRow.addView(sendButton);
        root.addView(inputRow);

        setContentView(root);
        subtitleView.setText("Hi, I'm " + repository.getCharacterName(activeProfile) + ". What would you like to talk about?");
    }

    private void renderMessages() {
        conversation.removeAllViews();
        if (messages.isEmpty()) {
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
        conversation.post(() -> {
            View parent = (View) conversation.getParent();
            if (parent instanceof ScrollView) ((ScrollView) parent).fullScroll(View.FOCUS_DOWN);
        });
    }

    private void showChatHistory() {
        List<ConversationSession> sessions = repository.getSessions(activeProfile);
        String[] titles = new String[sessions.size()];
        for (int i = 0; i < sessions.size(); i++) titles[i] = sessions.get(i).title;
        new AlertDialog.Builder(this)
                .setTitle("Recent conversations")
                .setItems(titles, (dialog, which) -> {
                    activeSessionId = sessions.get(which).id;
                    repository.setActiveSession(activeProfile, activeSessionId);
                    messages = repository.getMessages(activeProfile, activeSessionId);
                    renderMessages();
                    showConversationTranscript();
                })
                .setNeutralButton("New conversation", (dialog, which) -> startNewSession())
                .setPositiveButton("Done", null)
                .show();
    }

    private void showConversationTranscript() {
        ScrollView history = new ScrollView(this);
        history.setFillViewport(true);
        if (conversation.getParent() instanceof ViewGroup) {
            ((ViewGroup) conversation.getParent()).removeView(conversation);
        }
        history.addView(conversation);
        new AlertDialog.Builder(this)
                .setTitle("Conversation")
                .setView(history)
                .setPositiveButton("Done", null)
                .show();
    }

    private void sendMessage() {
        String text = composer.getText().toString().trim();
        if (text.isEmpty() || sending) return;
        composer.setText("");
        messages.add(new ChatMessage("user", text));
        if (messages.size() == 1) {
            String title = text.length() > 42 ? text.substring(0, 42).trim() + "…" : text;
            repository.setSessionTitle(activeProfile, activeSessionId, title);
        }
        repository.saveMessages(activeProfile, activeSessionId, messages);
        renderMessages();
        subtitleView.setText("You: " + text);
        setSending(true);
        List<ChatMessage> requestMessages = new ArrayList<>(messages);
        String profileForRequest = activeProfile;
        String sessionForRequest = activeSessionId;
        executor.execute(() -> {
            try {
                StringBuilder streamedResponse = new StringBuilder();
                String response = aiClient.reply(
                        repository.getEndpoint(),
                        repository.getApiKey(),
                        repository.getModel(),
                        repository.getCharacterName(profileForRequest),
                        repository.getCharacterInstructions(profileForRequest),
                        repository.getCharacterMemory(profileForRequest),
                        requestMessages,
                        fragment -> mainHandler.post(() -> {
                            if (profileForRequest.equals(activeProfile) && sessionForRequest.equals(activeSessionId)) {
                                streamedResponse.append(fragment);
                                subtitleView.setText(streamedResponse.toString());
                            }
                        }));
                mainHandler.post(() -> {
                    if (repository.getProfiles().contains(profileForRequest)) {
                        List<ChatMessage> resultMessages =
                                repository.getMessages(profileForRequest, sessionForRequest);
                        resultMessages.add(new ChatMessage("assistant", response));
                        repository.saveMessages(profileForRequest, sessionForRequest, resultMessages);
                        if (profileForRequest.equals(activeProfile) && sessionForRequest.equals(activeSessionId)) {
                            messages = resultMessages;
                            renderMessages();
                            subtitleView.setText(response);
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
        profileLabel.setEnabled(!value);
        sendButton.setText(value ? "…" : "Send");
        if (value) subtitleView.setText(repository.getCharacterName(activeProfile) + " is thinking…");
        microphoneButton.setEnabled(!value);
    }

    private void showProfiles() {
        List<String> profiles = repository.getProfiles();
        String[] names = profiles.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle("Profiles")
                .setSingleChoiceItems(names, profiles.indexOf(activeProfile), (dialog, which) -> {
                    activeProfile = names[which];
                    repository.setActiveProfile(activeProfile);
                    activeSessionId = repository.getActiveSessionId(activeProfile);
                    messages = repository.getMessages(activeProfile, activeSessionId);
                    profileLabel.setText(repository.getCharacterName(activeProfile) + "  ▾");
                    composer.setHint("Message " + repository.getCharacterName(activeProfile));
                    subtitleView.setText("Hi, I'm " + repository.getCharacterName(activeProfile) + ". What would you like to talk about?");
                    dialog.dismiss();
                    renderMessages();
                })
                .setNeutralButton("Add", (dialog, which) -> {
                    activeProfile = repository.addProfile();
                    repository.setActiveProfile(activeProfile);
                    activeSessionId = repository.getActiveSessionId(activeProfile);
                    messages = repository.getMessages(activeProfile, activeSessionId);
                    profileLabel.setText(repository.getCharacterName(activeProfile) + "  ▾");
                    composer.setHint("Message " + repository.getCharacterName(activeProfile));
                    subtitleView.setText("Hi, I'm " + repository.getCharacterName(activeProfile) + ". What would you like to talk about?");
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
                                activeSessionId = repository.getActiveSessionId(activeProfile);
                                messages = repository.getMessages(activeProfile, activeSessionId);
                                profileLabel.setText(repository.getCharacterName(activeProfile) + "  ▾");
                                composer.setHint("Message " + repository.getCharacterName(activeProfile));
                                subtitleView.setText("Hi, I'm " + repository.getCharacterName(activeProfile) + ". What would you like to talk about?");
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
        EditText characterName = settingField(
                "Character name", repository.getCharacterName(activeProfile), InputType.TYPE_CLASS_TEXT);
        EditText characterInstructions = settingTextArea(
                "Personality and instructions", repository.getCharacterInstructions(activeProfile));
        EditText characterMemory = settingTextArea(
                "Long-term memory", repository.getCharacterMemory(activeProfile));
        EditText endpoint = settingField("OpenAI-compatible API URL", repository.getEndpoint(),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        EditText model = settingField("Model", repository.getModel(), InputType.TYPE_CLASS_TEXT);
        EditText key = settingField("API key (stored encrypted on this device)", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setHint("Leave blank to keep the saved key");
        fields.addView(characterName);
        fields.addView(characterInstructions);
        fields.addView(characterMemory);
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
        ScrollView settingsScroll = new ScrollView(this);
        settingsScroll.setFillViewport(true);
        settingsScroll.addView(fields);
        new AlertDialog.Builder(this)
                .setTitle("Provider settings")
                .setView(settingsScroll)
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
                    String updatedCharacterName = characterName.getText().toString().trim();
                    if (updatedCharacterName.isEmpty()) updatedCharacterName = "Uvi";
                    repository.setCharacterName(activeProfile, updatedCharacterName);
                    repository.setCharacterInstructions(
                            activeProfile, characterInstructions.getText().toString());
                    repository.setCharacterMemory(activeProfile, characterMemory.getText().toString());
                    profileLabel.setText(updatedCharacterName + "  ▾");
                    composer.setHint("Message " + updatedCharacterName);
                    subtitleView.setText("Hi, I'm " + updatedCharacterName + ". What would you like to talk about?");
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

    private EditText settingTextArea(String label, String value) {
        EditText field = new EditText(this);
        field.setHint(label);
        field.setText(value);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        field.setMinLines(2);
        field.setMaxLines(4);
        field.setTextSize(15);
        return field;
    }

    private void confirmClearChat() {
        new AlertDialog.Builder(this)
                .setMessage("Clear this profile’s conversation?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Clear", (dialog, which) -> {
                    messages.clear();
                    repository.clearMessages(activeProfile, activeSessionId);
                    repository.setSessionTitle(activeProfile, activeSessionId, "New conversation");
                    renderMessages();
                })
                .show();
    }

    private void startNewSession() {
        if (sending) return;
        activeSessionId = repository.createSession(activeProfile);
        messages = repository.getMessages(activeProfile, activeSessionId);
        subtitleView.setText("Hi, I'm " + repository.getCharacterName(activeProfile)
                + ". What would you like to talk about?");
        renderMessages();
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
        if (appUpdater != null) appUpdater.unregisterReceiver();
        if (speechRecognizer != null) speechRecognizer.destroy();
        if (textToSpeech != null) textToSpeech.shutdown();
        if (avatarSceneView != null) {
            avatarSceneView.stopLoading();
            avatarSceneView.removeJavascriptInterface("uviAndroid");
            avatarSceneView.destroy();
        }
        executor.shutdownNow();
        super.onDestroy();
    }

    @Override
    protected void onPause() {
        if (avatarSceneView != null) {
            avatarSceneView.onPause();
            avatarSceneView.pauseTimers();
        }
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (avatarSceneView != null) {
            avatarSceneView.onResume();
            avatarSceneView.resumeTimers();
        }
    }
}
