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
        m.addAttribute("drives", List.of(
            Map.of("day", "28", "month", "Nov", "title", "SM CDO Downtown Blood Drive", "date", "Sat, November 28, 2026", "time", "9:00 AM - 4:00 PM", "venue", "Event Centre, 2nd Floor, SM CDO Downtown Premier"),
            Map.of("day", "30", "month", "Nov", "title", "USTP Cagayan de Oro Bloodletting Drive", "date", "Mon, November 30, 2026", "time", "9:00 AM - 4:00 PM", "venue", "D.R.E.B. Memorial Hall"),
            Map.of("day", "03", "month", "Dec", "title", "Barangay Carmen Blood Drive", "date", "Thu, December 3, 2026", "time", "8:00 AM - 3:00 PM", "venue", "Carmen Barangay Hall"),
            Map.of("day", "10", "month", "Dec", "title", "Limketkai Mall Blood Drive", "date", "Thu, December 10, 2026", "time", "10:00 AM - 5:00 PM", "venue", "Limketkai Center Atrium")));
        return "home";
    }


    @GetMapping("/stock")
    @ResponseBody
    public Map<String, Object> stock(@RequestParam String type) {
        if (!TYPES.contains(type)) return Map.of("error", "Unknown blood type");
        int units = blood.stockOf(type);
        String status = units == 0 ? "Out of stock" : (units < BloodService.LOW ? "Low stock" : "Available");
        // inventory only stores total units per type, so the component split is an estimate of that total
        int whole = Math.round(units * 0.43f), packed = Math.round(units * 0.33f), plate = Math.round(units * 0.14f);
        int plasma = Math.max(0, units - whole - packed - plate);
        List<Map<String, Object>> parts = List.of(
                Map.of("name", "Whole Blood", "packs", whole),
                Map.of("name", "Packed Blood", "packs", packed),
                Map.of("name", "Platelets", "packs", plate),
                Map.of("name", "Fresh Frozen Plasma", "packs", plasma));
        return Map.of("type", type, "units", units, "status", status, "low", units < BloodService.LOW, "parts", parts);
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

    private static String compact(long n) {
        if (n < 1000) return String.valueOf(n);
        double k = n / 1000.0;
        return (k >= 100 || Math.abs(k - Math.rint(k)) < 0.05 ? String.valueOf(Math.round(k)) : String.format("%.1f", k)) + " K";
    }

    @GetMapping("/app/inventory")
    public String inventory(Model m) {
        m.addAttribute("active", "inventory");
        Map<String, Object> ov = blood.overview();
        long total = ((Number) ov.get("total_units")).longValue(), reserved = ((Number) ov.get("reserved")).longValue();
        int expiring = blood.expiring().stream().mapToInt(r -> ((Number) r.get("units")).intValue()).sum();
        int avail = total == 0 ? 100 : (int) Math.round((total - reserved) * 100.0 / total);
        m.addAttribute("ov", ov);
        m.addAttribute("expiring", expiring);
        m.addAttribute("donorsK", compact(((Number) ov.get("donors")).longValue()));
        m.addAttribute("requestsK", compact(((Number) ov.get("requests")).longValue()));
        m.addAttribute("availPct", avail);
        m.addAttribute("resPct", 100 - avail);
        java.util.Map<String, Integer> have = new java.util.HashMap<>();
        try { for (Map<String, Object> r : blood.inventory()) have.put((String) r.get("blood_type"), ((Number) r.get("units")).intValue()); } catch (DataAccessException ignored) { }
        List<Map<String, Object>> levels = new java.util.ArrayList<>();
        for (String t : TYPES) { int u = have.getOrDefault(t, 0); levels.add(Map.of("type", t, "units", u, "pct", Math.min(100, u * 100 / 200))); }
        m.addAttribute("levels", levels);
        StringBuilder js = new StringBuilder("[");
        for (Map<String, Object> r : blood.monthly()) {
            if (js.length() > 1) js.append(',');
            js.append("{\"l\":\"").append(r.get("label")).append("\",\"d\":").append(r.get("donated")).append(",\"s\":").append(r.get("dispatched")).append('}');
        }
        m.addAttribute("chart", js.append(']').toString());
        m.addAttribute("types", TYPES);
        return "inventory";
    }

    @PostMapping("/app/inventory/stock")
    public String adjustStock(@RequestParam String type, @RequestParam int units, @RequestParam String action, RedirectAttributes ra) {
        if (!TYPES.contains(type) || units < 1) { ra.addFlashAttribute("warn", "Choose a blood type and at least 1 unit."); return "redirect:/app/inventory"; }
        if (action.equals("dispatch") && units > blood.stockOf(type)) { ra.addFlashAttribute("warn", "Only " + blood.stockOf(type) + " unit(s) of " + type + " in stock."); return "redirect:/app/inventory"; }
        try {
            blood.adjustStock(type, units, action);
            ra.addFlashAttribute("msg", switch (action) { case "dispatch" -> units + " unit(s) of " + type + " dispatched"; case "reserve" -> units + " unit(s) of " + type + " reserved"; default -> units + " unit(s) of " + type + " released"; });
        } catch (DataAccessException | IllegalArgumentException e) { ra.addFlashAttribute("warn", "Could not update stock. Run the latest schema.sql first."); }
        return "redirect:/app/inventory";
    }

    @GetMapping("/app/donors")
    public String donors(Model m) {
        m.addAttribute("active", "donors");
        try { m.addAttribute("donors", blood.donorList()); }
        catch (DataAccessException e) { m.addAttribute("donors", List.of()); m.addAttribute("warn", "Donor columns are missing. Run the latest schema.sql, then restart."); }
        m.addAttribute("types", TYPES);
        m.addAttribute("staff", blood.staff());
        return "donors";
    }

    @GetMapping("/app/donors/{id}/record")
    @ResponseBody
    public Map<String, Object> donorRecord(@PathVariable UUID id) { return blood.donorRecord(id); }

    @PostMapping("/app/donors/{id}/edit")
    public String editDonor(@PathVariable UUID id, @RequestParam Map<String, String> p, RedirectAttributes ra) {
        if (p.getOrDefault("name", "").isBlank() || !TYPES.contains(p.get("type"))) { ra.addFlashAttribute("warn", "A name and a valid blood type are required."); return "redirect:/app/donors"; }
        try { blood.updateDonor(id, p); ra.addFlashAttribute("msg", "Donor record updated"); }
        catch (DataAccessException e) { ra.addFlashAttribute("warn", "Could not save. Check the dates and numbers you entered."); }
        return "redirect:/app/donors";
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
