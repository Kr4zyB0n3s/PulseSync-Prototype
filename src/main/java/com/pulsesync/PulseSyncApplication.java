package com.pulsesync;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.FlashMap;
import org.springframework.web.servlet.FlashMapManager;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.support.RequestContextUtils;

import java.net.URI;

@SpringBootApplication
public class PulseSyncApplication {
    public static void main(String[] args) { SpringApplication.run(PulseSyncApplication.class, args); }

    /**
     * Every /app/** page needs a session, and each role has limits:
     *   guest : view dashboard + inventory only
     *   staff : everything except deleting donors and managing staff accounts
     *   admin : everything
     */
    @Configuration
    static class WebConfig implements WebMvcConfigurer {
        @Override
        public void addInterceptors(InterceptorRegistry registry) {
            registry.addInterceptor(new HandlerInterceptor() {
                @Override
                public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object h) throws Exception {
                    HttpSession s = req.getSession(false);
                    if (s == null || s.getAttribute("user") == null) { res.sendRedirect("/login"); return false; }
                    String role = String.valueOf(s.getAttribute("role"));          // unknown -> least privilege
                    String path = req.getRequestURI();
                    boolean get = "GET".equals(req.getMethod());
                    String need = need(path, get);
                    boolean ok = role.equals("admin")
                            || (role.equals("staff") && !need.equals("admin"))
                            || (role.equals("guest") && need.equals("any"));
                    if (ok) return true;
                    deny(req, res, path, role.equals("guest")
                            ? "This action needs a verified account. Please log in as an Admin or Staff member to continue."
                            : "Only an Admin can do this.");
                    return false;
                }
            }).addPathPatterns("/app/**");
        }

        /** Lowest role allowed: "any" (guests too), "staff" or "admin". */
        private static String need(String path, boolean get) {
            if (get && (path.equals("/app/dashboard") || path.equals("/app/inventory"))) return "any";
            if (path.equals("/app/staff") || (path.startsWith("/app/donors/") && path.endsWith("/delete"))) return "admin";
            return "staff";
        }

        private static void deny(HttpServletRequest req, HttpServletResponse res, String path, String message) throws Exception {
            FlashMap fm = new FlashMap();
            fm.put("warn", message);
            FlashMapManager mgr = RequestContextUtils.getFlashMapManager(req);
            if (mgr != null) mgr.saveOutputFlashMap(fm, req, res);
            String back = "/app/dashboard";
            String ref = req.getHeader("Referer");
            if (ref != null) {
                try {
                    String rp = URI.create(ref).getPath();
                    if (rp != null && rp.startsWith("/app/") && !rp.equals(path)) back = rp;
                } catch (IllegalArgumentException ignored) { }
            }
            res.sendRedirect(back);
        }
    }
}
