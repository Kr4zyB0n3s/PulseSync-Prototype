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
            for (String c : new String[]{"vices text", "remarks text", "verification text"})
                db.execute("alter table donors add column if not exists " + c);
        } catch (DataAccessException e) { LOG.warn("Could not add donor columns: {}", e.getMessage()); }
        prepareScreening();
        try {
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
    public String recordDonation(String donorId, LocalDate date, LocalDate expiry, int volume, String personnelId) {
        if (personnelId == null)
            throw new org.springframework.dao.DataIntegrityViolationException("Your login has no row in the personnel table, so the blood unit cannot be recorded.");
        String donationId = blood.record(donorId, 1, date);
        String bloodId = blood.nextBloodId();
        db.update("insert into blood_unit (blood_id, donations_id, personnel_id, blood_collection_date, blood_expiry_date, blood_volume, blood_status, units) "
                        + "values (?, ?, ?, cast(? as date), cast(? as date), ?, 'Available', 1)",
                bloodId, donationId, personnelId, date.toString(), expiry.toString(), volume);
        return bloodId;
    }

    public List<Map<String, Object>> units() {
        try {
            return db.queryForList("select u.blood_id as id, u.blood_id as code, coalesce(d.donors_id,'') as donor, coalesce(d.blood_type,'') as type, "
                    + "u.blood_volume::int as volume, '' as bag, to_char(u.blood_collection_date,'DD-Mon-YYYY') as collected, "
                    + "to_char(u.blood_expiry_date,'DD-Mon-YYYY') as expires, (u.blood_expiry_date - current_date) as days, '' as remarks, "
                    + "case when u.blood_status in ('Available','Reserved') and u.blood_expiry_date < current_date then 'Expired' else u.blood_status end as status, "
                    + "u.blood_status as saved from blood_unit u left join donations d on d.donations_id = u.donations_id order by u.blood_id");
        } catch (DataAccessException e) { LOG.warn("Could not read blood units: {}", e.getMessage()); return List.of(); }
    }

    private static boolean inStock(String s) { return s.equals("Available") || s.equals("Reserved"); }

    @Transactional
    public String updateUnit(String id, String status, String remarks) {
        if (!List.of("Available", "Reserved", "Dispatched", "Expired").contains(status)) return "Choose a valid status.";
        List<Map<String, Object>> r = db.queryForList("select u.blood_status as status, d.blood_type, (u.blood_expiry_date < current_date) as past "
                + "from blood_unit u left join donations d on d.donations_id = u.donations_id where u.blood_id = ? for update of u", id);
        if (r.isEmpty()) return "That blood unit no longer exists.";
        String old = (String) r.get(0).get("status"), type = (String) r.get(0).get("blood_type");
        if (!old.equals(status)) {
            if (!inStock(old)) return "A " + old.toLowerCase(Locale.ROOT) + " unit cannot change status.";
            if (Boolean.TRUE.equals(r.get(0).get("past")) && !status.equals("Expired")) return "This unit is past its expiry date. Mark it Expired.";
            if (status.equals("Dispatched")) db.update("insert into dispatches (blood_type, units) values (?, 1)", type);
        }
        db.update("update blood_unit set blood_status = ? where blood_id = ?", status, id);
        return null;
    }

    @Transactional
    public String deleteUnit(String id) {
        return db.update("delete from blood_unit where blood_id = ?", id) == 0 ? "That blood unit no longer exists." : null;
    }

    public void syncUnits(String type) { }

    private static String text(String v) { return v == null || v.isBlank() ? null : v.trim(); }
    private static String num(String v) { return v != null && v.trim().matches("\\d+(\\.\\d+)?") ? v.trim() : null; }

    private static final String[] SCREEN_COLS = {"height numeric", "weight numeric", "temperature numeric", "age_recorded int",
            "bp_systolic int", "bp_diastolic int", "pulse_rate int", "hemoglobin numeric", "valid_id boolean", "consent boolean",
            "vices text", "remarks text", "screened_at timestamptz default now()"};
    private String screenPk;
    private boolean screenPkText;
    private boolean screenPkUuid;

    void prepareScreening() {
        try {
            db.execute("create table if not exists donor_screening (donor_id text not null)");
            for (String c : SCREEN_COLS) db.execute("alter table donor_screening add column if not exists " + c);
            List<Map<String, Object>> pk = db.queryForList("select a.attname as col, format_type(a.atttypid, a.atttypmod) as typ, "
                    + "pg_get_expr(d.adbin, d.adrelid) as def from pg_index i join pg_attribute a on a.attrelid = i.indrelid and a.attnum = any(i.indkey) "
                    + "left join pg_attrdef d on d.adrelid = a.attrelid and d.adnum = a.attnum "
                    + "where i.indrelid = 'public.donor_screening'::regclass and i.indisprimary");
            if (!pk.isEmpty() && pk.get(0).get("def") == null) {
                String col = (String) pk.get(0).get("col"), typ = String.valueOf(pk.get(0).get("typ"));
                if (!col.equals("donor_id")) { screenPk = col; screenPkUuid = typ.startsWith("uuid"); screenPkText = typ.startsWith("text") || typ.startsWith("character"); }
            }
            migrateDonorColumns();
        } catch (DataAccessException e) { LOG.warn("Could not prepare donor_screening: {}", e.getMessage()); }
    }

    /** Copies eligibility data that older versions kept on the donors table into donor_screening (once, per donor). */
    private void migrateDonorColumns() {
        try {
            List<String> have = db.queryForList("select column_name from information_schema.columns where table_schema = 'public' and table_name = 'donors'", String.class);
            String[] cols = {"height", "weight", "temperature", "age_recorded", "bp_systolic", "bp_diastolic", "pulse_rate", "hemoglobin", "valid_id", "consent", "vices", "remarks"};
            List<String> use = new java.util.ArrayList<>();
            for (String c : cols) if (have.contains(c)) use.add(c);
            if (use.isEmpty()) return;
            for (Map<String, Object> d : db.queryForList("select donors_id, " + String.join(", ", use) + " from donors o where not exists (select 1 from donor_screening s where s.donor_id = o.donors_id)")) {
                if (use.stream().allMatch(c -> d.get(c) == null)) continue;
                String id = (String) d.get("donors_id");
                insertScreening(id);
                for (String c : use) if (d.get(c) != null) db.update("update donor_screening set " + c + " = ? where donor_id = ?", d.get(c), id);
            }
        } catch (DataAccessException e) { LOG.warn("Could not move old donor columns into donor_screening: {}", e.getMessage()); }
    }

    private void insertScreening(String donorId) {
        if (screenPk == null) { db.update("insert into donor_screening (donor_id) values (?)", donorId); return; }
        if (screenPkUuid) { db.update("insert into donor_screening (" + screenPk + ", donor_id) values (gen_random_uuid(), ?)", donorId); return; }
        if (!screenPkText) { db.update("insert into donor_screening (donor_id, " + screenPk + ") values (?, (select coalesce(max(" + screenPk + "), 0) + 1 from donor_screening))", donorId); return; }
        Integer n = db.queryForObject("select coalesce(max(cast(substring(" + screenPk + " from '(\\d+)$') as int)), 0) from donor_screening", Integer.class);
        db.update("insert into donor_screening (" + screenPk + ", donor_id) values (?, ?)", "DS-" + String.format("%03d", (n == null ? 0 : n) + 1), donorId);
    }

    /**
     * Saves the eligibility check into donor_screening. A blank number never wipes a saved value.
     * @param trustForm true when the edit form was pre-filled from the database, so blank optional text / unticked boxes are deliberate.
     */
    @Transactional
    public void saveScreening(String donorId, Map<String, String> p, boolean trustForm) {
        boolean has = !db.queryForList("select 1 from donor_screening where donor_id = ?", donorId).isEmpty();
        if (!has) insertScreening(donorId);
        String sys = num(first(p, "systolic", "bp_systolic")), dia = num(first(p, "diastolic", "bp_diastolic")), pul = num(first(p, "pulse", "pulse_rate"));
        boolean setFlags = trustForm || !has || p.containsKey("validId") || p.containsKey("consent");
        db.update("update donor_screening set height = coalesce(cast(? as numeric), height), weight = coalesce(cast(? as numeric), weight), "
                        + "temperature = coalesce(cast(? as numeric), temperature), age_recorded = coalesce(cast(cast(? as numeric) as int), age_recorded), "
                        + "bp_systolic = coalesce(cast(cast(? as numeric) as int), bp_systolic), bp_diastolic = coalesce(cast(cast(? as numeric) as int), bp_diastolic), "
                        + "pulse_rate = coalesce(cast(cast(? as numeric) as int), pulse_rate), hemoglobin = coalesce(cast(? as numeric), hemoglobin), screened_at = now() "
                        + "where donor_id = ?",
                num(p.get("height")), num(p.get("weight")), num(p.get("temperature")), num(p.get("age")), sys, dia, pul, num(p.get("hemoglobin")), donorId);
        if (setFlags)
            db.update("update donor_screening set valid_id = ?, consent = ? where donor_id = ?",
                    p.containsKey("validId") || "Yes".equals(p.get("valid_id")), p.containsKey("consent") || "Yes".equals(p.get("consent")), donorId);
        if (trustForm) db.update("update donor_screening set vices = ?, remarks = ? where donor_id = ?", text(p.get("vices")), text(p.get("remarks")), donorId);
        else db.update("update donor_screening set vices = coalesce(?, vices), remarks = coalesce(?, remarks) where donor_id = ?", text(p.get("vices")), text(p.get("remarks")), donorId);
    }
    private static String first(Map<String, String> p, String a, String b) { return p.get(a) != null && !p.get(a).isBlank() ? p.get(a) : p.get(b); }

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
        m.put("date", d.format(DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH)));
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