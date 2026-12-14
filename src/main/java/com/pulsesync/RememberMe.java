package com.pulsesync;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

@Component
public class RememberMe extends OncePerRequestFilter {
    static final String COOKIE = "PS_REMEMBER";
    static final Duration TTL = Duration.ofDays(30);

    private final BloodService blood;
    private final byte[] key;

    public RememberMe(BloodService blood, @Value("${pulsesync.remember.secret:}") String secret) {
        this.blood = blood;
        if (secret == null || secret.isBlank()) {
            byte[] b = new byte[32];
            new SecureRandom().nextBytes(b);
            this.key = b;
        } else this.key = secret.getBytes(StandardCharsets.UTF_8);
    }

    public void issue(HttpServletRequest req, HttpServletResponse res, String email, String type, String created) {
        long exp = Instant.now().plus(TTL).getEpochSecond();
        String body = enc(email) + "." + enc(type) + "." + enc(created) + "." + exp;
        send(req, res, body + "." + sign(body), TTL);
    }

    public void clear(HttpServletRequest req, HttpServletResponse res) {
        if (cookie(req) != null) send(req, res, "", Duration.ZERO);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        HttpSession s = req.getSession(false);
        boolean signedIn = s != null && s.getAttribute("user") != null;
        String token = signedIn ? null : cookie(req);
        if (token != null) {
            String[] p = verify(token);
            if (p == null) clear(req, res);
            else {
                String email = p[0], type = p[1];
                s = req.getSession(true);
                s.setAttribute("user", email);
                s.setAttribute("role", blood.roleOf(email, type));
                s.setAttribute("name", email.split("@")[0]);
                s.setAttribute("joined", WebController.joined(p[2]));
            }
        }
        chain.doFilter(req, res);
    }

    private String[] verify(String token) {
        try {
            String[] p = token.split("\\.", -1);
            if (p.length != 5) return null;
            String body = p[0] + "." + p[1] + "." + p[2] + "." + p[3];
            if (!MessageDigest.isEqual(sign(body).getBytes(StandardCharsets.UTF_8), p[4].getBytes(StandardCharsets.UTF_8))) return null;
            if (Long.parseLong(p[3]) < Instant.now().getEpochSecond()) return null;
            String email = dec(p[0]);
            return email.isBlank() ? null : new String[]{email, dec(p[1]), dec(p[2])};
        } catch (RuntimeException e) { return null; }
    }

    private String sign(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }

    private static String enc(String v) { return Base64.getUrlEncoder().withoutPadding().encodeToString(v.getBytes(StandardCharsets.UTF_8)); }
    private static String dec(String v) { return new String(Base64.getUrlDecoder().decode(v), StandardCharsets.UTF_8); }

    private static String cookie(HttpServletRequest req) {
        Cookie[] all = req.getCookies();
        if (all != null) for (Cookie c : all) if (COOKIE.equals(c.getName()) && !c.getValue().isEmpty()) return c.getValue();
        return null;
    }

    private static void send(HttpServletRequest req, HttpServletResponse res, String value, Duration age) {
        res.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(COOKIE, value)
                .httpOnly(true).secure(req.isSecure()).sameSite("Lax").path("/").maxAge(age).build().toString());
    }
}
