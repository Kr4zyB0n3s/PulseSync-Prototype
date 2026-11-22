package com.pulsesync;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.dao.DataAccessException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Controller
public class WebController {
    private static final List<String> TYPES = List.of("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-");
    private static final List<String> SEX = List.of("Male", "Female", "Other");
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
    public String home(@RequestParam(required = false) String q, Model m) {
        m.addAttribute("q", q);
        m.addAttribute("results", q == null || q.isBlank() ? null : blood.searchType(q));
        m.addAttribute("low", BloodService.LOW);
        return "home";
    }

    @GetMapping("/login") public String loginPage() { return "login"; }

    @PostMapping("/login")
    public String login(@RequestParam(defaultValue = "admin") String as, @RequestParam(defaultValue = "") String email,
                        @RequestParam(defaultValue = "") String password, HttpSession s, Model m) {
        m.addAttribute("tab", as);
        if (as.equals("guest")) {                       // limited, view-only access
            s.setAttribute("user", "guest");
            s.setAttribute("role", "guest");
            s.setAttribute("name", "Guest");
            return "redirect:/app/dashboard";
        }
        if (!List.of("admin", "staff", "user").contains(as)) { m.addAttribute("error", "Choose Admin, Staff, User or Guest."); return "login"; }
        if (email.isBlank() || password.isBlank()) { m.addAttribute("error", "Enter your email and password."); return "login"; }
        try {
            SupabaseAuth.Account acct = auth.login(email.trim(), password);
            String actual = blood.roleOf(acct.email(), acct.type());
            if (!actual.equals(as)) {
                String label = actual.substring(0, 1).toUpperCase() + actual.substring(1);
                m.addAttribute("error", "This is " + (actual.equals("admin") ? "an " : "a ") + label + " account. Choose the " + label + " tab to log in.");
                return "login";
            }
            s.setAttribute("user", acct.email());
            s.setAttribute("role", actual);
            Object fn = blood.profile(acct.email()).get("full_name");
            s.setAttribute("name", fn == null || fn.toString().isBlank() ? acct.email().split("@")[0] : fn.toString());
            if (!blood.profileDone(acct.email())) s.setAttribute("promptProfile", true);   // asks "set up your profile now or later?"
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
            try { blood.setRole(email, as); } catch (DataAccessException ignored) { }   // the sign-up data already records the type
            blood.seedProfile(email, fullName, org);
            ra.addFlashAttribute("msg", "Account created. Confirm your email if required, then log in on the " + (as.equals("admin") ? "Admin" : "User") + " tab.");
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
        if (Boolean.TRUE.equals(s.getAttribute("promptProfile"))) {      // shown once per login
            m.addAttribute("profilePrompt", true);
            s.removeAttribute("promptProfile");
        }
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
            blood.setRole(email, "staff");              // role first, so the account can never exist as an admin by accident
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

    @GetMapping("/app/profile")
    public String profile(Model m, HttpSession s) {
        String email = (String) s.getAttribute("user");
        m.addAttribute("active", "profile");
        m.addAttribute("email", email);
        m.addAttribute("p", blood.profile(email));
        m.addAttribute("types", TYPES);
        m.addAttribute("sexes", SEX);
        return "profile";
    }

    @PostMapping("/app/profile")
    public String saveProfile(@RequestParam String fullName, @RequestParam(defaultValue = "") String contact,
                              @RequestParam(defaultValue = "") String sex,
                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate birthDate,
                              @RequestParam(defaultValue = "") String address, @RequestParam(defaultValue = "") String bloodType,
                              @RequestParam(defaultValue = "") String position, @RequestParam(defaultValue = "") String organization,
                              HttpSession s, RedirectAttributes ra) {
        String email = (String) s.getAttribute("user");
        String err = null;
        if (fullName.isBlank()) err = "Please enter your full name.";
        else if (birthDate != null && birthDate.isAfter(LocalDate.now())) err = "Date of birth cannot be in the future.";
        else if (!bloodType.isEmpty() && !TYPES.contains(bloodType)) err = "Choose a valid blood type.";
        else if (!sex.isEmpty() && !SEX.contains(sex)) err = "Choose a valid option for sex.";
        if (err != null) { ra.addFlashAttribute("warn", err); return "redirect:/app/profile"; }
        try {
            blood.saveProfile(email, fullName.trim(), contact.trim(), sex, birthDate, address.trim(), bloodType, position.trim(), organization.trim());
            s.setAttribute("name", fullName.trim());
            ra.addFlashAttribute("msg", "Profile saved.");
            return "redirect:/app/dashboard";
        } catch (DataAccessException e) {
            ra.addFlashAttribute("warn", "Could not save the profile. Create the profiles table first (see database/schema.sql).");
            return "redirect:/app/profile";
        }
    }
}
