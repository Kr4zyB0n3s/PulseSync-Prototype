package com.pulsesync;

import jakarta.servlet.http.HttpSession;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Controller
public class WebController {
    private static final List<String> TYPES = List.of("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-");
    private final BloodService blood;
    private final SupabaseAuth auth;
    public WebController(BloodService blood, SupabaseAuth auth) { this.blood = blood; this.auth = auth; }

    // ---------- public ----------
    @GetMapping("/")
    public String home(@RequestParam(required = false) String q, Model m) {
        m.addAttribute("q", q);
        m.addAttribute("drives", blood.drives(q));
        return "home";
    }

    @GetMapping("/login") public String loginPage() { return "login"; }

    @PostMapping("/login")
    public String login(@RequestParam String email, @RequestParam String password, HttpSession s, Model m) {
        try {
            s.setAttribute("user", auth.login(email, password));
            return "redirect:/app/dashboard";
        } catch (RuntimeException e) { m.addAttribute("error", e.getMessage()); return "login"; }
    }

    @GetMapping("/signup") public String signupPage() { return "signup"; }

    @PostMapping("/signup")
    public String signup(@RequestParam String organization, @RequestParam String email, @RequestParam String password,
                         @RequestParam String confirm, RedirectAttributes ra, Model m) {
        if (!password.equals(confirm)) { m.addAttribute("error", "Passwords do not match."); return "signup"; }
        try {
            auth.signUp(email, password, organization);
            ra.addFlashAttribute("msg", "Account created. Confirm your email if required, then log in.");
            return "redirect:/login";
        } catch (RuntimeException e) { m.addAttribute("error", e.getMessage()); return "signup"; }
    }

    @PostMapping("/logout") public String logout(HttpSession s) { s.invalidate(); return "redirect:/"; }

    // ---------- admin ----------
    @GetMapping("/app/dashboard")
    public String dashboard(Model m) {
        m.addAttribute("active", "dashboard");
        m.addAttribute("alerts", blood.lowStock());
        m.addAttribute("s", blood.summary());
        return "dashboard";
    }

    @GetMapping("/app/record")
    public String record(Model m) {
        m.addAttribute("active", "record");
        m.addAttribute("donors", blood.donors());
        m.addAttribute("rows", blood.donations());
        m.addAttribute("today", LocalDate.now());
        return "record";
    }

    @PostMapping("/app/record")
    public String saveRecord(@RequestParam UUID donorId, @RequestParam int units,
                             @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date, RedirectAttributes ra) {
        blood.record(donorId, Math.max(units, 1), date);
        ra.addFlashAttribute("msg", "Donation recorded");
        return "redirect:/app/record";
    }

    @GetMapping("/app/inventory")
    public String inventory(Model m) {
        m.addAttribute("active", "inventory");
        m.addAttribute("items", blood.inventory());
        m.addAttribute("low", BloodService.LOW);
        return "inventory";
    }

    @PostMapping("/app/inventory/adjust")
    public String adjust(@RequestParam String type, @RequestParam int delta) {
        blood.adjust(type, delta);
        return "redirect:/app/inventory";
    }

    @GetMapping("/app/donors")
    public String donors(Model m) {
        m.addAttribute("active", "donors");
        m.addAttribute("donors", blood.donors());
        m.addAttribute("types", TYPES);
        return "donors";
    }

    @PostMapping("/app/donors")
    public String addDonor(@RequestParam String name, @RequestParam String type, @RequestParam(defaultValue = "") String contact, RedirectAttributes ra) {
        blood.addDonor(name, type, contact);
        ra.addFlashAttribute("msg", "Donor added");
        return "redirect:/app/donors";
    }

    @PostMapping("/app/donors/{id}/delete")
    public String deleteDonor(@PathVariable UUID id, RedirectAttributes ra) {
        blood.deleteDonor(id);
        ra.addFlashAttribute("msg", "Donor deleted");
        return "redirect:/app/donors";
    }
}
