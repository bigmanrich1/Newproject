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

final class AiClient {
    String reply(String endpoint, String apiKey, String model, List<ChatMessage> messages) throws Exception {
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
        conversation.put(new JSONObject().put("role", "system")
                .put("content", "You are Uvi, a helpful and warm AI companion. Reply clearly and naturally."));
        int firstMessage = Math.max(0, messages.size() - 40);
        for (ChatMessage message : messages.subList(firstMessage, messages.size())) {
            conversation.put(new JSONObject().put("role", message.role).put("content", message.content));
        }
        payload.put("messages", conversation);

        HttpURLConnection connection = (HttpURLConnection) new URL(normalized).openConnection();
        connection.setRequestMethod("POST");
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(90000);
        connection.setDoOutput(true);
        connection.setRequestProperty("Authorization", "Bearer " + apiKey);
        connection.setRequestProperty("Content-Type", "application/json");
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
            StringBuilder text = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(response, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) text.append(line);
            }
            if (status < 200 || status >= 300) {
                throw new IllegalStateException("Provider returned HTTP " + status + ": " + extractError(text.toString()));
            }
            JSONObject result = new JSONObject(text.toString());
            JSONArray choices = result.optJSONArray("choices");
            if (choices == null || choices.length() == 0) {
                throw new IllegalStateException("Provider returned no chat response.");
            }
            String content = choices.getJSONObject(0).getJSONObject("message").optString("content").trim();
            if (content.isEmpty()) throw new IllegalStateException("Provider returned an empty response.");
            return content;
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
