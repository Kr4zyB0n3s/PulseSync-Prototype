package com.pulsesync;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class BloodService {
    public static final int LOW = 10;
    private final JdbcTemplate db;
    public BloodService(JdbcTemplate db) { this.db = db; }

    public List<Map<String, Object>> drives(String q) {
        String like = "%" + (q == null ? "" : q.trim()) + "%";
        return db.queryForList("select * from blood_drives where drive_date >= current_date and (title ilike ? or location ilike ?) order by drive_date", like, like);
    }
    /** Public search: blood types whose name starts with the query (A, AB+, o- ...). */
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
    /** Returns why a donor must be deferred; an empty list means eligible. Mirror any change in app.js. */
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

    /** Re-uses an existing donor with the same name, type and contact, otherwise registers a new one. */
    @Transactional
    public UUID findOrCreateDonor(String name, String type, String contact) {
        List<UUID> found = db.query("select id from donors where lower(full_name) = lower(?) and blood_type = ? and coalesce(contact,'') = ? limit 1",
                (rs, i) -> rs.getObject(1, UUID.class), name, type, contact);
        if (!found.isEmpty()) return found.get(0);
        return db.queryForObject("insert into donors (full_name, blood_type, contact) values (?,?,?) returning id", UUID.class, name, type, contact);
    }
    public void adjust(String type, int delta) { db.update("update blood_inventory set units = greatest(units + ?, 0) where blood_type = ?", delta, type); }
    public void addDonor(String name, String type, String contact) { db.update("insert into donors (full_name, blood_type, contact) values (?,?,?)", name, type, contact); }
    public void deleteDonor(UUID id) { db.update("delete from donors where id = ?", id); }
}
