package com.pulsesync;

import org.springframework.dao.DataAccessException;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Controller
public class FeatureController {
    private final FeatureService features;
    public FeatureController(FeatureService features) { this.features = features; }

    @PostMapping("/app/inventory/unit/{id}")
    public String updateUnit(@PathVariable String id, @RequestParam String status,
                             @RequestParam(defaultValue = "") String remarks, RedirectAttributes ra) {
        try {
            String err = features.updateUnit(id, status, remarks.trim());
            ra.addFlashAttribute(err == null ? "msg" : "warn", err == null ? "Blood unit updated" : err);
        } catch (DataAccessException e) { ra.addFlashAttribute("warn", "Could not update the unit: " + e.getMostSpecificCause().getMessage()); }
        return "redirect:/app/inventory";
    }

    @PostMapping("/app/inventory/unit/{id}/delete")
    public String deleteUnit(@PathVariable String id, RedirectAttributes ra) {
        try {
            String err = features.deleteUnit(id);
            ra.addFlashAttribute(err == null ? "msg" : "warn", err == null ? "Blood unit deleted" : err);
        } catch (DataAccessException e) { ra.addFlashAttribute("warn", "Could not delete the unit: " + e.getMostSpecificCause().getMessage()); }
        return "redirect:/app/inventory";
    }

    @PostMapping("/app/donors/{id}/verify")
    public String verify(@PathVariable String id, @RequestParam String status, RedirectAttributes ra) {
        if (!status.equals("Verified") && !status.equals("For Testing")) { ra.addFlashAttribute("warn", "Choose a valid status."); return "redirect:/app/donors"; }
        try { features.verify(id, status); ra.addFlashAttribute("msg", "Donor marked " + status); }
        catch (DataAccessException e) { ra.addFlashAttribute("warn", "Could not update the donor."); }
        return "redirect:/app/donors";
    }

    private String saveDrive(Long id, String title, String venue, String date, String time, RedirectAttributes ra) {
        LocalDate d = null;
        try { d = LocalDate.parse(date); } catch (RuntimeException ignored) { }
        if (title.isBlank() || venue.isBlank() || time.isBlank() || d == null) {
            ra.addFlashAttribute("warn", "Enter the drive's title, venue, date and time.");
            return "redirect:/app/dashboard";
        }
        try {
            if (id == null) features.addDrive(title.trim(), venue.trim(), d, time.trim());
            else features.updateDrive(id, title.trim(), venue.trim(), d, time.trim());
            ra.addFlashAttribute("msg", id == null ? "Blood drive added" : "Blood drive updated");
        } catch (DataAccessException e) { ra.addFlashAttribute("warn", "Could not save the blood drive."); }
        return "redirect:/app/dashboard";
    }

    @PostMapping("/app/drives")
    public String addDrive(@RequestParam String title, @RequestParam String venue, @RequestParam String date,
                           @RequestParam String time, RedirectAttributes ra) { return saveDrive(null, title, venue, date, time, ra); }

    @PostMapping("/app/drives/{id}/edit")
    public String editDrive(@PathVariable long id, @RequestParam String title, @RequestParam String venue, @RequestParam String date,
                            @RequestParam String time, RedirectAttributes ra) { return saveDrive(id, title, venue, date, time, ra); }

    @PostMapping("/app/drives/{id}/toggle")
    public String toggleDrive(@PathVariable long id, RedirectAttributes ra) {
        try { features.toggleDrive(id); ra.addFlashAttribute("msg", "Drive visibility changed"); }
        catch (DataAccessException e) { ra.addFlashAttribute("warn", "Could not update the drive."); }
        return "redirect:/app/dashboard";
    }

    @PostMapping("/app/drives/{id}/delete")
    public String deleteDrive(@PathVariable long id, RedirectAttributes ra) {
        try { features.deleteDrive(id); ra.addFlashAttribute("msg", "Drive deleted"); }
        catch (DataAccessException e) { ra.addFlashAttribute("warn", "Could not delete the drive."); }
        return "redirect:/app/dashboard";
    }

    @GetMapping("/img/banner/{id}")
    public ResponseEntity<byte[]> bannerImage(@PathVariable long id) {
        List<Map<String, Object>> r = features.image(id);
        if (r.isEmpty()) return ResponseEntity.notFound().build();
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofDays(7)))
                .contentType(MediaType.parseMediaType((String) r.get(0).get("content_type")))
                .body((byte[]) r.get(0).get("data"));
    }

    @ControllerAdvice
    static class UploadErrors {
        @ExceptionHandler(MaxUploadSizeExceededException.class)
        public String tooBig(RedirectAttributes ra) {
            ra.addFlashAttribute("warn", "That image is too large. The limit is 2 MB.");
            return "redirect:/app/dashboard";
        }
    }
}
