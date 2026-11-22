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

/* supabase blabla*/
@Service
public class SupabaseAuth {
    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();
    @Value("${supabase.url}") private String url;
    @Value("${supabase.key}") private String key;

    /* email blabla*/
    public String login(String email, String password) {
        JsonNode n = post("/auth/v1/token?grant_type=password", Map.of("email", email, "password", password));
        return n.path("user").path("email").asText(email);
    }

    public void signUp(String email, String password, String organization) {
        post("/auth/v1/signup", Map.of("email", email, "password", password, "data", Map.of("organization", organization)));
    }

    public void createStaff(String email, String password) {
        post("/auth/v1/signup", Map.of("email", email, "password", password, "data", Map.of("account_type", "staff")));
    }

    public void recover(String email) { post("/auth/v1/recover", Map.of("email", email)); }

    private JsonNode post(String path, Object body) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url + path))
                    .header("apikey", key).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build();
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
