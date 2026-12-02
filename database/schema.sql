-- FLOODGUARD MySQL 8.x Database Schema
-- Matches docs/DATABASE_DESIGN.md (Phase 1 specification)

CREATE DATABASE IF NOT EXISTS floodguard_db
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE floodguard_db;

-- 1. BBMP Wards (Census 2011 population + HH-14 drainage percentages)
CREATE TABLE IF NOT EXISTS wards (
    ward_num INT NOT NULL,
    ward_name VARCHAR(100) NOT NULL,
    zone_name VARCHAR(60) NULL,
    population INT NOT NULL,
    male_population INT NULL,
    female_population INT NULL,
    closed_drain_pct DECIMAL(5,2) NULL,
    open_drain_pct DECIMAL(5,2) NULL,
    no_drain_pct DECIMAL(5,2) NULL,
    assembly_constituency VARCHAR(100) NULL,
    data_source VARCHAR(30) NOT NULL DEFAULT 'PUBLIC_DATASET',
    PRIMARY KEY (ward_num),
    CONSTRAINT chk_ward_population CHECK (population >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2. Stormwater Drainage Infrastructure Registry
CREATE TABLE IF NOT EXISTS drainage_locations (
    drain_id BIGINT NOT NULL AUTO_INCREMENT,
    drain_code VARCHAR(40) NOT NULL,
    external_object_id INT NULL,
    drain_type ENUM('PRIMARY', 'SECONDARY', 'TERTIARY') NOT NULL,
    ward_num INT NULL,
    location_name VARCHAR(150) NOT NULL,
    centroid_lat DOUBLE NOT NULL,
    centroid_lon DOUBLE NOT NULL,
    computed_length_m DOUBLE NOT NULL,
    raw_length_val DOUBLE NULL,
    geometry_type VARCHAR(30) NOT NULL DEFAULT 'LineString',
    geometry_summary TEXT NULL,
    current_condition ENUM('GOOD', 'FAIR', 'POOR', 'CRITICAL', 'UNINSPECTED') NOT NULL DEFAULT 'UNINSPECTED',
    last_inspection_date DATE NULL,
    last_maintenance_date DATE NULL,
    description TEXT NULL,
    data_source ENUM('PUBLIC_DATASET', 'MANUAL_ENTRY', 'SYNTHETIC_DEMO') NOT NULL DEFAULT 'MANUAL_ENTRY',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (drain_id),
    UNIQUE KEY uk_drain_code (drain_code),
    CONSTRAINT fk_drain_ward FOREIGN KEY (ward_num) REFERENCES wards(ward_num) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT chk_drain_length CHECK (computed_length_m >= 0),
    INDEX idx_drain_type_condition (drain_type, current_condition),
    INDEX idx_drain_coords (centroid_lat, centroid_lon),
    INDEX idx_drain_ward (ward_num)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 3. Historical & Manual Flood Incident Registry
CREATE TABLE IF NOT EXISTS flood_incidents (
    incident_id BIGINT NOT NULL AUTO_INCREMENT,
    external_id INT NULL,
    location_name VARCHAR(150) NOT NULL,
    ward_num INT NULL,
    zone_name VARCHAR(60) NULL,
    latitude DOUBLE NOT NULL,
    longitude DOUBLE NOT NULL,
    severity_level ENUM('LOW', 'MODERATE', 'HIGH', 'SEVERE', 'UNKNOWN') NOT NULL DEFAULT 'UNKNOWN',
    incident_category ENUM('ROAD_FLOOD', 'LOW_LYING', 'RESIDENTIAL', 'LAKE_OVERFLOW', 'GENERAL') NOT NULL DEFAULT 'GENERAL',
    linked_drain_id BIGINT NULL,
    link_distance_m DOUBLE NULL,
    incident_date DATE NULL,
    source_file VARCHAR(120) NULL,
    data_source ENUM('PUBLIC_DATASET', 'MANUAL_ENTRY', 'SYNTHETIC_DEMO') NOT NULL DEFAULT 'MANUAL_ENTRY',
    notes TEXT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (incident_id),
    CONSTRAINT fk_flood_ward FOREIGN KEY (ward_num) REFERENCES wards(ward_num) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_flood_drain FOREIGN KEY (linked_drain_id) REFERENCES drainage_locations(drain_id) ON DELETE SET NULL ON UPDATE CASCADE,
    INDEX idx_flood_coords (latitude, longitude),
    INDEX idx_flood_ward (ward_num),
    INDEX idx_flood_severity (severity_level)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 4. Drain Field Inspections (1:N from drainage_locations)
CREATE TABLE IF NOT EXISTS inspections (
    inspection_id BIGINT NOT NULL AUTO_INCREMENT,
    drain_id BIGINT NOT NULL,
    inspector_name VARCHAR(100) NOT NULL,
    inspection_date DATE NOT NULL,
    blockage_severity ENUM('NONE', 'LOW', 'MODERATE', 'HIGH', 'SEVERE') NOT NULL,
    damage_severity ENUM('NONE', 'MINOR', 'MODERATE', 'MAJOR', 'COLLAPSED') NOT NULL,
    overall_condition ENUM('GOOD', 'FAIR', 'POOR', 'CRITICAL') NOT NULL,
    status ENUM('SCHEDULED', 'COMPLETED', 'CANCELLED') NOT NULL DEFAULT 'COMPLETED',
    remarks TEXT NULL,
    data_source ENUM('MANUAL_ENTRY', 'SYNTHETIC_DEMO') NOT NULL DEFAULT 'MANUAL_ENTRY',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (inspection_id),
    CONSTRAINT fk_insp_drain FOREIGN KEY (drain_id) REFERENCES drainage_locations(drain_id) ON DELETE CASCADE ON UPDATE CASCADE,
    INDEX idx_insp_drain_date (drain_id, inspection_date DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 5. Maintenance Work Orders & Pre/Post Condition Tracking (1:N from drainage_locations)
CREATE TABLE IF NOT EXISTS maintenance_records (
    maintenance_id BIGINT NOT NULL AUTO_INCREMENT,
    drain_id BIGINT NOT NULL,
    work_type ENUM('DESILTING', 'DEBRIS_CLEARANCE', 'STRUCTURAL_REPAIR', 'REHABILITATION', 'INSPECTION_FOLLOWUP') NOT NULL,
    status ENUM('PENDING', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED') NOT NULL DEFAULT 'PENDING',
    scheduled_date DATE NOT NULL,
    completed_date DATE NULL,
    pre_condition ENUM('GOOD', 'FAIR', 'POOR', 'CRITICAL', 'UNINSPECTED') NOT NULL,
    post_condition ENUM('GOOD', 'FAIR', 'POOR', 'CRITICAL', 'UNINSPECTED') NULL,
    cost_estimate DECIMAL(12,2) NULL,
    assigned_team VARCHAR(100) NULL,
    remarks TEXT NULL,
    data_source ENUM('MANUAL_ENTRY', 'SYNTHETIC_DEMO') NOT NULL DEFAULT 'MANUAL_ENTRY',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (maintenance_id),
    CONSTRAINT fk_maint_drain FOREIGN KEY (drain_id) REFERENCES drainage_locations(drain_id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT chk_maint_cost CHECK (cost_estimate IS NULL OR cost_estimate >= 0),
    INDEX idx_maint_drain_status (drain_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 6. Computed Risk Assessments & DPS Breakdowns (1:N from drainage_locations)
CREATE TABLE IF NOT EXISTS risk_assessments (
    assessment_id BIGINT NOT NULL AUTO_INCREMENT,
    drain_id BIGINT NOT NULL,
    flood_score_f DOUBLE NOT NULL,
    condition_score_c DOUBLE NOT NULL,
    impact_score_i DOUBLE NOT NULL,
    maintenance_delay_m DOUBLE NOT NULL,
    population_score_p DOUBLE NOT NULL,
    total_dps DOUBLE NOT NULL,
    priority_category ENUM('CRITICAL', 'HIGH', 'MODERATE', 'LOW') NOT NULL,
    is_uninspected BOOLEAN NOT NULL DEFAULT TRUE,
    explanation_summary TEXT NOT NULL,
    assessed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (assessment_id),
    CONSTRAINT fk_risk_drain FOREIGN KEY (drain_id) REFERENCES drainage_locations(drain_id) ON DELETE CASCADE ON UPDATE CASCADE,
    INDEX idx_risk_dps (total_dps DESC, assessed_at DESC),
    INDEX idx_risk_drain_latest (drain_id, assessment_id DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 7. Dataset Import Audit Logs
CREATE TABLE IF NOT EXISTS import_logs (
    import_id BIGINT NOT NULL AUTO_INCREMENT,
    source_file VARCHAR(160) NOT NULL,
    dataset_type VARCHAR(50) NOT NULL,
    total_read INT NOT NULL,
    imported_count INT NOT NULL,
    duplicate_count INT NOT NULL,
    invalid_count INT NOT NULL,
    status ENUM('SUCCESS', 'PARTIAL', 'FAILED') NOT NULL,
    summary_notes TEXT NULL,
    imported_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (import_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 8. Latest Risk Assessment Per Drain View
CREATE OR REPLACE VIEW v_latest_drain_risk AS
SELECT r.*
FROM risk_assessments r
INNER JOIN (
    SELECT drain_id, MAX(assessment_id) AS latest_assessment_id
    FROM risk_assessments
    GROUP BY drain_id
) latest ON r.assessment_id = latest.latest_assessment_id;

-- 9. Ward-Level Risk & Flood Analytics View (Multi-table Join + Aggregation)
CREATE OR REPLACE VIEW v_ward_risk_summary AS
SELECT
    w.ward_num,
    w.ward_name,
    COALESCE(w.zone_name, 'Unassigned') AS zone_name,
    w.population,
    COUNT(DISTINCT d.drain_id) AS total_drains,
    COUNT(DISTINCT f.incident_id) AS total_flood_incidents,
    SUM(CASE WHEN v.priority_category IN ('CRITICAL', 'HIGH') THEN 1 ELSE 0 END) AS high_critical_drains,
    ROUND(COALESCE(AVG(v.total_dps), 0), 2) AS avg_dps,
    ROUND(COALESCE(MAX(v.total_dps), 0), 2) AS max_dps
FROM wards w
LEFT JOIN drainage_locations d ON d.ward_num = w.ward_num
LEFT JOIN flood_incidents f ON f.ward_num = w.ward_num
LEFT JOIN v_latest_drain_risk v ON v.drain_id = d.drain_id
GROUP BY w.ward_num, w.ward_name, w.zone_name, w.population;

-- 10. Stored Procedure: Atomically record a completed inspection and sync parent drain state
DROP PROCEDURE IF EXISTS sp_record_inspection;
DELIMITER $$
CREATE PROCEDURE sp_record_inspection(
    IN p_drain_id BIGINT,
    IN p_inspector_name VARCHAR(100),
    IN p_inspection_date DATE,
    IN p_blockage_severity VARCHAR(20),
    IN p_damage_severity VARCHAR(20),
    IN p_overall_condition VARCHAR(20),
    IN p_remarks TEXT
)
BEGIN
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;

    START TRANSACTION;
        INSERT INTO inspections (
            drain_id, inspector_name, inspection_date,
            blockage_severity, damage_severity, overall_condition,
            status, remarks, data_source
        ) VALUES (
            p_drain_id, p_inspector_name, p_inspection_date,
            p_blockage_severity, p_damage_severity, p_overall_condition,
            'COMPLETED', p_remarks, 'MANUAL_ENTRY'
        );

        UPDATE drainage_locations
        SET current_condition = p_overall_condition,
            last_inspection_date = p_inspection_date
        WHERE drain_id = p_drain_id;
    COMMIT;
END$$
DELIMITER ;
