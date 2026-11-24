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

    /** Whole blood is kept for 35 days; anything collected 33-35 days ago is "expiring in 48 hours". */
    public static final int SHELF_DAYS = 35;

    /** Every eligibility check that is submitted is logged here so the dashboard can show screened / deferred. */
    @jakarta.annotation.PostConstruct
    void initScreenings() {
        try {
            db.execute("create table if not exists screenings (id bigserial primary key, eligible boolean not null, created_at timestamptz not null default now())");
        } catch (DataAccessException ignored) { }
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
            return db.queryForList("select blood_type, sum(units)::int as units from donations "
                    + "where donated_on + " + SHELF_DAYS + " between current_date and current_date + 2 group by blood_type order by units desc");
        } catch (DataAccessException e) { return List.of(); }
    }

    public int stockOf(String type) {
        List<Integer> r = db.queryForList("select units from blood_inventory where blood_type = ?", Integer.class, type);
        return r.isEmpty() || r.get(0) == null ? 0 : r.get(0);
    }

    public List<Map<String, Object>> drives(String q) {
        String like = "%" + (q == null ? "" : q.trim()) + "%";
        return db.queryForList("select * from blood_drives where drive_date >= current_date and (title ilike ? or location ilike ?) order by drive_date", like, like);
    }

    public List<Map<String, Object>> searchType(String q) {
        return db.queryForList("select * from blood_inventory where blood_type ilike ? order by blood_type", q.trim() + "%");
    }
    public List<Map<String, Object>> inventory() { return db.queryForList("select * from blood_inventory order by blood_type"); }
    public List<Map<String, Object>> lowStock() { return db.queryForList("select * from blood_inventory where units < ? order by units", LOW); }
    public Map<String, Object> summary() {
        return db.queryForMap("""
            select (select count(*) from donations where donated_on = current_date) as donations_today,
                   (select coalesce(sum(units),0) from donations where donated_on = current_date) as units_today,
                   (select coalesce(sum(units),0) from blood_inventory) as total_units,
                   (select count(*) from donors) as donors,
                   (select count(*) from donations) as donations_total""");
    }
    public List<Map<String, Object>> donors() { return db.queryForList("select * from donors order by full_name"); }
    public List<Map<String, Object>> donations() {
        return db.queryForList("select d.donated_on, d.blood_type, d.units, o.full_name, upper(left(d.donor_id::text, 8)) as donor_code from donations d left join donors o on o.id = d.donor_id order by d.created_at desc limit 15");
    }

    @Transactional
    public void record(UUID donorId, int units, LocalDate date) {
        String type = db.queryForObject("select blood_type from donors where id = ?", String.class, donorId);
        db.update("insert into donations (donor_id, blood_type, units, donated_on) values (?,?,?,?)", donorId, type, units, date);
        db.update("update blood_inventory set units = units + ? where blood_type = ?", units, type);
        db.update("update donors set last_donation = ? where id = ?", date, donorId);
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

    @Transactional
    public UUID findOrCreateDonor(String name, String type, String contact) {
        List<UUID> found = db.query("select id from donors where lower(full_name) = lower(?) and blood_type = ? and coalesce(contact,'') = ? limit 1",
                (rs, i) -> rs.getObject(1, UUID.class), name, type, contact);
        if (!found.isEmpty()) return found.get(0);
        return db.queryForObject("insert into donors (full_name, blood_type, contact) values (?,?,?) returning id", UUID.class, name, type, contact);
    }

    public String roleOf(String email, String accountType) {
        try {
            List<String> r = db.queryForList("select role from user_roles where lower(email) = lower(?)", String.class, email);
            if (!r.isEmpty()) return r.get(0);
        } catch (DataAccessException e) { /* table not created yet: fall through */ }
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
    public void adjust(String type, int delta) { db.update("update blood_inventory set units = greatest(units + ?, 0) where blood_type = ?", delta, type); }
    public void addDonor(String name, String type, String contact) { db.update("insert into donors (full_name, blood_type, contact) values (?,?,?)", name, type, contact); }
    public void deleteDonor(UUID id) { db.update("delete from donors where id = ?", id); }

    // ---------- Blood Inventory page ----------
    private long count(String sql) {
        try { Long v = db.queryForObject(sql, Long.class); return v == null ? 0 : v; } catch (DataAccessException e) { return 0; }
    }

    public Map<String, Object> overview() {
        Map<String, Object> o = new java.util.HashMap<>();
        o.put("total_units", count("select coalesce(sum(units),0) from blood_inventory"));
        o.put("reserved", count("select coalesce(sum(least(reserved, units)),0) from blood_inventory"));
        o.put("dispatched", count("select coalesce(sum(units),0) from dispatches"));
        o.put("requests", count("select count(*) from dispatches"));
        o.put("donors", count("select count(*) from donors"));
        o.put("low", count("select count(*) from blood_inventory where units < " + LOW));
        return o;
    }

    public List<Map<String, Object>> monthly() {
        try {
            return db.queryForList("select to_char(m,'Mon') as label, "
                    + "coalesce((select sum(units) from donations where date_trunc('month',donated_on) = m),0)::int as donated, "
                    + "coalesce((select sum(units) from dispatches where date_trunc('month',created_at) = m),0)::int as dispatched "
                    + "from generate_series(date_trunc('month',current_date) - interval '5 months', date_trunc('month',current_date), interval '1 month') m order by m");
        } catch (DataAccessException e) { return List.of(); }
    }

    /** action: dispatch (units leave stock), reserve (hold units back), release (put reserved units back). */
    @Transactional
    public void adjustStock(String type, int units, String action) {
        switch (action) {
            case "dispatch" -> {
                db.update("update blood_inventory set units = greatest(units - ?, 0), reserved = least(reserved, greatest(units - ?, 0)) where blood_type = ?", units, units, type);
                db.update("insert into dispatches (blood_type, units) values (?, ?)", type, units);
            }
            case "reserve" -> db.update("update blood_inventory set reserved = least(reserved + ?, units) where blood_type = ?", units, type);
            case "release" -> db.update("update blood_inventory set reserved = greatest(reserved - ?, 0) where blood_type = ?", units, type);
            default -> throw new IllegalArgumentException("Unknown action");
        }
    }

    // ---------- Donor Management page ----------
    private static final String STATUS = "case when last_donation is not null and last_donation > current_date - 56 then 'Waiting' else 'Eligible' end";

    public List<Map<String, Object>> donorList() {
        return db.queryForList("select id, 'BD-' || lpad(seq::text, 3, '0') as code, full_name, blood_type, " + STATUS + " as status from donors order by seq");
    }

    public Map<String, Object> donorRecord(UUID id) {
        List<Map<String, Object>> r = db.queryForList("select d.*, 'BD-' || lpad(seq::text, 3, '0') as code, " + STATUS + " as status, "
                + "case when birth_date is null then null else date_part('year', age(birth_date))::int end as age from donors d where id = ?", id);
        return r.isEmpty() ? Map.of() : r.get(0);
    }

    public void updateDonor(UUID id, Map<String, String> p) {
        db.update("update donors set full_name = ?, blood_type = ?, contact = ?, birth_date = cast(? as date), sex = ?, address = ?, valid_id = ?, consent = ?, "
                        + "blood_pressure = ?, pulse = cast(? as int), bmi = cast(? as numeric), hemoglobin = cast(? as numeric), "
                        + "medical_history = ?, recent_travel = ?, medication = ?, vices = ? where id = ?",
                p.get("name"), p.get("type"), blank(p.get("contact")), blank(p.get("birth_date")), blank(p.get("sex")), blank(p.get("address")),
                p.containsKey("valid_id"), p.containsKey("consent"), blank(p.get("blood_pressure")), blank(p.get("pulse")),
                blank(p.get("bmi")), blank(p.get("hemoglobin")), blank(p.get("medical_history")), blank(p.get("recent_travel")),
                blank(p.get("medication")), blank(p.get("vices")), id);
    }
    private static String blank(String v) { return v == null || v.isBlank() ? null : v.trim(); }
}
