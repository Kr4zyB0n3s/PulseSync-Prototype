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
        m.addAttribute("results", q == null || q.isBlank() ? null : blood.searchType(q));
        m.addAttribute("low", BloodService.LOW);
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

    @GetMapping("/forgot") public String forgotPage() { return "forgot"; }

    @PostMapping("/forgot")
    public String forgot(@RequestParam String email, RedirectAttributes ra, Model m) {
        try {
            auth.recover(email);
            ra.addFlashAttribute("msg", "If that email has an account, a reset link is on its way.");
            return "redirect:/login";
        } catch (RuntimeException e) { m.addAttribute("error", e.getMessage()); return "forgot"; }
    }

    @PostMapping("/logout") public String logout(HttpSession s) { s.invalidate(); return "redirect:/"; }

    // ---------- admin ----------
    @GetMapping("/app/dashboard")
    public String dashboard(Model m) {
        m.addAttribute("active", "dashboard");
        m.addAttribute("alerts", blood.lowStock());
        m.addAttribute("s", blood.summary());
        m.addAttribute("latest", blood.donations());
        return "dashboard";
    }

    @GetMapping("/app/record")
    public String record(Model m) {
        m.addAttribute("active", "record");
        m.addAttribute("types", TYPES);
        m.addAttribute("today", LocalDate.now());
        return "record";
    }

    private static String fullName(String first, String middle, String last) {
        return (first.trim() + " " + middle.trim() + " " + last.trim()).trim().replaceAll("\\s+", " ");
    }
    private static String cleanContact(String c) { c = c.trim(); return c.equals("+63") ? "" : c; }

    /** "Add Donor" button: register the donor only, no donation. */
    @PostMapping("/app/record/donor")
    public String addDonorFromRecord(@RequestParam(defaultValue = "") String firstName, @RequestParam(defaultValue = "") String middleName,
                                     @RequestParam(defaultValue = "") String lastName, @RequestParam(defaultValue = "") String bloodType,
                                     @RequestParam(defaultValue = "") String contact, RedirectAttributes ra) {
        if (firstName.isBlank() || lastName.isBlank() || !TYPES.contains(bloodType)) {
            ra.addFlashAttribute("msg", "Enter the donor's first name, last name and blood type first.");
            return "redirect:/app/record";
        }
        blood.findOrCreateDonor(fullName(firstName, middleName, lastName), bloodType, cleanContact(contact));
        ra.addFlashAttribute("msg", "Donor added");
        return "redirect:/app/record";
    }

    /** "Done" button: screen the donor; if eligible, save the donor and record one unit. */
    @PostMapping("/app/record")
    public String saveRecord(@RequestParam String firstName, @RequestParam(defaultValue = "") String middleName, @RequestParam String lastName,
                             @RequestParam String bloodType, @RequestParam String sex, @RequestParam int age,
                             @RequestParam(defaultValue = "") String contact,
                             @RequestParam int systolic, @RequestParam int diastolic, @RequestParam int pulse,
                             @RequestParam double temperature, @RequestParam double weight, @RequestParam double hemoglobin,
                             @RequestParam(defaultValue = "false") boolean validId, @RequestParam(defaultValue = "false") boolean consent,
                             RedirectAttributes ra) {
        if (!TYPES.contains(bloodType)) { ra.addFlashAttribute("msg", "Choose a valid blood type."); return "redirect:/app/record"; }
        List<String> why = blood.deferralReasons(sex, age, systolic, diastolic, pulse, temperature, weight, hemoglobin, validId, consent);
        if (!why.isEmpty()) {
            ra.addFlashAttribute("msg", "Donor not eligible: " + String.join("; ", why) + ". Nothing was recorded.");
            return "redirect:/app/record";
        }
        UUID donor = blood.findOrCreateDonor(fullName(firstName, middleName, lastName), bloodType, cleanContact(contact));
        blood.record(donor, 1, LocalDate.now());
        ra.addFlashAttribute("msg", "Donation recorded. Donor is eligible.");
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
