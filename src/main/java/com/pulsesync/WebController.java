package com.pulsesync;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Controller
public class WebController {
    private static final List<String> TYPES = List.of("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-");
    private final BloodService blood;
    private final SupabaseAuth auth;
    public WebController(BloodService blood, SupabaseAuth auth) { this.blood = blood; this.auth = auth; }

    @ModelAttribute("role")
    public String currentRole(HttpServletRequest r) {
        HttpSession s = r.getSession(false);
        return s == null ? null : (String) s.getAttribute("role");
    }

    @ModelAttribute("me")
    public String currentName(HttpServletRequest r) {
        HttpSession s = r.getSession(false);
        return s == null || s.getAttribute("name") == null ? "" : s.getAttribute("name").toString();
    }

    @ModelAttribute("initial")
    public String currentInitial(HttpServletRequest r) {
        String n = currentName(r).trim();
        return n.isEmpty() ? "" : n.substring(0, 1).toUpperCase();
    }

    @GetMapping("/")
    public String home(Model m) {
        m.addAttribute("types", TYPES);
        return "home";
    }


    @GetMapping("/stock")
    @ResponseBody
    public Map<String, Object> stock(@RequestParam String type) {
        if (!TYPES.contains(type)) return Map.of("error", "Unknown blood type");
        int units = blood.stockOf(type);
        String status = units == 0 ? "Out of stock" : (units < BloodService.LOW ? "Low stock" : "Available");
        return Map.of("type", type, "units", units, "status", status, "low", units < BloodService.LOW);
    }

    @GetMapping("/login") public String loginPage() { return "login"; }

    private static String joined(String iso) {
        DateTimeFormatter f = DateTimeFormatter.ofPattern("MM/dd/yyyy");
        try { return OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.of("Asia/Manila")).format(f); }
        catch (RuntimeException e) { return LocalDate.now().format(f); }
    }

    @PostMapping("/login")
    public String login(@RequestParam(defaultValue = "") String email, @RequestParam(defaultValue = "") String password,
                        HttpSession s, Model m) {
        if (email.isBlank() || password.isBlank()) { m.addAttribute("error", "Enter your email and password."); return "login"; }
        try {
            SupabaseAuth.Account acct = auth.login(email.trim(), password);
            String role = blood.roleOf(acct.email(), acct.type());
            s.setAttribute("user", acct.email());
            s.setAttribute("role", role);
            s.setAttribute("name", acct.email().split("@")[0]);
            s.setAttribute("joined", joined(acct.created()));
            return "redirect:/app/dashboard";
        } catch (RuntimeException e) { m.addAttribute("error", e.getMessage()); return "login"; }
    }

    @GetMapping("/signup")
    public String signupPage(@RequestParam(defaultValue = "admin") String as, Model m) { m.addAttribute("tab", as); return "signup"; }

    @PostMapping("/signup")
    public String signup(@RequestParam(defaultValue = "admin") String as, @RequestParam(defaultValue = "") String fullName,
                         @RequestParam(defaultValue = "") String organization, @RequestParam String email,
                         @RequestParam String password, @RequestParam String confirm, RedirectAttributes ra, Model m) {
        m.addAttribute("tab", as);
        fullName = fullName.trim(); organization = organization.trim(); email = email.trim();
        String err = null;
        if (!as.equals("admin") && !as.equals("user")) err = "Choose Admin or User.";
        else if (fullName.isBlank()) err = "Enter your full name.";
        else if (as.equals("admin") && organization.isBlank()) err = "Enter the organization or healthcare facility name.";
        else if (password.length() < 6) err = "Password must be at least 6 characters.";
        else if (!password.equals(confirm)) err = "Passwords do not match.";
        if (err != null) { m.addAttribute("error", err); return "signup"; }
        String org = as.equals("admin") ? organization : "";
        try {
            auth.signUp(email, password, as, fullName, org);
            try { blood.setRole(email, as); } catch (DataAccessException ignored) { }
            blood.seedProfile(email, fullName, org);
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

    @GetMapping("/app/dashboard")
    public String dashboard(Model m, HttpSession s) {
        m.addAttribute("active", "dashboard");
        m.addAttribute("joined", s.getAttribute("joined"));
        m.addAttribute("alerts", blood.lowStock());
        m.addAttribute("expiring", blood.expiring());
        m.addAttribute("s", blood.summary());
        m.addAttribute("t", blood.screeningToday());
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
        blood.logScreening(why.isEmpty());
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
        m.addAttribute("total", blood.summary().get("total_units"));
        m.addAttribute("expiringTotal", blood.expiring().stream().mapToInt(r -> ((Number) r.get("units")).intValue()).sum());
        return "inventory";
    }

    @GetMapping("/app/donors")
    public String donors(Model m) {
        m.addAttribute("active", "donors");
        m.addAttribute("donors", blood.donors());
        m.addAttribute("types", TYPES);
        m.addAttribute("staff", blood.staff());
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

    @PostMapping("/app/staff")
    public String createStaff(@RequestParam String email, @RequestParam String password, RedirectAttributes ra) {
        email = email.trim();
        if (email.isBlank() || password.length() < 6) {
            ra.addFlashAttribute("warn", "Enter an email and a password of at least 6 characters.");
            return "redirect:/app/donors";
        }
        try {
            blood.setRole(email, "staff");
            auth.createStaff(email, password);
            ra.addFlashAttribute("msg", "Staff account created. They may need to confirm their email, then log in on the Staff tab.");
        } catch (DataAccessException e) {
            ra.addFlashAttribute("warn", "Could not save the staff role. Create the user_roles table first (see database/schema.sql).");
        } catch (RuntimeException e) {
            blood.deleteRole(email);
            ra.addFlashAttribute("warn", e.getMessage());
        }
        return "redirect:/app/donors";
    }
}
