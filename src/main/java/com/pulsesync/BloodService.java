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
    public List<Map<String, Object>> inventory() { return db.queryForList("select * from blood_inventory order by blood_type"); }
    public List<Map<String, Object>> lowStock() { return db.queryForList("select * from blood_inventory where units < ? order by units", LOW); }
    public Map<String, Object> summary() {
        return db.queryForMap("""
            select (select count(*) from donations where donated_on = current_date) as donations_today,
                   (select coalesce(sum(units),0) from donations where donated_on = current_date) as units_today,
                   (select coalesce(sum(units),0) from blood_inventory) as total_units,
                   (select count(*) from donors) as donors""");
    }
    public List<Map<String, Object>> donors() { return db.queryForList("select * from donors order by full_name"); }
    public List<Map<String, Object>> donations() {
        return db.queryForList("select d.donated_on, d.blood_type, d.units, o.full_name from donations d left join donors o on o.id = d.donor_id order by d.created_at desc limit 15");
    }

    @Transactional
    public void record(UUID donorId, int units, LocalDate date) {
        String type = db.queryForObject("select blood_type from donors where id = ?", String.class, donorId);
        db.update("insert into donations (donor_id, blood_type, units, donated_on) values (?,?,?,?)", donorId, type, units, date);
        db.update("update blood_inventory set units = units + ? where blood_type = ?", units, type);
        db.update("update donors set last_donation = ? where id = ?", date, donorId);
    }
    public void adjust(String type, int delta) { db.update("update blood_inventory set units = greatest(units + ?, 0) where blood_type = ?", delta, type); }
    public void addDonor(String name, String type, String contact) { db.update("insert into donors (full_name, blood_type, contact) values (?,?,?)", name, type, contact); }
    public void deleteDonor(UUID id) { db.update("delete from donors where id = ?", id); }
}
