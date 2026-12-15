package com.pulsesync;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class FeatureService {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(FeatureService.class);
    private final JdbcTemplate db;
    private final BloodService blood;
    public FeatureService(JdbcTemplate db, BloodService blood) { this.db = db; this.blood = blood; }

    @jakarta.annotation.PostConstruct
    void init() {
        try {
            db.execute("create table if not exists dispatches (id bigserial primary key, blood_type text not null, "
                    + "units int not null, created_at timestamptz not null default now())");
        } catch (DataAccessException e) { LOG.warn("Could not prepare stock tables: {}", e.getMessage()); }
        try {
            for (String c : new String[]{"bp_systolic int", "bp_diastolic int", "pulse_rate int", "hemoglobin numeric",
                    "valid_id boolean", "consent boolean", "vices text", "remarks text", "verification text"})
                db.execute("alter table donors add column if not exists " + c);
        } catch (DataAccessException e) { LOG.warn("Could not add donor columns: {}", e.getMessage()); }
        try {
<<<<<<< HEAD
            boolean fresh = Boolean.TRUE.equals(db.queryForObject("select to_regclass('public.blood_unit') is null", Boolean.class));
            db.execute("create table if not exists blood_unit (id bigserial primary key, donor_id text, blood_type text not null, "
                    + "volume_ml int not null default 450, bag_no text, collected_on date not null, expires_on date not null, "
                    + "status text not null default 'Available', remarks text)");

            if (fresh)
                db.update("insert into blood_unit (donor_id, blood_type, collected_on, expires_on) "
                        + "select x.donors_id, x.blood_type, x.donated_on, x.donated_on + " + BloodService.SHELF_DAYS + " from ("
                        + "select d.*, row_number() over (partition by d.blood_type order by d.donated_on desc, d.created_at desc) as rn from donations d) x "
                        + "join blood_inventory i on i.blood_type = x.blood_type where x.rn <= i.units order by x.donated_on");
        } catch (DataAccessException e) { LOG.warn("Could not prepare blood_unit: {}", e.getMessage()); }
        try {
=======
>>>>>>> 6dd7530 (Updates)
            boolean fresh = Boolean.TRUE.equals(db.queryForObject("select to_regclass('public.home_drives') is null", Boolean.class));
            db.execute("create table if not exists home_drives (id bigserial primary key, title text not null, venue text not null, "
                    + "drive_date date not null, time_label text not null, active boolean not null default true)");
            if (fresh)
                for (String[] d : DEFAULT_DRIVES) addDrive(d[0], d[1], LocalDate.parse(d[2]), d[3]);
        } catch (DataAccessException e) { LOG.warn("Could not prepare home_drives: {}", e.getMessage()); }
        try {
            db.execute("create table if not exists banner_images (id bigserial primary key, content_type text not null, data bytea not null)");
        } catch (DataAccessException e) { LOG.warn("Could not prepare banner_images: {}", e.getMessage()); }
    }

    @Transactional
<<<<<<< HEAD
    public void recordDonation(String donorId, LocalDate date, LocalDate expiry, int volume, String bag) {
        blood.record(donorId, 1, date);
        db.update("update donors set last_donation = (select max(donated_on) from donations where donors_id = ?) where donors_id = ?", donorId, donorId);
        db.update("insert into blood_unit (donor_id, blood_type, volume_ml, bag_no, collected_on, expires_on) "
                + "select donors_id, blood_type, ?, ?, cast(? as date), cast(? as date) from donors where donors_id = ?",
                volume, bag, date.toString(), expiry.toString(), donorId);
=======
    public void recordDonation(String donorId, LocalDate date, LocalDate expiry, int volume, String personnelId) {
        if (personnelId == null)
            throw new org.springframework.dao.DataIntegrityViolationException("Your login has no row in the personnel table, so the blood unit cannot be recorded.");
        String donationId = blood.record(donorId, 1, date);
        db.update("insert into blood_unit (blood_id, donation_id, personnel_id, blood_collection_date, blood_expiry_date, blood_volume, blood_status, units) "
                        + "values (?, ?, ?, cast(? as date), cast(? as date), ?, 'Available', 1)",
                blood.nextBloodId(), donationId, personnelId, date.toString(), expiry.toString(), volume);
>>>>>>> 6dd7530 (Updates)
    }

    public List<Map<String, Object>> units() {
        try {
<<<<<<< HEAD
            return db.queryForList("select id, " + CODE + " as code, coalesce(donor_id,'') as donor, blood_type as type, volume_ml as volume, "
                    + "coalesce(bag_no,'') as bag, to_char(collected_on,'MM/DD/YYYY') as collected, to_char(expires_on,'MM/DD/YYYY') as expires, "
                    + "(expires_on - current_date) as days, coalesce(remarks,'') as remarks, "
                    + "case when status in ('Available','Reserved') and expires_on < current_date then 'Expired' else status end as status, "
                    + "status as saved from blood_unit order by id");
=======
            return db.queryForList("select u.blood_id as id, u.blood_id as code, coalesce(d.donors_id,'') as donor, coalesce(d.blood_type,'') as type, "
                    + "u.blood_volume::int as volume, '' as bag, to_char(u.blood_collection_date,'MM/DD/YYYY') as collected, "
                    + "to_char(u.blood_expiry_date,'MM/DD/YYYY') as expires, (u.blood_expiry_date - current_date) as days, '' as remarks, "
                    + "case when u.blood_status in ('Available','Reserved') and u.blood_expiry_date < current_date then 'Expired' else u.blood_status end as status, "
                    + "u.blood_status as saved from blood_unit u left join donations d on d.donations_id = u.donation_id order by u.blood_id");
>>>>>>> 6dd7530 (Updates)
        } catch (DataAccessException e) { LOG.warn("Could not read blood units: {}", e.getMessage()); return List.of(); }
    }

    private static boolean inStock(String s) { return s.equals("Available") || s.equals("Reserved"); }

    @Transactional
    public String updateUnit(String id, String status, String remarks) {
        if (!List.of("Available", "Reserved", "Dispatched", "Expired").contains(status)) return "Choose a valid status.";
<<<<<<< HEAD
        List<Map<String, Object>> r = db.queryForList("select status, blood_type, (expires_on < current_date) as past from blood_unit where id = ? for update", id);
=======
        List<Map<String, Object>> r = db.queryForList("select u.blood_status as status, d.blood_type, (u.blood_expiry_date < current_date) as past "
                + "from blood_unit u left join donations d on d.donations_id = u.donation_id where u.blood_id = ? for update of u", id);
>>>>>>> 6dd7530 (Updates)
        if (r.isEmpty()) return "That blood unit no longer exists.";
        String old = (String) r.get(0).get("status"), type = (String) r.get(0).get("blood_type");
        if (!old.equals(status)) {
            if (!inStock(old)) return "A " + old.toLowerCase(Locale.ROOT) + " unit cannot change status.";
            if (Boolean.TRUE.equals(r.get(0).get("past")) && !status.equals("Expired")) return "This unit is past its expiry date. Mark it Expired.";
            if (status.equals("Dispatched")) db.update("insert into dispatches (blood_type, units) values (?, 1)", type);
        }
<<<<<<< HEAD
        db.update("update blood_unit set status = ?, remarks = ? where id = ?", status, remarks, id);
=======
        db.update("update blood_unit set blood_status = ? where blood_id = ?", status, id);
>>>>>>> 6dd7530 (Updates)
        return null;
    }

    @Transactional
<<<<<<< HEAD
    public String deleteUnit(long id) {
        List<Map<String, Object>> r = db.queryForList("select status, blood_type from blood_unit where id = ? for update", id);
        if (r.isEmpty()) return "That blood unit no longer exists.";
        String status = (String) r.get(0).get("status"), type = (String) r.get(0).get("blood_type");
        if (inStock(status))
            db.update("update blood_inventory set units = greatest(units - 1, 0), reserved = least(greatest(coalesce(reserved,0) - ?, 0), greatest(units - 1, 0)) where blood_type = ?",
                    status.equals("Reserved") ? 1 : 0, type);
        db.update("delete from blood_unit where id = ?", id);
        return null;
    }

    public void syncUnits(String type) {
        try {
            db.update("update blood_unit set status = 'Dispatched', remarks = coalesce(remarks, 'Dispatched via Update Stock') where id in ("
                    + "select id from blood_unit where blood_type = ? and status in ('Available','Reserved') order by (status = 'Reserved'), expires_on, id "
                    + "limit greatest((select count(*) from blood_unit where blood_type = ? and status in ('Available','Reserved')) "
                    + "- coalesce((select units from blood_inventory where blood_type = ?), 0), 0))", type, type, type);
        } catch (DataAccessException e) { LOG.warn("Could not sync blood units: {}", e.getMessage()); }
=======
    public String deleteUnit(String id) {
        return db.update("delete from blood_unit where blood_id = ?", id) == 0 ? "That blood unit no longer exists." : null;
>>>>>>> 6dd7530 (Updates)
    }

    public void syncUnits(String type) { }

    private static String text(String v) { return v == null || v.isBlank() ? null : v.trim(); }
    private static String num(String v) { return v != null && v.trim().matches("\\d+(\\.\\d+)?") ? v.trim() : null; }

    public void saveExtras(String id, Map<String, String> p) {
        try {
            db.update("update donors set bp_systolic = coalesce(cast(cast(? as numeric) as int), bp_systolic), "
                            + "bp_diastolic = coalesce(cast(cast(? as numeric) as int), bp_diastolic), pulse_rate = coalesce(cast(cast(? as numeric) as int), pulse_rate), "
                            + "hemoglobin = coalesce(cast(? as numeric), hemoglobin), valid_id = ?, consent = ?, "
                            + "vices = coalesce(?, vices), remarks = coalesce(?, remarks) where donors_id = ?",
                    num(p.get("systolic")), num(p.get("diastolic")), num(p.get("pulse")), num(p.get("hemoglobin")),
                    p.containsKey("validId"), p.containsKey("consent"), text(p.get("vices")), text(p.get("remarks")), id);
        } catch (DataAccessException e) { LOG.warn("Could not save extra donor fields for {}: {}", id, e.getMessage()); }
    }

    public void editExtras(String id, Map<String, String> p) {
        db.update("update donors set bp_systolic = cast(cast(? as numeric) as int), bp_diastolic = cast(cast(? as numeric) as int), "
                        + "pulse_rate = cast(cast(? as numeric) as int), hemoglobin = cast(? as numeric), valid_id = ?, consent = ?, vices = ?, remarks = ? where donors_id = ?",
                num(p.get("bp_systolic")), num(p.get("bp_diastolic")), num(p.get("pulse_rate")), num(p.get("hemoglobin")),
                "Yes".equals(p.get("valid_id")), "Yes".equals(p.get("consent")), text(p.get("vices")), text(p.get("remarks")), id);
    }

    public void verify(String id, String status) { db.update("update donors set verification = ? where donors_id = ?", status, id); }

    public Map<String, String> verifications() {
        Map<String, String> out = new HashMap<>();
        try {
            for (Map<String, Object> r : db.queryForList("select donors_id, coalesce(verification,'For Testing') as v from donors"))
                out.put(String.valueOf(r.get("donors_id")), (String) r.get("v"));
        } catch (DataAccessException e) { LOG.warn("Could not read verification: {}", e.getMessage()); }
        return out;
    }

    public boolean donorExists(String id) {
        return !db.queryForList("select donors_id from donors where donors_id = ?", id).isEmpty();
    }

    private static final String[][] DEFAULT_DRIVES = {
            {"SM CDO Downtown Blood Drive", "Event Centre, 2nd Floor, SM CDO Downtown Premier", "2026-11-28", "9:00 AM - 4:00 PM"},
            {"USTP Cagayan de Oro Bloodletting Drive", "D.R.E.B. Memorial Hall", "2026-11-30", "9:00 AM - 4:00 PM"},
            {"Barangay Carmen Blood Drive", "Carmen Barangay Hall", "2026-12-03", "8:00 AM - 3:00 PM"},
            {"Limketkai Mall Blood Drive", "Limketkai Center Atrium", "2026-12-10", "10:00 AM - 5:00 PM"}};

    private static Map<String, Object> card(long id, String title, String venue, LocalDate d, String time, boolean active) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", id); m.put("title", title); m.put("venue", venue); m.put("time", time); m.put("active", active);
        m.put("iso", d.toString());
        m.put("day", d.format(DateTimeFormatter.ofPattern("dd", Locale.ENGLISH)));
        m.put("month", d.format(DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)));
        m.put("date", d.format(DateTimeFormatter.ofPattern("EEE, MMMM d, yyyy", Locale.ENGLISH)));
        return m;
    }

    public List<Map<String, Object>> drives(boolean activeOnly) {
        try {
            return db.query("select * from home_drives " + (activeOnly ? "where active " : "") + "order by drive_date, id",
                    (rs, i) -> card(rs.getLong("id"), rs.getString("title"), rs.getString("venue"),
                            rs.getDate("drive_date").toLocalDate(), rs.getString("time_label"), rs.getBoolean("active")));
        } catch (DataAccessException e) {
            return java.util.Arrays.stream(DEFAULT_DRIVES).map(d -> card(0, d[0], d[1], LocalDate.parse(d[2]), d[3], true)).toList();
        }
    }

    public void addDrive(String title, String venue, LocalDate date, String time) {
        db.update("insert into home_drives (title, venue, drive_date, time_label) values (?,?,cast(? as date),?)", title, venue, date.toString(), time);
    }
    public void updateDrive(long id, String title, String venue, LocalDate date, String time) {
        db.update("update home_drives set title = ?, venue = ?, drive_date = cast(? as date), time_label = ? where id = ?", title, venue, date.toString(), time, id);
    }
    public void toggleDrive(long id) { db.update("update home_drives set active = not active where id = ?", id); }
    public void deleteDrive(long id) { db.update("delete from home_drives where id = ?", id); }


    public long saveImage(String contentType, byte[] data) {
        return db.queryForObject("insert into banner_images (content_type, data) values (?,?) returning id", Long.class, contentType, data);
    }
    public List<Map<String, Object>> image(long id) { return db.queryForList("select content_type, data from banner_images where id = ?", id); }
}