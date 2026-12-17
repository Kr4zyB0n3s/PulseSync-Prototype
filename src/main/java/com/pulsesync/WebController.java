package com.pulsesync;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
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
    private final RememberMe remember;
    private final FeatureService features;
    public WebController(BloodService blood, SupabaseAuth auth, RememberMe remember, FeatureService features) { this.blood = blood; this.auth = auth; this.remember = remember; this.features = features; }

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
        m.addAttribute("banners", blood.activeBanners());
        m.addAttribute("drives", features.drives(true));
        return "home";
    }


    @GetMapping("/stock")
    @ResponseBody
    public Map<String, Object> stock(@RequestParam String type) {
        if (!TYPES.contains(type)) return Map.of("error", "Unknown blood type");
        int units = blood.stockOf(type);
        String status = units == 0 ? "Out of stock" : (units < BloodService.LOW ? "Low stock" : "Available");
        int whole = Math.round(units * 0.43f), packed = Math.round(units * 0.33f), plate = Math.round(units * 0.14f);
        int plasma = Math.max(0, units - whole - packed - plate);
        List<Map<String, Object>> parts = List.of(
                Map.of("name", "Whole Blood", "packs", whole),
                Map.of("name", "Packed Blood", "packs", packed),
                Map.of("name", "Platelets", "packs", plate),
                Map.of("name", "Fresh Frozen Plasma", "packs", plasma));
        return Map.of("type", type, "units", units, "status", status, "low", units < BloodService.LOW, "parts", parts);
    }

    @GetMapping("/login")
    public String loginPage(HttpServletRequest r) {
        HttpSession s = r.getSession(false);
        return s != null && s.getAttribute("user") != null ? "redirect:/app/dashboard" : "login";
    }

    static String joined(String iso) {
        DateTimeFormatter f = DateTimeFormatter.ofPattern("dd-MMM-yyyy", java.util.Locale.ENGLISH);
        try { return OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.of("Asia/Manila")).format(f); }
        catch (RuntimeException e) { return LocalDate.now().format(f); }
    }

    @PostMapping("/login")
    public String login(@RequestParam(defaultValue = "") String email, @RequestParam(defaultValue = "") String password,
                        @RequestParam(defaultValue = "false") boolean remember,
                        HttpServletRequest req, HttpServletResponse res, HttpSession s, Model m) {
        if (email.isBlank() || password.isBlank()) { m.addAttribute("error", "Enter your email and password."); return "login"; }
        try {
            SupabaseAuth.Account acct = auth.login(email.trim(), password);
            String role = blood.roleOf(acct.email(), acct.type());
            s.setAttribute("user", acct.email());
            s.setAttribute("role", role);
            s.setAttribute("name", acct.email().split("@")[0]);
            s.setAttribute("joined", joined(acct.created()));
            if (remember) this.remember.issue(req, res, acct.email(), acct.type(), acct.created());
            else this.remember.clear(req, res);
            return "redirect:/app/dashboard";
        } catch (RuntimeException e) { m.addAttribute("error", e.getMessage()); return "login"; }
    }

    @GetMapping("/signup")
    public String signupPage(@RequestParam(defaultValue = "admin") String as, Model m) { m.addAttribute("tab", as); return "signup"; }

    @PostMapping("/signup")
    public String signup(@RequestParam(defaultValue = "admin") String as, @RequestParam(defaultValue = "") String fullName,
                         @RequestParam(defaultValue = "") String organization, @RequestParam String email,
                         @RequestParam(defaultValue = "") String firstName, @RequestParam(defaultValue = "") String lastName,
                         @RequestParam String password, @RequestParam String confirm, RedirectAttributes ra, Model m) {
        m.addAttribute("tab", as);
        fullName = fullName.trim(); organization = organization.trim(); email = email.trim();
        if (fullName.isBlank()) fullName = (firstName.trim() + " " + lastName.trim()).trim();
        String err = null;
        if (!as.equals("admin") && !as.equals("user")) err = "Choose Admin or User.";
        else if (fullName.isBlank()) err = "Enter your full name.";
        else if (as.equals("admin") && organization.isBlank()) err = "Enter the organization or healthcare facility name.";
        else if (!blood.isAuthorizedEmail(email)) err = "This email is not authorized to sign up. Use a provided email from your workplace.";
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

    @Value("${pulsesync.base-url:}") private String baseUrl;

    /** Where the email link sends the user back to: the PulseSync forgot-password page, never localhost. */
    private String forgotUrl(HttpServletRequest req) {
        String base = baseUrl == null ? "" : baseUrl.trim().replaceAll("/+$", "");
        if (base.isEmpty()) base = org.springframework.web.servlet.support.ServletUriComponentsBuilder.fromContextPath(req).build().toUriString();
        return base + "/forgot";
    }

    @PostMapping("/forgot")
    public String forgot(@RequestParam String email, HttpServletRequest req, RedirectAttributes ra, Model m) {
        try {
            auth.recover(email.trim(), forgotUrl(req));
            ra.addFlashAttribute("msg", "If that email has an account, a reset link is on its way.");
            return "redirect:/login";
        } catch (RuntimeException e) { m.addAttribute("error", e.getMessage()); return "forgot"; }
    }

    @PostMapping("/reset")
    public String reset(@RequestParam(defaultValue = "") String token, @RequestParam(defaultValue = "") String password,
                        @RequestParam(defaultValue = "") String confirm, RedirectAttributes ra, Model m) {
        String err = null;
        if (token.isBlank()) err = "This reset link is invalid or has expired. Request a new one.";
        else if (password.length() < 6) err = "Password must be at least 6 characters.";
        else if (!password.equals(confirm)) err = "Passwords do not match.";
        if (err != null) { m.addAttribute("error", err); if (!token.isBlank()) m.addAttribute("token", token); return "forgot"; }
        try {
            auth.resetPassword(token, password);
            ra.addFlashAttribute("msg", "Password updated. You can now log in with your new password.");
            return "redirect:/login";
        } catch (RuntimeException e) { m.addAttribute("error", e.getMessage()); m.addAttribute("token", token); return "forgot"; }
    }

    @PostMapping("/logout")
    public String logout(HttpSession s, HttpServletRequest req, HttpServletResponse res) {
        remember.clear(req, res);
        s.invalidate();
        return "redirect:/";
    }

    @GetMapping("/app/dashboard")
    public String dashboard(Model m, HttpSession s) {
        m.addAttribute("active", "dashboard");
        m.addAttribute("joined", s.getAttribute("joined"));
        m.addAttribute("alerts", blood.lowStock());
        m.addAttribute("expiring", blood.expiring());
        m.addAttribute("s", blood.summary());
        m.addAttribute("t", blood.screeningToday());
        m.addAttribute("latest", blood.donations());
        m.addAttribute("drives", features.drives(false));
        m.addAttribute("banners", blood.banners());
        return "dashboard";
    }

    @GetMapping("/app/record")
    public String record(@RequestParam(defaultValue = "") String donor, @RequestParam(defaultValue = "false") boolean edit, Model m) {
        m.addAttribute("editing", edit && !donor.isBlank());
        m.addAttribute("prefill", donor);
        m.addAttribute("expiryDefault", LocalDate.now().plusDays(BloodService.SHELF_DAYS));
        m.addAttribute("active", "record");
        m.addAttribute("types", TYPES);
        m.addAttribute("today", LocalDate.now());
        return "record";
    }

    private static String fullName(String first, String middle, String last) {
        return (first.trim() + " " + middle.trim() + " " + last.trim()).trim().replaceAll("\\s+", " ");
    }
    private static final String BAD_CONTACT = "Enter the contact number like +63 935 806 5617.";
    private static String normalizeContact(String c) {
        String s = c == null ? "" : c.trim();
        if (s.isEmpty() || s.equals("+63")) return "";
        String d = s.replaceAll("\\D", "");
        if (s.startsWith("+") || d.startsWith("63")) d = d.substring(Math.min(2, d.length()));
        else if (d.startsWith("0")) d = d.substring(1);
        return d.matches("\\d{10}") ? "+63 " + d.substring(0, 3) + " " + d.substring(3, 6) + " " + d.substring(6) : null;
    }
    private static String blankToNull(String v) { return v == null || v.isBlank() ? null : v.trim(); }
    private static Map<String, String> details(Map<String, String> r) {
        Map<String, String> d = new java.util.HashMap<>();
        d.put("sex", r.get("sex")); d.put("birth_date", r.get("birthDate")); d.put("address", r.get("address")); d.put("age", r.get("age"));
        d.put("height", r.get("height")); d.put("weight", r.get("weight")); d.put("temperature", r.get("temperature"));
        d.put("medical_history", r.get("medicalHistory")); d.put("recent_travel", r.get("recentTravel")); d.put("medication", r.get("medication"));
        return d;
    }
    private static String userEmail(HttpSession s) { return s == null ? null : (String) s.getAttribute("user"); }
    private static final String NEED_DETAILS = "A new donor needs sex, date of birth and address.";
    private static final String NO_PERSONNEL = " Medical history was not saved because your login has no row in the personnel table.";

    @PostMapping("/app/record/donor")
    public String addDonorFromRecord(@RequestParam(defaultValue = "") String firstName, @RequestParam(defaultValue = "") String middleName,
                                     @RequestParam(defaultValue = "") String lastName, @RequestParam(defaultValue = "") String bloodType,
                                     @RequestParam(defaultValue = "") String contact, @RequestParam Map<String, String> all, HttpSession s, RedirectAttributes ra) {
        if (firstName.isBlank() || lastName.isBlank() || !TYPES.contains(bloodType)) {
            ra.addFlashAttribute("warn", "Enter the donor's first name, last name and blood type first.");
            return "redirect:/app/record";
        }
        String phone = normalizeContact(contact);
        if (phone == null) { ra.addFlashAttribute("warn", BAD_CONTACT); return "redirect:/app/record"; }
        try {
            String id = blood.findOrCreateDonor(firstName, middleName, lastName, bloodType, phone, all.get("sex"), all.get("birthDate"), all.get("address"));
            if (id == null) { ra.addFlashAttribute("warn", NEED_DETAILS); return "redirect:/app/record"; }
            boolean ok = blood.saveDonorDetails(id, details(all), userEmail(s));
            features.saveScreening(id, all, false);
            ra.addFlashAttribute("msg", "Donor added (" + id + ")." + (ok ? "" : NO_PERSONNEL));
        } catch (DataAccessException e) { ra.addFlashAttribute("warn", "Could not save the donor: " + e.getMostSpecificCause().getMessage()); }
        return "redirect:/app/record";
    }

    @PostMapping("/app/record")
    public String saveRecord(@RequestParam String firstName, @RequestParam(defaultValue = "") String middleName, @RequestParam String lastName,
                             @RequestParam String bloodType, @RequestParam String sex, @RequestParam int age,
                             @RequestParam(defaultValue = "") String contact,
                             @RequestParam int systolic, @RequestParam int diastolic, @RequestParam int pulse,
                             @RequestParam double temperature, @RequestParam double weight, @RequestParam double hemoglobin,
                             @RequestParam(defaultValue = "false") boolean validId, @RequestParam(defaultValue = "false") boolean consent,
                             @RequestParam Map<String, String> all, HttpSession s, RedirectAttributes ra) {
        if (!TYPES.contains(bloodType)) { ra.addFlashAttribute("msg", "Choose a valid blood type."); return "redirect:/app/record"; }
        String phone = normalizeContact(contact);
        if (phone == null) { ra.addFlashAttribute("warn", BAD_CONTACT); return "redirect:/app/record"; }
        List<String> why = blood.deferralReasons(sex, age, systolic, diastolic, pulse, temperature, weight, hemoglobin, validId, consent);
        LocalDate donatedOn = date(all.get("donationDate"), LocalDate.now());
        LocalDate expiry = date(all.get("expiryDate"), donatedOn == null ? null : donatedOn.plusDays(BloodService.SHELF_DAYS));
        String vol = all.getOrDefault("volume", "450").trim();
        int volume = vol.matches("\\d{3}") ? Integer.parseInt(vol) : 0;
        boolean complete = !"Incomplete".equals(all.get("donationStatus"));
        if (donatedOn == null || donatedOn.isAfter(LocalDate.now()) || expiry == null || !expiry.isAfter(donatedOn) || volume < 100 || volume > 600) {
            ra.addFlashAttribute("warn", "Check the post-donation details: the date cannot be in the future, expiry must be after it, and volume must be 100-600 mL. Nothing was recorded.");
            return "redirect:/app/record";
        }
        blood.logScreening(why.isEmpty());
        if (!why.isEmpty()) {
            ra.addFlashAttribute("warn", "Donor not eligible: " + String.join("; ", why) + ". Nothing was recorded.");
            return "redirect:/app/record";
        }
        try {
            String chosen = all.getOrDefault("donorId", "");
            String donor = !chosen.isBlank() && features.donorExists(chosen) ? chosen
                    : blood.findOrCreateDonor(firstName, middleName, lastName, bloodType, phone, sex, all.get("birthDate"), all.get("address"));
            if (donor == null) { ra.addFlashAttribute("warn", NEED_DETAILS + " Nothing was recorded."); return "redirect:/app/record"; }
            boolean ok = blood.saveDonorDetails(donor, details(all), userEmail(s));
            features.saveScreening(donor, all, false);
            String unit = complete ? features.recordDonation(donor, donatedOn, expiry, volume, blood.personnelIdByEmail(userEmail(s))) : null;
            ra.addFlashAttribute("msg", (complete ? "Donation recorded (" + unit + "). Donor is eligible." : "Donor saved. Incomplete donation, so no unit was added to stock.") + (ok ? "" : NO_PERSONNEL));
        } catch (DataAccessException e) { ra.addFlashAttribute("warn", "Could not save: " + e.getMostSpecificCause().getMessage()); }
        return "redirect:/app/record";
    }

    private static boolean isBlank(String v) { return v == null || v.isBlank(); }
    private static void fill(Map<String, String> m, String key, Object saved) { if (isBlank(m.get(key)) && saved != null) m.put(key, saved.toString()); }

    @PostMapping("/app/record/{id}/edit")
    public String editRecord(@PathVariable String id, @RequestParam Map<String, String> all, HttpSession s, RedirectAttributes ra) {
        String type = all.getOrDefault("bloodType", "");
        String back = "redirect:/app/record?edit=true&donor=" + java.net.URLEncoder.encode(id, java.nio.charset.StandardCharsets.UTF_8);
        if (all.getOrDefault("firstName", "").isBlank() || all.getOrDefault("lastName", "").isBlank() || !TYPES.contains(type)) {
            ra.addFlashAttribute("warn", "A first name, last name and valid blood type are required."); return back; }
        String phone = normalizeContact(all.get("contact"));
        if (phone == null) { ra.addFlashAttribute("warn", BAD_CONTACT); return back; }

        // "prefilled" is set by the page once the saved record has loaded into the form; only then is a blank box a deliberate clear.
        boolean prefilled = "1".equals(all.get("prefilled"));
        // Eligibility values: whatever is on the form, falling back to what is already saved so nothing is lost.
        Map<String, Object> saved = blood.screening(id), donor = blood.donorRecord(id);
        Map<String, String> m = new java.util.HashMap<>(all);
        fill(m, "systolic", saved.get("bp_systolic")); fill(m, "diastolic", saved.get("bp_diastolic")); fill(m, "pulse", saved.get("pulse_rate"));
        fill(m, "temperature", saved.get("temperature")); fill(m, "weight", saved.get("weight")); fill(m, "height", saved.get("height"));
        fill(m, "hemoglobin", saved.get("hemoglobin")); fill(m, "age", saved.get("age_recorded") != null ? saved.get("age_recorded") : donor.get("age"));
        fill(m, "sex", donor.get("sex"));
        if (!prefilled) {
            if (!m.containsKey("validId") && Boolean.TRUE.equals(saved.get("valid_id"))) m.put("validId", "on");
            if (!m.containsKey("consent") && Boolean.TRUE.equals(saved.get("consent"))) m.put("consent", "on");
        }

        // A new blood unit is added only when "Add a new blood unit" is ticked.
        boolean addUnit = all.containsKey("addUnit");
        boolean complete = !"Incomplete".equals(all.get("donationStatus"));
        boolean donating = addUnit && complete;
        LocalDate on = null, expiry = null;
        int volume = 450;
        if (addUnit) {
            on = date(all.get("donationDate"), LocalDate.now());
            expiry = on == null ? null : date(all.get("expiryDate"), on.plusDays(BloodService.SHELF_DAYS));
            String vol = all.getOrDefault("volume", "").trim();
            volume = vol.isEmpty() ? 450 : vol.matches("\\d{3}") ? Integer.parseInt(vol) : 0;
            if (on == null || on.isAfter(LocalDate.now()) || expiry == null || !expiry.isAfter(on) || volume < 100 || volume > 600) {
                ra.addFlashAttribute("warn", "Check the post-donation date, expiry and volume (100-600 mL). Nothing was saved."); return back; }
        }
        if (donating) {
            List<String> missing = new java.util.ArrayList<>();
            for (String[] k : new String[][]{{"age", "age"}, {"sex", "sex"}, {"systolic", "systolic BP"}, {"diastolic", "diastolic BP"}, {"pulse", "pulse rate"},
                    {"temperature", "temperature"}, {"weight", "weight"}, {"hemoglobin", "hemoglobin"}})
                if (isBlank(m.get(k[0]))) missing.add(k[1]);
            if (!missing.isEmpty()) { ra.addFlashAttribute("warn", "To add a blood unit, complete the eligibility check first (missing: " + String.join(", ", missing) + "). Nothing was saved."); return back; }
            try {
                List<String> why = blood.deferralReasons(m.get("sex"), (int) Double.parseDouble(m.get("age")), (int) Double.parseDouble(m.get("systolic")),
                        (int) Double.parseDouble(m.get("diastolic")), (int) Double.parseDouble(m.get("pulse")), Double.parseDouble(m.get("temperature")),
                        Double.parseDouble(m.get("weight")), Double.parseDouble(m.get("hemoglobin")), m.containsKey("validId"), m.containsKey("consent"));
                if (!why.isEmpty()) { ra.addFlashAttribute("warn", "Donor not eligible: " + String.join("; ", why) + ". Nothing was saved."); return back; }
            } catch (NumberFormatException e) { ra.addFlashAttribute("warn", "Check the eligibility check numbers. Nothing was saved."); return back; }
        }

        Map<String, String> q = new java.util.HashMap<>(m);
        q.putAll(details(m));
        q.put("type", type); q.put("contact", phone);
        try {
            blood.updateDonor(id, q);
            features.saveScreening(id, m, prefilled);
            boolean ok = blood.saveMedicalHistory(id, userEmail(s), all.get("medicalHistory"), all.get("recentTravel"), all.get("medication"), prefilled);
            String unit = donating ? features.recordDonation(id, on, expiry, volume, blood.personnelIdByEmail(userEmail(s))) : null;
            String msg = donating ? "Record updated and blood unit " + unit + " added" : addUnit ? "Donor record updated. Incomplete donation, so no blood unit was added." : "Donor record updated";
            ra.addFlashAttribute(ok ? "msg" : "warn", ok ? msg : "Donor updated." + NO_PERSONNEL);
        } catch (DataAccessException e) { ra.addFlashAttribute("warn", "Could not save: " + e.getMostSpecificCause().getMessage()); }
        return back;
    }

    private static LocalDate date(String v, LocalDate fallback) {
        if (v == null || v.isBlank()) return fallback;
        try { return LocalDate.parse(v.trim()); } catch (RuntimeException e) { return null; }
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
        m.addAttribute("units", features.units());
        return "inventory";
    }

    @PostMapping("/app/inventory/stock")
    public String adjustStock(@RequestParam String type, @RequestParam int units, @RequestParam String action, RedirectAttributes ra) {
        if (!TYPES.contains(type) || units < 1) { ra.addFlashAttribute("warn", "Choose a blood type and at least 1 unit."); return "redirect:/app/inventory"; }
        if (action.equals("dispatch") && units > blood.stockOf(type)) { ra.addFlashAttribute("warn", "Only " + blood.stockOf(type) + " unit(s) of " + type + " in stock."); return "redirect:/app/inventory"; }
        try {
            blood.adjustStock(type, units, action);
            if (action.equals("dispatch")) features.syncUnits(type);
            ra.addFlashAttribute("msg", switch (action) { case "dispatch" -> units + " unit(s) of " + type + " dispatched"; case "reserve" -> units + " unit(s) of " + type + " reserved"; default -> units + " unit(s) of " + type + " released"; });
        } catch (DataAccessException | IllegalArgumentException e) { ra.addFlashAttribute("warn", "Could not update stock. Run the latest schema.sql first."); }
        return "redirect:/app/inventory";
    }

    @GetMapping("/app/donors")
    public String donors(Model m) {
        m.addAttribute("active", "donors");
        try { m.addAttribute("donors", blood.donorList()); }
        catch (DataAccessException e) { m.addAttribute("donors", List.of()); m.addAttribute("warn", "Could not read the donors table. Check the column names against Supabase."); }
        m.addAttribute("types", TYPES);
        m.addAttribute("staff", blood.staff());
        m.addAttribute("ver", features.verifications());
        return "donors";
    }

    @GetMapping("/app/donors/{id}/record")
    @ResponseBody
    public Map<String, Object> donorRecord(@PathVariable String id) { return blood.donorRecord(id); }

    @PostMapping("/app/donors")
    public String addDonor(@RequestParam String firstName, @RequestParam(defaultValue = "") String middleName, @RequestParam String lastName,
                           @RequestParam String type, @RequestParam(defaultValue = "") String contact, @RequestParam(defaultValue = "") String sex,
                           @RequestParam(defaultValue = "") String birthDate, @RequestParam(defaultValue = "") String address, RedirectAttributes ra) {
        String phone = normalizeContact(contact);
        if (firstName.isBlank() || lastName.isBlank() || !TYPES.contains(type)) { ra.addFlashAttribute("warn", "A first name, last name and valid blood type are required."); return "redirect:/app/donors"; }
        if (phone == null) { ra.addFlashAttribute("warn", BAD_CONTACT); return "redirect:/app/donors"; }
        try {
            String id = blood.findOrCreateDonor(firstName, middleName, lastName, type, phone, sex, birthDate, address);
            if (id == null) { ra.addFlashAttribute("warn", NEED_DETAILS); return "redirect:/app/donors"; }
            ra.addFlashAttribute("msg", "Donor added (" + id + ")");
        } catch (DataAccessException e) { ra.addFlashAttribute("warn", "Could not save the donor: " + e.getMostSpecificCause().getMessage()); }
        return "redirect:/app/donors";
    }

    @PostMapping("/app/donors/{id}/delete")
    public String deleteDonor(@PathVariable String id, RedirectAttributes ra) {
        try { blood.deleteDonor(id); ra.addFlashAttribute("msg", "Donor deleted"); }
        catch (DataAccessException e) { ra.addFlashAttribute("warn", "Could not delete: " + e.getMostSpecificCause().getMessage()); }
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

    private static final List<String> THEMES = List.of("s1", "s2", "s3", "s4"), ICONS = List.of("heart", "drop", "cross");
    private static final java.util.regex.Pattern IMG = java.util.regex.Pattern.compile("^(https?://|/)[^\\s'\"()<>\\\\]+$");

    @GetMapping("/app/banners")
    public String banners() {
        return "redirect:/app/dashboard";
    }

    private static String bannerError(String title, String subtitle, String theme, String icon, String image) {
        if (title.isBlank()) return "Enter a banner title.";
        if (title.length() > 60) return "Keep the title to 60 characters or fewer.";
        if (subtitle.length() > 120) return "Keep the subtitle to 120 characters or fewer.";
        if (!THEMES.contains(theme) || !ICONS.contains(icon)) return "Choose a colour and an icon from the list.";
        if (image != null && (image.length() > 500 || !IMG.matcher(image).matches())) return "The image link must start with https:// (or / for a file on this site).";
        return null;
    }

    private String upload(MultipartFile file, String link) throws java.io.IOException {
        if (file == null || file.isEmpty()) return link;
        byte[] b = file.getBytes();
        boolean png = b.length > 8 && (b[0] & 0xff) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
        boolean jpg = b.length > 3 && (b[0] & 0xff) == 0xff && (b[1] & 0xff) == 0xd8;
        if (!png && !jpg) throw new IllegalArgumentException("Not an image");
        return "/img/banner/" + features.saveImage(png ? "image/png" : "image/jpeg", b);
    }

    @PostMapping("/app/banners")
    public String addBanner(@RequestParam(defaultValue = "") String title, @RequestParam(defaultValue = "") String subtitle,
                            @RequestParam(defaultValue = "s1") String theme, @RequestParam(defaultValue = "heart") String icon,
                            @RequestParam(defaultValue = "") String imageUrl, @RequestParam(defaultValue = "false") boolean active,
                            @RequestParam(required = false) MultipartFile image, @RequestParam(defaultValue = "") String back, RedirectAttributes ra) {
        String next = "redirect:/app/dashboard";
        title = title.trim(); subtitle = subtitle.trim(); String img = blankToNull(imageUrl);
        String err = bannerError(title, subtitle, theme, icon, img);
        if (err != null) { ra.addFlashAttribute("warn", err); return next; }
        try { img = upload(image, img); blood.addBanner(title, subtitle, theme, icon, img, active); ra.addFlashAttribute("msg", "Banner added"); }
        catch (DataAccessException e) { ra.addFlashAttribute("warn", "Could not save the banner. Check the database connection."); }
        catch (java.io.IOException | IllegalArgumentException e) { ra.addFlashAttribute("warn", "Upload a PNG or JPG image."); }
        return next;
    }

    @PostMapping("/app/banners/{id}/edit")
    public String editBanner(@PathVariable long id, @RequestParam(defaultValue = "") String title, @RequestParam(defaultValue = "") String subtitle,
                             @RequestParam(defaultValue = "s1") String theme, @RequestParam(defaultValue = "heart") String icon,
                             @RequestParam(defaultValue = "") String imageUrl, @RequestParam(defaultValue = "false") boolean active,
                             @RequestParam(required = false) MultipartFile image, RedirectAttributes ra) {
        title = title.trim(); subtitle = subtitle.trim(); String img = blankToNull(imageUrl);
        String err = bannerError(title, subtitle, theme, icon, img);
        if (err != null) { ra.addFlashAttribute("warn", err); return "redirect:/app/dashboard"; }
        try { img = upload(image, img); blood.updateBanner(id, title, subtitle, theme, icon, img, active); ra.addFlashAttribute("msg", "Banner updated"); }
        catch (DataAccessException e) { ra.addFlashAttribute("warn", "Could not save the banner. Check the database connection."); }
        catch (java.io.IOException | IllegalArgumentException e) { ra.addFlashAttribute("warn", "Upload a PNG or JPG image."); }
        return "redirect:/app/dashboard";
    }

    @PostMapping("/app/banners/{id}/toggle")
    public String toggleBanner(@PathVariable long id, RedirectAttributes ra) {
        try { blood.toggleBanner(id); ra.addFlashAttribute("msg", "Banner visibility changed"); }
        catch (DataAccessException e) { ra.addFlashAttribute("warn", "Could not update the banner."); }
        return "redirect:/app/dashboard";
    }

    @PostMapping("/app/banners/{id}/move")
    public String moveBanner(@PathVariable long id, @RequestParam String dir, RedirectAttributes ra) {
        try { blood.moveBanner(id, dir.equals("up") ? -1 : 1); }
        catch (DataAccessException e) { ra.addFlashAttribute("warn", "Could not reorder the banner."); }
        return "redirect:/app/dashboard";
    }

    @PostMapping("/app/banners/{id}/delete")
    public String deleteBanner(@PathVariable long id, RedirectAttributes ra) {
        try { blood.deleteBanner(id); ra.addFlashAttribute("msg", "Banner deleted"); }
        catch (DataAccessException e) { ra.addFlashAttribute("warn", "Could not delete the banner."); }
        return "redirect:/app/dashboard";
    }
}