package ai.uvi.mobile;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

final class AppRepository {
    private static final String KEY_ALIAS = "uvi_mobile_api_key";
    private final SharedPreferences preferences;

    AppRepository(Context context) {
        preferences = context.getSharedPreferences("uvi_mobile", Context.MODE_PRIVATE);
    }

    String getEndpoint() {
        return preferences.getString("endpoint", "https://api.openai.com");
    }

    void setEndpoint(String endpoint) {
        preferences.edit().putString("endpoint", endpoint.trim()).apply();
    }

    String getModel() {
        return preferences.getString("model", "gpt-4o-mini");
    }

    void setModel(String model) {
        preferences.edit().putString("model", model.trim()).apply();
    }

    boolean getSpeakReplies() {
        return preferences.getBoolean("speak_replies", true);
    }

    void setSpeakReplies(boolean enabled) {
        preferences.edit().putBoolean("speak_replies", enabled).apply();
    }

    String getCharacterName(String profile) {
        return preferences.getString(profileKey(profile, "character_name"), "Uvi");
    }

    void setCharacterName(String profile, String name) {
        preferences.edit().putString(profileKey(profile, "character_name"), name.trim()).apply();
    }

    String getCharacterInstructions(String profile) {
        return preferences.getString(profileKey(profile, "character_instructions"), "");
    }

    void setCharacterInstructions(String profile, String instructions) {
        preferences.edit().putString(profileKey(profile, "character_instructions"), instructions.trim()).apply();
    }

    String getCharacterMemory(String profile) {
        return preferences.getString(profileKey(profile, "character_memory"), "");
    }

    void setCharacterMemory(String profile, String memory) {
        preferences.edit().putString(profileKey(profile, "character_memory"), memory.trim()).apply();
    }

    String getApiKey() throws GeneralSecurityException {
        String encoded = preferences.getString("api_key", null);
        if (encoded == null || encoded.isEmpty()) return "";
        byte[] packed = Base64.decode(encoded, Base64.NO_WRAP);
        if (packed.length <= 12) throw new GeneralSecurityException("Stored API key is invalid.");
        byte[] iv = new byte[12];
        byte[] encrypted = new byte[packed.length - iv.length];
        System.arraycopy(packed, 0, iv, 0, iv.length);
        System.arraycopy(packed, iv.length, encrypted, 0, encrypted.length);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), new GCMParameterSpec(128, iv));
        return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
    }

    void setApiKey(String value) throws GeneralSecurityException {
        if (value == null || value.trim().isEmpty()) {
            preferences.edit().remove("api_key").apply();
            return;
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey());
        byte[] iv = cipher.getIV();
        byte[] encrypted = cipher.doFinal(value.trim().getBytes(StandardCharsets.UTF_8));
        byte[] packed = new byte[iv.length + encrypted.length];
        System.arraycopy(iv, 0, packed, 0, iv.length);
        System.arraycopy(encrypted, 0, packed, iv.length, encrypted.length);
        preferences.edit().putString("api_key", Base64.encodeToString(packed, Base64.NO_WRAP)).apply();
    }

    List<String> getProfiles() {
        String json = preferences.getString("profiles", "[\"Default\"]");
        ArrayList<String> profiles = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) profiles.add(array.getString(i));
        } catch (JSONException e) {
            throw new IllegalStateException("Saved profiles are invalid.", e);
        }
        if (profiles.isEmpty()) profiles.add("Default");
        return profiles;
    }

    String getActiveProfile() {
        String active = preferences.getString("active_profile", "Default");
        List<String> profiles = getProfiles();
        return profiles.contains(active) ? active : profiles.get(0);
    }

    void setActiveProfile(String profile) {
        if (!getProfiles().contains(profile)) throw new IllegalArgumentException("Unknown profile.");
        preferences.edit().putString("active_profile", profile).apply();
    }

    String addProfile() {
        List<String> profiles = getProfiles();
        String base = "Companion";
        int suffix = 2;
        String name = base;
        while (profiles.contains(name)) name = base + " " + suffix++;
        profiles.add(name);
        saveProfiles(profiles);
        return name;
    }

    void deleteProfile(String name) {
        List<String> profiles = getProfiles();
        if (profiles.size() <= 1) throw new IllegalStateException("Keep at least one profile.");
        if (!profiles.remove(name)) throw new IllegalArgumentException("Unknown profile.");
        boolean wasActive = name.equals(preferences.getString("active_profile", "Default"));
        String prefix = profilePrefix(name);
        SharedPreferences.Editor editor = preferences.edit();
        for (String key : preferences.getAll().keySet()) {
            if (key.startsWith(prefix) || key.equals(historyKey(name))) editor.remove(key);
        }
        editor.apply();
        saveProfiles(profiles);
        if (wasActive) setActiveProfile(profiles.get(0));
    }

    List<ChatMessage> getMessages(String profile) {
        return getMessages(profile, getActiveSessionId(profile));
    }

    List<ConversationSession> getSessions(String profile) {
        String key = sessionsKey(profile);
        String json = preferences.getString(key, null);
        ArrayList<ConversationSession> sessions = new ArrayList<>();
        if (json != null) {
            try {
                JSONArray array = new JSONArray(json);
                for (int i = 0; i < array.length(); i++) {
                    JSONObject item = array.getJSONObject(i);
                    sessions.add(new ConversationSession(item.getString("id"), item.getString("title")));
                }
            } catch (JSONException e) {
                throw new IllegalStateException("Saved conversations are invalid.", e);
            }
        }
        if (sessions.isEmpty()) {
            String id = UUID.randomUUID().toString();
            sessions.add(new ConversationSession(id, "New conversation"));
            preferences.edit().putString(key, sessionsJson(sessions))
                    .putString(activeSessionKey(profile), id).apply();
            String legacyHistory = preferences.getString(historyKey(profile), null);
            if (legacyHistory != null) {
                preferences.edit().putString(historyKey(profile, id), legacyHistory)
                        .remove(historyKey(profile)).apply();
            }
        }
        return sessions;
    }

    String getActiveSessionId(String profile) {
        List<ConversationSession> sessions = getSessions(profile);
        String active = preferences.getString(activeSessionKey(profile), sessions.get(0).id);
        for (ConversationSession session : sessions) {
            if (session.id.equals(active)) return active;
        }
        setActiveSession(profile, sessions.get(0).id);
        return sessions.get(0).id;
    }

    String createSession(String profile) {
        List<ConversationSession> sessions = getSessions(profile);
        String id = UUID.randomUUID().toString();
        sessions.add(0, new ConversationSession(id, "New conversation"));
        preferences.edit().putString(sessionsKey(profile), sessionsJson(sessions))
                .putString(activeSessionKey(profile), id).apply();
        return id;
    }

    void setActiveSession(String profile, String sessionId) {
        for (ConversationSession session : getSessions(profile)) {
            if (session.id.equals(sessionId)) {
                preferences.edit().putString(activeSessionKey(profile), sessionId).apply();
                return;
            }
        }
        throw new IllegalArgumentException("Unknown conversation.");
    }

    void setSessionTitle(String profile, String sessionId, String title) {
        List<ConversationSession> sessions = getSessions(profile);
        ArrayList<ConversationSession> updated = new ArrayList<>();
        boolean found = false;
        for (ConversationSession session : sessions) {
            if (session.id.equals(sessionId)) {
                updated.add(new ConversationSession(sessionId, title));
                found = true;
            } else {
                updated.add(session);
            }
        }
        if (!found) throw new IllegalArgumentException("Unknown conversation.");
        preferences.edit().putString(sessionsKey(profile), sessionsJson(updated)).apply();
    }

    List<ChatMessage> getMessages(String profile, String sessionId) {
        String json = preferences.getString(historyKey(profile, sessionId), "[]");
        ArrayList<ChatMessage> messages = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.getJSONObject(i);
                String role = item.getString("role");
                if (!"user".equals(role) && !"assistant".equals(role)) {
                    throw new IllegalStateException("Saved conversation contains an invalid message role.");
                }
                messages.add(new ChatMessage(role, item.getString("content")));
            }
        } catch (JSONException e) {
            throw new IllegalStateException("Saved conversation is invalid.", e);
        }
        return messages;
    }

    void saveMessages(String profile, List<ChatMessage> messages) {
        saveMessages(profile, getActiveSessionId(profile), messages);
    }

    void saveMessages(String profile, String sessionId, List<ChatMessage> messages) {
        JSONArray array = new JSONArray();
        for (ChatMessage message : messages) {
            JSONObject item = new JSONObject();
            try {
                item.put("role", message.role);
                item.put("content", message.content);
            } catch (JSONException e) {
                throw new IllegalStateException("Could not save conversation.", e);
            }
            array.put(item);
        }
        preferences.edit().putString(historyKey(profile, sessionId), array.toString()).apply();
    }

    void clearMessages(String profile) {
        clearMessages(profile, getActiveSessionId(profile));
    }

    void clearMessages(String profile, String sessionId) {
        preferences.edit().remove(historyKey(profile, sessionId)).apply();
    }

    private String historyKey(String profile) {
        return "history_" + UUID.nameUUIDFromBytes(profile.getBytes(StandardCharsets.UTF_8));
    }

    private String historyKey(String profile, String sessionId) {
        return profilePrefix(profile) + "history_" + sessionId;
    }

    private String sessionsKey(String profile) {
        return profilePrefix(profile) + "sessions";
    }

    private String activeSessionKey(String profile) {
        return profilePrefix(profile) + "active_session";
    }

    private String profilePrefix(String profile) {
        return "profile_" + UUID.nameUUIDFromBytes(profile.getBytes(StandardCharsets.UTF_8)) + "_";
    }

    private String sessionsJson(List<ConversationSession> sessions) {
        JSONArray array = new JSONArray();
        for (ConversationSession session : sessions) {
            try {
                array.put(new JSONObject().put("id", session.id).put("title", session.title));
            } catch (JSONException e) {
                throw new IllegalStateException("Could not save conversation list.", e);
            }
        }
        return array.toString();
    }

    private String profileKey(String profile, String setting) {
        return profilePrefix(profile) + setting;
    }

    private void saveProfiles(List<String> profiles) {
        preferences.edit().putString("profiles", new JSONArray(profiles).toString()).apply();
    }

    private SecretKey getOrCreateKey() throws GeneralSecurityException {
        try {
            KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
            keyStore.load(null);
            java.security.Key existing = keyStore.getKey(KEY_ALIAS, null);
            if (existing instanceof SecretKey) return (SecretKey) existing;
            KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build());
            return generator.generateKey();
        } catch (java.io.IOException e) {
            throw new GeneralSecurityException("Could not access Android secure storage.", e);
        }
    }
}
