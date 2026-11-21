package com.pulsesync;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@SpringBootApplication
public class PulseSyncApplication {
    public static void main(String[] args) { SpringApplication.run(PulseSyncApplication.class, args); }

    /** Every /app/** page needs a logged-in session. */
    @Configuration
    static class WebConfig implements WebMvcConfigurer {
        @Override
        public void addInterceptors(InterceptorRegistry registry) {
            registry.addInterceptor(new org.springframework.web.servlet.HandlerInterceptor() {
                @Override
                public boolean preHandle(jakarta.servlet.http.HttpServletRequest req, jakarta.servlet.http.HttpServletResponse res, Object h) throws Exception {
                    if (req.getSession().getAttribute("user") == null) { res.sendRedirect("/login"); return false; }
                    return true;
                }
            }).addPathPatterns("/app/**");
        }
    }
}
