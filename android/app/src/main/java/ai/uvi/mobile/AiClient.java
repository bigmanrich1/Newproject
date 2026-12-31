package ai.uvi.mobile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Consumer;

final class AiClient {
    String reply(
            String endpoint,
            String apiKey,
            String model,
            String characterName,
            String characterInstructions,
            String characterMemory,
            List<ChatMessage> messages,
            Consumer<String> onText) throws Exception {
        if (apiKey.isEmpty()) throw new IllegalStateException("Add an API key in Settings before sending a message.");
        URI base = URI.create(endpoint.trim());
        if (!"https".equalsIgnoreCase(base.getScheme()) || base.getHost() == null
                || base.getUserInfo() != null || base.getRawQuery() != null || base.getRawFragment() != null) {
            throw new IllegalArgumentException("The API endpoint must use HTTPS.");
        }
        String normalized = base.toString().replaceAll("/+$", "");
        if (!normalized.endsWith("/v1/chat/completions")) {
            normalized += normalized.endsWith("/v1") ? "/chat/completions" : "/v1/chat/completions";
        }

        JSONObject payload = new JSONObject();
        payload.put("model", model);
        JSONArray conversation = new JSONArray();
        StringBuilder systemPrompt = new StringBuilder("You are ")
                .append(characterName)
                .append(", a warm, expressive AI companion. Speak naturally and personally. ");
        if (!characterInstructions.trim().isEmpty()) {
            systemPrompt.append("\n\nCharacter instructions:\n").append(characterInstructions.trim());
        }
        if (!characterMemory.trim().isEmpty()) {
            systemPrompt.append("\n\nThings to remember about this companion and user:\n")
                    .append(characterMemory.trim());
        }
        conversation.put(new JSONObject().put("role", "system").put("content", systemPrompt.toString()));
        int firstMessage = Math.max(0, messages.size() - 40);
        for (ChatMessage message : messages.subList(firstMessage, messages.size())) {
            conversation.put(new JSONObject().put("role", message.role).put("content", message.content));
        }
        payload.put("messages", conversation);
        payload.put("stream", true);

        HttpURLConnection connection = (HttpURLConnection) new URL(normalized).openConnection();
        connection.setRequestMethod("POST");
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(90000);
        connection.setDoOutput(true);
        connection.setRequestProperty("Authorization", "Bearer " + apiKey);
        connection.setRequestProperty("Content-Type", "application/json");
        connection.setRequestProperty("Accept", "text/event-stream");
        byte[] body = payload.toString().getBytes(StandardCharsets.UTF_8);
        connection.setFixedLengthStreamingMode(body.length);
        try {
            try (OutputStream output = connection.getOutputStream()) {
                output.write(body);
            }
            int status = connection.getResponseCode();
            InputStream response = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            if (response == null) throw new IllegalStateException("Provider returned HTTP " + status + " with no response body.");
            if (status < 200 || status >= 300) {
                StringBuilder error = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(response, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) error.append(line);
                }
                throw new IllegalStateException("Provider returned HTTP " + status + ": " + extractError(error.toString()));
            }
            StringBuilder content = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(response, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.isEmpty() || line.startsWith(":") || line.startsWith("event:")
                            || line.startsWith("id:") || line.startsWith("retry:")) continue;
                    String data = line.startsWith("data:") ? line.substring(5).trim() : line.trim();
                    if (data.isEmpty() || "[DONE]".equals(data)) continue;
                    JSONObject event = new JSONObject(data);
                    JSONArray choices = event.optJSONArray("choices");
                    if (choices == null || choices.length() == 0) continue;
                    JSONObject choice = choices.getJSONObject(0);
                    JSONObject delta = choice.optJSONObject("delta");
                    String fragment = delta != null
                            ? delta.optString("content", "")
                            : choice.optJSONObject("message") != null
                                    ? choice.getJSONObject("message").optString("content", "")
                                    : "";
                    if (!fragment.isEmpty()) {
                        content.append(fragment);
                        onText.accept(fragment);
                    }
                }
            }
            String reply = content.toString().trim();
            if (reply.isEmpty()) throw new IllegalStateException("Provider returned an empty response.");
            return reply;
        } finally {
            connection.disconnect();
        }
    }

    private String extractError(String body) {
        try {
            JSONObject json = new JSONObject(body);
            JSONObject error = json.optJSONObject("error");
            if (error != null) return error.optString("message", body);
        } catch (JSONException ignored) {
            // Keep non-JSON provider error bodies readable.
        }
        return body.length() > 500 ? body.substring(0, 500) : body;
    }
}
