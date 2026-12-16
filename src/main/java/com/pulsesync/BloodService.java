package com.pulsesync;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import org.springframework.dao.DataAccessException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class BloodService {
    public static final int LOW = 10;
    private final JdbcTemplate db;
    public BloodService(JdbcTemplate db) { this.db = db; }

    public static final int SHELF_DAYS = 35;

    private static final String INV = "(select t.blood_type, coalesce(sum(u.units), 0)::int as units, "
            + "coalesce(sum(u.units) filter (where u.blood_status = 'Reserved'), 0)::int as reserved "
            + "from unnest(array['A+','A-','B+','B-','AB+','AB-','O+','O-']) as t(blood_type) "
            + "left join (select bu.units, bu.blood_status, bu.blood_expiry_date, coalesce(bu.blood_type, dn.blood_type) as blood_type "
            + "from blood_unit bu left join donations dd on dd.donations_id = bu.donations_id "
            + "left join donors dn on dn.donors_id = dd.donors_id) u on u.blood_type = t.blood_type "
            + "and u.blood_status in ('Available','Reserved') "
            + "and u.blood_expiry_date >= current_date "
            + "group by t.blood_type) inv";


    @jakarta.annotation.PostConstruct
    void initScreenings() {
        try {
            db.execute("create table if not exists screenings (id bigserial primary key, eligible boolean not null, created_at timestamptz not null default now())");
        } catch (DataAccessException ignored) { }
    }

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(BloodService.class);

    @jakarta.annotation.PostConstruct
    void initExtras() {
        try {
        } catch (DataAccessException e) { LOG.warn("Could not add the extra donor columns: {}", e.getMessage()); }
        try {
            boolean fresh = db.queryForObject("select to_regclass('public.banners') is null", Boolean.class);
            db.execute("create table if not exists banners (id bigserial primary key, title text not null, subtitle text not null default '', "
                    + "theme text not null default 's1', icon text not null default 'heart', image_url text, sort_order int not null default 0, "
                    + "active boolean not null default true, created_at timestamptz not null default now())");
            if (fresh) {
                int n = 0;
                for (Map<String, Object> b : DEFAULT_BANNERS)
                    db.update("insert into banners (title, subtitle, theme, icon, sort_order) values (?,?,?,?,?)", b.get("title"), b.get("subtitle"), b.get("theme"), b.get("icon"), ++n);
            }
        } catch (DataAccessException e) { LOG.warn("Could not prepare the banners table: {}", e.getMessage()); }
    }

    public void logScreening(boolean eligible) {
        try { db.update("insert into screenings (eligible) values (?)", eligible); } catch (DataAccessException ignored) { }
    }

    public Map<String, Object> screeningToday() {
        try {
            return db.queryForMap("select count(*) as screened, count(*) filter (where not eligible) as deferred from screenings "
                    + "where (created_at at time zone 'Asia/Manila')::date = (now() at time zone 'Asia/Manila')::date");
        } catch (DataAccessException e) { return Map.of("screened", 0L, "deferred", 0L); }
    }

    public List<Map<String, Object>> expiring() {
        try {
            return db.queryForList("select coalesce(u.blood_type, o.blood_type) as blood_type, sum(u.units)::int as units from blood_unit u "
                    + "left join donations d on d.donations_id = u.donations_id left join donors o on o.donors_id = d.donors_id "
                    + "where u.blood_status in ('Available','Reserved') and u.blood_expiry_date between current_date and current_date + 2 "
                    + "group by coalesce(u.blood_type, o.blood_type) order by units desc");
        } catch (DataAccessException e) { return List.of(); }
    }

    public int stockOf(String type) {
        List<Integer> r = db.queryForList("select units from " + INV + " where blood_type = ?", Integer.class, type);
        return r.isEmpty() || r.get(0) == null ? 0 : r.get(0);
    }

    public List<Map<String, Object>> drives(String q) {
        String like = "%" + (q == null ? "" : q.trim()) + "%";
        return db.queryForList("select * from blood_drives where drive_date >= current_date and (title ilike ? or location ilike ?) order by drive_date", like, like);
    }

    public List<Map<String, Object>> searchType(String q) {
        return db.queryForList("select * from " + INV + " where blood_type ilike ? order by blood_type", q.trim() + "%");
    }
    public List<Map<String, Object>> inventory() { return db.queryForList("select * from " + INV + " order by blood_type"); }
    public List<Map<String, Object>> lowStock() { return db.queryForList("select * from " + INV + " where units < ? order by units", LOW); }
    public Map<String, Object> summary() {

        return db.queryForMap("select (select count(*) from donations where donated_on = current_date) as donations_today, "
                + "(select coalesce(sum(bu.units),0) from donations d join blood_unit bu on bu.donations_id = d.donations_id where d.donated_on = current_date) as units_today, "
                + "(select coalesce(sum(units),0) from blood_unit) as total_units, "
                + "(select count(*) from donors) as donors, "
                + "(select count(*) from donations) as donations_total");
    }

    public List<Map<String, Object>> donors() {
        return db.queryForList("select * from donors order by last_name, first_name");
    }

    public List<Map<String, Object>> donations() {
        return db.queryForList("select to_char(d.donated_on, 'DD-Mon-YYYY') as donated_on, coalesce(bu.blood_type, o.blood_type) as blood_type, bu.units, concat_ws(' ', o.first_name, o.last_name) as full_name, upper(left(d.donors_id::text, 8)) as donor_code from donations d left join donors o on o.donors_id = d.donors_id left join blood_unit bu on bu.donations_id = d.donations_id order by d.created_at desc limit 15");
    }



    @Transactional
    public String record(String donorId, int units, LocalDate date) {
        String donationId = db.queryForObject(
                "INSERT INTO donations (donors_id, donated_on) " +
                        "VALUES (?, ?) RETURNING donations_id",
                String.class, donorId, date
        );
        db.update(
                "UPDATE donors SET last_donation = ? WHERE donors_id = ?",
                date, donorId
        );
        return donationId;
    }

    public String nextBloodId() {
        Integer n = db.queryForObject("select coalesce(max(cast(substring(blood_id from '^BU-(\\d+)$') as int)), 0) from blood_unit", Integer.class);
        return "BU-" + String.format("%03d", (n == null ? 0 : n) + 1);
    }

    public List<String> deferralReasons(String sex, int age, int sys, int dia, int pulse, double temp, double weight, double hb, boolean validId, boolean consent) {
        List<String> r = new java.util.ArrayList<>();
        if (age < 16 || age > 65) r.add("age must be between 16 and 65");
        if (weight < 50) r.add("weight is below 50 kg");
        if (temp > 37.5) r.add("temperature is above 37.5 °C");
        if (sys < 90 || sys > 180 || dia < 50 || dia > 100) r.add("blood pressure is out of range");
        if (pulse < 50 || pulse > 100) r.add("pulse rate is out of range");
        double minHb = "Female".equalsIgnoreCase(sex) ? 125 : 130;
        if (hb < minHb) r.add("hemoglobin is below " + (int) minHb + " g/L");
        if (!validId) r.add("valid ID missing");
        if (!consent) r.add("consent form missing");
        return r;
    }

    private static String nz(String v) { return v == null ? "" : v.trim(); }

    private String nextDonorId() {
        Integer n = db.queryForObject("select coalesce(max(cast(substring(donors_id from '^BD-(\\d+)$') as int)), 0) from donors", Integer.class);
        return "BD-" + String.format("%03d", (n == null ? 0 : n) + 1);
    }
    private String nextMedicalHistoryId() {
        Integer n = db.queryForObject("select coalesce(max(cast(substring(medical_history_id from '^MH-(\\d+)$') as int)), 0) from medical_history", Integer.class);
        return "MH-" + String.format("%03d", (n == null ? 0 : n) + 1);
    }

    @Transactional
    public String findOrCreateDonor(String first, String middle, String last, String type, String contact, String sex, String dob, String address) {
        List<String> found = db.queryForList("select donors_id from donors where lower(first_name) = lower(?) and lower(coalesce(middle_name,'')) = lower(?) "
                        + "and lower(last_name) = lower(?) and blood_type = ? and coalesce(contact,'') = ? limit 1",
                String.class, first.trim(), nz(middle), last.trim(), type, nz(contact));
        if (!found.isEmpty()) return found.get(0);
        String sx = blank(sex), d = dateOrNull(dob), ad = blank(address);
        if (sx == null || d == null || ad == null) return null;
        String id = nextDonorId();
        db.update("insert into donors (donors_id, first_name, middle_name, last_name, blood_type, contact, sex, dob, address, created_at) "
                + "values (?,?,?,?,?,?,?,cast(? as date),?, now())", id, first.trim(), nz(middle), last.trim(), type, nz(contact), sx, d, ad);
        return id;
    }

    public String roleOf(String email, String accountType) {
        try {
            List<String> r = db.queryForList("select role from user_roles where lower(email) = lower(?)", String.class, email);
            if (!r.isEmpty()) return r.get(0);
        } catch (DataAccessException e) {                                      }
        return accountType.equals("staff") || accountType.equals("user") ? accountType : "admin";
    }

    public Map<String, Object> profile(String email) {
        Map<String, Object> out = new java.util.HashMap<>();
        for (String k : List.of("full_name", "contact", "sex", "birth_date", "address", "blood_type", "position", "organization", "completed")) out.put(k, null);
        try {
            List<Map<String, Object>> r = db.queryForList("select * from profiles where lower(email) = lower(?)", email);
            if (!r.isEmpty()) out.putAll(r.get(0));
        } catch (DataAccessException ignored) { }
        return out;
    }

    public boolean profileDone(String email) {
        try {
            Boolean b = db.queryForObject("select coalesce(bool_or(completed), false) from profiles where lower(email) = lower(?)", Boolean.class, email);
            return Boolean.TRUE.equals(b);
        } catch (DataAccessException e) { return true; }
    }

    public void seedProfile(String email, String fullName, String organization) {
        try {
            db.update("insert into profiles (email, full_name, organization) values (lower(?), ?, ?) on conflict (email) do nothing", email, fullName, organization);
        } catch (DataAccessException ignored) { }
    }
    public void saveProfile(String email, String fullName, String contact, String sex, java.time.LocalDate birth, String address,
                            String bloodType, String position, String organization) {
        db.update("""
                insert into profiles (email, full_name, contact, sex, birth_date, address, blood_type, position, organization, completed, updated_at)
                values (lower(?), ?, ?, ?, cast(? as date), ?, ?, ?, ?, true, now())
                on conflict (email) do update set full_name = excluded.full_name, contact = excluded.contact, sex = excluded.sex,
                  birth_date = excluded.birth_date, address = excluded.address, blood_type = excluded.blood_type,
                  position = excluded.position, organization = excluded.organization, completed = true, updated_at = now()
                """, email, fullName, contact, sex, birth == null ? null : birth.toString(), address, bloodType, position, organization);
    }
    public void setRole(String email, String role) {
        db.update("insert into user_roles (email, role) values (lower(?), ?) on conflict (email) do update set role = excluded.role", email, role);
    }
    public void deleteRole(String email) { db.update("delete from user_roles where lower(email) = lower(?)", email); }
    public List<Map<String, Object>> staff() {
        try { return db.queryForList("select email from user_roles where role = 'staff' order by email"); }
        catch (DataAccessException e) { return List.of(); }
    }
    @Transactional
    public void deleteDonor(String id) {
        db.update("delete from medical_history where donor_id = ?", id);
        db.update("delete from donor_screening where donor_id = ?", id);
        db.update("delete from donations where donors_id = ?", id);
        db.update("delete from donors where donors_id = ?", id);
    }

    private long count(String sql) {
        try { Long v = db.queryForObject(sql, Long.class); return v == null ? 0 : v; } catch (DataAccessException e) { return 0; }
    }

    public Map<String, Object> overview() {
        Map<String, Object> o = new java.util.HashMap<>();
        o.put("total_units", count("select coalesce(sum(units),0) from " + INV));
        o.put("reserved", count("select coalesce(sum(least(reserved, units)),0) from " + INV));
        o.put("dispatched", count("select coalesce(sum(units),0) from dispatches"));
        o.put("requests", count("select count(*) from dispatches"));
        o.put("donors", count("select count(*) from donors"));
        o.put("low", count("select count(*) from " + INV + " where units < " + LOW));
        return o;
    }

    public List<Map<String, Object>> monthly() {
        try {
            return db.queryForList("select to_char(m,'Mon') as label, "
                    + "coalesce((select sum(units) from blood_unit where date_trunc('month',blood_collection_date) = m),0)::int as donated, "
                    + "coalesce((select sum(units) from dispatches where date_trunc('month',created_at) = m),0)::int as dispatched "
                    + "from generate_series(date_trunc('month',current_date) - interval '5 months', date_trunc('month',current_date), interval '1 month') m order by m");
        } catch (DataAccessException e) { return List.of(); }
    }

    private int move(String type, int n, String from, String to) {
        return db.update("update blood_unit set blood_status = ? where blood_id in ("
                + "select u.blood_id from blood_unit u join donations d on d.donations_id = u.donations_id "
                + "join donors o on o.donors_id = d.donors_id "
                + "where coalesce(u.blood_type, o.blood_type) = ? and u.blood_status in (" + from + ") and u.blood_expiry_date >= current_date "
                + "order by (u.blood_status = 'Reserved'), u.blood_expiry_date, u.blood_id limit ?)", to, type, n);
    }

    @Transactional
    public void adjustStock(String type, int units, String action) {
        switch (action) {
            case "dispatch" -> {
                int n = move(type, units, "'Available','Reserved'", "Dispatched");
                if (n > 0) db.update("insert into dispatches (blood_type, units) values (?, ?)", type, n);
            }
            case "reserve" -> move(type, units, "'Available'", "Reserved");
            case "release" -> move(type, units, "'Reserved'", "Available");
            default -> throw new IllegalArgumentException("Unknown action");
        }
    }

    private static final String STATUS = "coalesce(verification, 'For Testing')";

    private static final String FULL_NAME = "concat_ws(' ', first_name, nullif(middle_name,''), last_name)";

    public List<Map<String, Object>> donorList() {
        return db.queryForList("select donors_id as id, donors_id as code, " + FULL_NAME + " as full_name, coalesce(blood_type,'') as blood_type, "
                + STATUS + " as status from donors order by created_at, donors_id");
    }

    /** Latest donor_screening row (height, weight, temperature, age_recorded, bp, pulse, hemoglobin, valid_id, consent, vices, remarks). */
    public Map<String, Object> screening(String donorId) {
        try {
            List<Map<String, Object>> r = db.queryForList("select height, weight, temperature, age_recorded, bp_systolic, bp_diastolic, pulse_rate, hemoglobin, "
                    + "valid_id, consent, vices, remarks from donor_screening where donor_id = ? order by screened_at desc nulls last limit 1", donorId);
            return r.isEmpty() ? Map.of() : r.get(0);
        } catch (DataAccessException e) { LOG.warn("Could not read donor_screening for {}: {}", donorId, e.getMessage()); return Map.of(); }
    }

    public Map<String, Object> donorRecord(String id) {
        List<Map<String, Object>> r = db.queryForList("select d.*, d.donors_id as id, d.donors_id as code, " + FULL_NAME + " as full_name, d.dob as birth_date, "
                + STATUS + " as status, case when d.dob is null then null else date_part('year', age(d.dob))::int end as age from donors d where d.donors_id = ?", id);
        if (r.isEmpty()) return Map.of();
        Map<String, Object> out = new java.util.HashMap<>(r.get(0));
        Object ld = out.get("last_donation");
        if (ld instanceof java.sql.Date sd) out.put("next_eligible", sd.toLocalDate().plusDays(56).toString());
        else if (ld instanceof LocalDate d) out.put("next_eligible", d.plusDays(56).toString());
        out.putAll(screening(id));
        if (out.get("height") instanceof Number h && out.get("weight") instanceof Number w && h.doubleValue() > 0) {
            double m = h.doubleValue() / 100;
            out.put("bmi", String.format(java.util.Locale.ROOT, "%.1f", w.doubleValue() / (m * m)));
        }
        try {
            List<Map<String, Object>> mh = db.queryForList("select history_details as medical_history, recent_travel, medications as medication from medical_history "
                    + "where donor_id = ? order by recorded_date desc, medical_history_id desc limit 1", id);
            if (!mh.isEmpty()) out.putAll(mh.get(0));
        } catch (DataAccessException e) { LOG.warn("Could not read medical history for {}: {}", id, e.getMessage()); }
        out.putAll(donationStats(id));
        return out;
    }

    public void updateDonor(String id, Map<String, String> p) {
        db.update("update donors set first_name = ?, middle_name = ?, last_name = ?, blood_type = ?, contact = ?, "
                        + "dob = coalesce(cast(? as date), dob), sex = coalesce(?, sex), address = coalesce(?, address) where donors_id = ?",
                nz(p.get("firstName")), nz(p.get("middleName")), nz(p.get("lastName")), p.get("type"), nz(p.get("contact")),
                dateOrNull(p.get("birth_date")), blank(p.get("sex")), blank(p.get("address")), id);
    }

    /** is_authorized_email: only emails that exist in the personnel table may sign up. */
    public boolean isAuthorizedEmail(String email) {
        if (email == null || email.isBlank()) return false;
        try {
            Boolean ok = db.queryForObject("select exists (select 1 from personnel where lower(trim(personnel_email)) = lower(trim(?))) as is_authorized_email",
                    Boolean.class, email);
            return Boolean.TRUE.equals(ok);
        } catch (DataAccessException e) { LOG.warn("is_authorized_email failed for {}: {}", email, e.getMessage()); return false; }
    }

    public String personnelIdByEmail(String email) {
        if (email == null) return null;
        try {
            List<String> r = db.queryForList("select personnel_id from personnel where lower(personnel_email) = lower(?) limit 1", String.class, email);
            return r.isEmpty() ? null : r.get(0);
        } catch (DataAccessException e) { return null; }
    }

    @Transactional
    public boolean saveMedicalHistory(String donorId, String email, String details, String travel, String meds, boolean clearBlanks) {
        String d = blank(details), t = blank(travel), m = blank(meds);
        List<String> ex = db.queryForList("select medical_history_id from medical_history where donor_id = ? order by recorded_date desc, medical_history_id desc limit 1", String.class, donorId);
        if (!ex.isEmpty()) {
            if (clearBlanks)
                db.update("update medical_history set history_details = ?, recent_travel = ?, medications = ?, recorded_date = current_date where medical_history_id = ?",
                        d == null ? "None reported" : d, t, m, ex.get(0));
            else if (d != null || t != null || m != null)
                db.update("update medical_history set history_details = coalesce(?, history_details), recent_travel = coalesce(?, recent_travel), "
                        + "medications = coalesce(?, medications), recorded_date = current_date where medical_history_id = ?", d, t, m, ex.get(0));
            return true;
        }
        if (d == null && t == null && m == null) return true;
        String who = personnelIdByEmail(email);
        if (who == null) return false;
        db.update("insert into medical_history (medical_history_id, donor_id, recorded_by, history_details, recent_travel, medications, recorded_date) values (?,?,?,?,?,?,current_date)",
                nextMedicalHistoryId(), donorId, who, d == null ? "None reported" : d, t, m);
        return true;
    }

    public static final List<Map<String, Object>> DEFAULT_BANNERS = List.of(
            Map.of("title", "Let\u2019s do it together", "subtitle", "Donate blood. Give hope.", "theme", "s1", "icon", "heart", "image_url", "", "active", true),
            Map.of("title", "Save a life", "subtitle", "One donation can help up to three people.", "theme", "s2", "icon", "drop", "image_url", "", "active", true),
            Map.of("title", "Blood Donation Center", "subtitle", "Open to walk-ins every day.", "theme", "s3", "icon", "cross", "image_url", "", "active", true),
            Map.of("title", "Be a hero today", "subtitle", "Together, we keep life flowing.", "theme", "s4", "icon", "heart", "image_url", "", "active", true));

    public List<Map<String, Object>> banners() {
        try { return db.queryForList("select * from banners order by sort_order, id"); }
        catch (DataAccessException e) { return List.of(); }
    }
    public List<Map<String, Object>> activeBanners() {
        try { return db.queryForList("select * from banners where active order by sort_order, id"); }
        catch (DataAccessException e) { return DEFAULT_BANNERS; }
    }
    public void addBanner(String title, String subtitle, String theme, String icon, String imageUrl, boolean active) {
        db.update("insert into banners (title, subtitle, theme, icon, image_url, active, sort_order) values (?,?,?,?,?,?, (select coalesce(max(sort_order),0)+1 from banners))",
                title, subtitle, theme, icon, imageUrl, active);
    }
    public void updateBanner(long id, String title, String subtitle, String theme, String icon, String imageUrl, boolean active) {
        db.update("update banners set title = ?, subtitle = ?, theme = ?, icon = ?, image_url = ?, active = ? where id = ?", title, subtitle, theme, icon, imageUrl, active, id);
    }
    public void deleteBanner(long id) { db.update("delete from banners where id = ?", id); }
    public void toggleBanner(long id) { db.update("update banners set active = not active where id = ?", id); }
    @Transactional
    public void moveBanner(long id, int dir) {
        List<Long> ids = db.queryForList("select id from banners order by sort_order, id", Long.class);
        int i = ids.indexOf(id), j = i + (dir < 0 ? -1 : 1);
        if (i < 0 || j < 0 || j >= ids.size()) return;
        java.util.Collections.swap(ids, i, j);
        for (int k = 0; k < ids.size(); k++) db.update("update banners set sort_order = ? where id = ?", k + 1, ids.get(k));
    }

    private static String numOrNull(String v) {
        if (v == null || v.isBlank()) return null;
        try { Double.parseDouble(v.trim()); return v.trim(); } catch (NumberFormatException e) { return null; }
    }
    private static String dateOrNull(String v) {
        try { return v == null || v.isBlank() ? null : LocalDate.parse(v.trim()).toString(); } catch (RuntimeException e) { return null; }
    }
    private static String boolOrNull(String v) { return "true".equalsIgnoreCase(v) ? "true" : null; }

    public boolean saveDonorDetails(String id, Map<String, String> p, String email) {
        try {
            db.update("update donors set sex = coalesce(?, sex), dob = coalesce(cast(? as date), dob), address = coalesce(?, address) where donors_id = ?",
                    blank(p.get("sex")), dateOrNull(p.get("birth_date")), blank(p.get("address")), id);
            return saveMedicalHistory(id, email, p.get("medical_history"), p.get("recent_travel"), p.get("medication"), false);
        } catch (DataAccessException e) { LOG.warn("Could not save donor details for {}: {}", id, e.getMessage()); return false; }
    }

    private Map<String, Object> donationStats(String id) {
        Map<String, Object> o = new java.util.HashMap<>();
        o.put("total_donations", 0); o.put("total_units", 0); o.put("history", List.of());
        try {
            Map<String, Object> t = db.queryForMap("select count(distinct d.donations_id)::int as n, coalesce(sum(bu.units),0)::int as u from donations d "
                    + "left join blood_unit bu on bu.donations_id = d.donations_id where d.donors_id = ?", id);
            o.put("total_donations", t.get("n")); o.put("total_units", t.get("u"));
            o.put("history", db.queryForList("select d.donated_on, coalesce(bu.blood_type, o.blood_type) as blood_type, bu.units from donations d "
                    + "left join donors o on o.donors_id = d.donors_id left join blood_unit bu on bu.donations_id = d.donations_id "
                    + "where d.donors_id = ? order by d.donated_on desc, d.created_at desc limit 10", id));
        } catch (DataAccessException e) { LOG.warn("Could not read donations for {}: {}", id, e.getMessage()); }
        return o;
    }

    private static String blank(String v) { return v == null || v.isBlank() ? null : v.trim(); }
}