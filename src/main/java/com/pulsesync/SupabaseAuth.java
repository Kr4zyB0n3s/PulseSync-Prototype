package com.pulsesync;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;


@Service
public class SupabaseAuth {
    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();
    @Value("${supabase.url}") private String url;
    @Value("${supabase.key}") private String key;


    public record Account(String email, String type, String created) { }

    public Account login(String email, String password) {
        JsonNode n = post("/auth/v1/token?grant_type=password", Map.of("email", email, "password", password));
        JsonNode u = n.path("user");
        return new Account(u.path("email").asText(email), u.path("user_metadata").path("account_type").asText(""), u.path("created_at").asText(""));
    }

    public void signUp(String email, String password, String accountType, String fullName, String organization) {
        Map<String, Object> data = new java.util.HashMap<>();
        data.put("account_type", accountType);
        data.put("full_name", fullName);
        data.put("organization", organization);
        JsonNode n = post("/auth/v1/signup", Map.of("email", email, "password", password, "data", data));
        JsonNode u = n.has("user") ? n.get("user") : n;
        JsonNode ids = u.get("identities");
        if (ids != null && ids.isArray() && ids.size() == 0)
            throw new IllegalArgumentException("An account with this email already exists. Try logging in instead.");
    }

    public void createStaff(String email, String password) { signUp(email, password, "staff", "", ""); }

    /** Sends the reset email. redirectTo must be allow-listed in Supabase > Authentication > URL Configuration. */
    public void recover(String email, String redirectTo) {
        post("/auth/v1/recover?redirect_to=" + java.net.URLEncoder.encode(redirectTo, java.nio.charset.StandardCharsets.UTF_8),
                Map.of("email", email));
    }

    /** Sets a new password using the recovery access token Supabase put in the email link. */
    public void resetPassword(String accessToken, String newPassword) {
        send("PUT", "/auth/v1/user", accessToken, Map.of("password", newPassword));
    }

    private JsonNode post(String path, Object body) { return send("POST", path, null, body); }

    private JsonNode send(String method, String path, String bearer, Object body) {
        try {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url + path))
                    .header("apikey", key).header("Content-Type", "application/json");
            if (bearer != null) b.header("Authorization", "Bearer " + bearer);
            HttpRequest req = b.method(method, HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            JsonNode n = json.readTree(res.body());
            if (res.statusCode() >= 400) {
                for (String f : new String[]{"msg", "error_description", "message"})
                    if (n.hasNonNull(f)) throw new IllegalArgumentException(n.get(f).asText());
                throw new IllegalArgumentException("Request failed (" + res.statusCode() + ")");
            }
            return n;
        } catch (IOException e) {
            throw new IllegalStateException("Could not reach Supabase. Check SUPABASE_URL.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Request interrupted.");
        }
    }
}