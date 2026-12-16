package com.pulsesync;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class BloodInventoryService {

    private final JdbcTemplate db;

    public BloodInventoryService(JdbcTemplate db) {
        this.db = db;
    }

    public Long getTotalAvailableUnits() {
        return db.queryForObject("select total_available from total_available_units", Long.class);
    }

    public Long getTotalReservedUnits() {
        return db.queryForObject("select total_reserved from total_reserved_units", Long.class);
    }

    public Long getTotalDispatchedUnits() {
        return db.queryForObject("select total_dispatched from total_dispatched_units", Long.class);
    }

    public Long getTotalExpiringUnits() {
        return db.queryForObject("select total_expiring from expiring_blood_units", Long.class);
    }

    public List<Map<String, Object>> getTotalBloodTypes() {
        return db.queryForList("select * from total_blood_types");
    }

    public List<Map<String, Object>> getLowStockAlerts() {
        return db.queryForList("select * from low_stock_alert");
    }

    public List<Map<String, Object>> getStockDistribution() {
        return db.queryForList("select * from stock_distribution");
    }

    public List<Map<String, Object>> getDonationsVsDispatch() {
        return db.queryForList("select * from donations_vs_dispatch");
    }
}
