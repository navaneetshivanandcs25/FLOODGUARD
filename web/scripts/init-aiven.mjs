import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { getPool, isDbConfigured } from "../api/_db.js";
import { parseCsv } from "../js/dpsEngine.js";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT_DIR = path.resolve(__dirname, "..", "..");
const ENV_PATH = path.join(ROOT_DIR, ".env");

if (fs.existsSync(ENV_PATH)) {
  for (const line of fs.readFileSync(ENV_PATH, "utf8").split(/\r?\n/)) {
    const t = line.trim();
    if (!t || t.startsWith("#")) continue;
    const eq = t.indexOf("=");
    if (eq === -1) continue;
    const key = t.slice(0, eq).trim();
    let val = t.slice(eq + 1).trim();
    if ((val.startsWith('"') && val.endsWith('"')) || (val.startsWith("'") && val.endsWith("'"))) {
      val = val.slice(1, -1);
    }
    if (!process.env[key]) process.env[key] = val;
  }
}

if (!isDbConfigured()) {
  console.error("ERROR: DATABASE_URL (or MYSQL_HOST/USER) is not set in .env");
  process.exit(1);
}

const DDL_STATEMENTS = [
  `CREATE TABLE IF NOT EXISTS wards (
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
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci`,

  `CREATE TABLE IF NOT EXISTS drainage_locations (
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
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci`,

  `CREATE TABLE IF NOT EXISTS flood_incidents (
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
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci`,

  `CREATE TABLE IF NOT EXISTS inspections (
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
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci`,

  `CREATE TABLE IF NOT EXISTS maintenance_records (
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
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci`,

  `CREATE TABLE IF NOT EXISTS risk_assessments (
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
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci`,

  `CREATE TABLE IF NOT EXISTS import_logs (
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
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci`,

  `CREATE OR REPLACE VIEW v_latest_drain_risk AS
   SELECT r.*
   FROM risk_assessments r
   INNER JOIN (
     SELECT drain_id, MAX(assessment_id) AS latest_assessment_id
     FROM risk_assessments
     GROUP BY drain_id
   ) latest ON r.assessment_id = latest.latest_assessment_id`,

  `CREATE OR REPLACE VIEW v_ward_risk_summary AS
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
   GROUP BY w.ward_num, w.ward_name, w.zone_name, w.population`,
];

async function run() {
  const pool = getPool();
  console.log("1. Creating tables & views in Aiven MySQL...");
  for (const sql of DDL_STATEMENTS) {
    await pool.query(sql);
  }

  try {
    await pool.query("DROP PROCEDURE IF EXISTS sp_record_inspection");
    await pool.query(`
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
      END
    `);
    console.log("   Created stored procedure sp_record_inspection.");
  } catch (err) {
    console.warn("   Note: Could not create stored procedure (continuing):", err.message);
  }

  const dataDir = path.join(ROOT_DIR, "web", "data");
  const wards = parseCsv(fs.readFileSync(path.join(dataDir, "wards_processed.csv"), "utf8"));
  const drains = parseCsv(fs.readFileSync(path.join(dataDir, "drainage_processed.csv"), "utf8"));
  const floods = parseCsv(fs.readFileSync(path.join(dataDir, "flood_incidents_processed.csv"), "utf8"));

  console.log(`2. Upserting ${wards.length} wards...`);
  const wardValues = wards.map((w) => [
    Number(w.ward_num),
    w.ward_name,
    w.zone_name || null,
    Number(w.population) || 0,
    w.closed_drain_pct ? Number(w.closed_drain_pct) : null,
    w.open_drain_pct ? Number(w.open_drain_pct) : null,
    w.no_drain_pct ? Number(w.no_drain_pct) : null,
    w.assembly_constituency || null,
    w.data_source || "PUBLIC_DATASET",
  ]);
  await pool.query(
    `INSERT INTO wards
      (ward_num, ward_name, zone_name, population, closed_drain_pct, open_drain_pct, no_drain_pct, assembly_constituency, data_source)
     VALUES ?
     ON DUPLICATE KEY UPDATE
       ward_name = VALUES(ward_name),
       zone_name = VALUES(zone_name),
       population = VALUES(population)`,
    [wardValues]
  );

  const [[{ drainCount }]] = await pool.query("SELECT COUNT(*) AS drainCount FROM drainage_locations");
  if (drainCount === 0) {
    console.log(`3. Inserting ${drains.length} drains in batches of 500...`);
    for (let i = 0; i < drains.length; i += 500) {
      const chunk = drains.slice(i, i + 500).map((d) => [
        d.drain_code,
        d.external_object_id ? Number(d.external_object_id) : null,
        d.drain_type,
        d.ward_num ? Number(d.ward_num) : null,
        d.location_name,
        Number(d.centroid_lat),
        Number(d.centroid_lon),
        Number(d.computed_length_m) || 0,
        d.geometry_type || "LineString",
        d.current_condition || "UNINSPECTED",
        d.data_source || "PUBLIC_DATASET",
      ]);
      await pool.query(
        `INSERT INTO drainage_locations
          (drain_code, external_object_id, drain_type, ward_num, location_name, centroid_lat, centroid_lon, computed_length_m, geometry_type, current_condition, data_source)
         VALUES ?`,
        [chunk]
      );
    }
  } else {
    console.log(`3. Drains already populated (${drainCount} rows), skipping insert.`);
  }

  const [[{ floodCount }]] = await pool.query("SELECT COUNT(*) AS floodCount FROM flood_incidents");
  if (floodCount === 0) {
    console.log(`4. Inserting ${floods.length} flood incidents...`);
    const [drainIdsRows] = await pool.query("SELECT drain_id FROM drainage_locations");
    const validDrainIds = new Set(drainIdsRows.map((r) => Number(r.drain_id)));

    const floodValues = floods.map((f) => {
      const linked = f.linked_drain_id ? Number(f.linked_drain_id) : null;
      const safeLinked = linked && validDrainIds.has(linked) ? linked : null;
      return [
        f.external_id ? Number(f.external_id) : null,
        f.location_name,
        f.ward_num ? Number(f.ward_num) : null,
        f.zone_name || null,
        Number(f.latitude),
        Number(f.longitude),
        f.severity_level || "UNKNOWN",
        f.incident_category || "GENERAL",
        safeLinked,
        safeLinked && f.link_distance_m ? Number(f.link_distance_m) : null,
        f.source_file || null,
        f.data_source || "PUBLIC_DATASET",
      ];
    });
    await pool.query(
      `INSERT INTO flood_incidents
        (external_id, location_name, ward_num, zone_name, latitude, longitude, severity_level, incident_category, linked_drain_id, link_distance_m, source_file, data_source)
       VALUES ?`,
      [floodValues]
    );
  } else {
    console.log(`4. Flood incidents already populated (${floodCount} rows), skipping insert.`);
  }

  const [[finalCounts]] = await pool.query(`
    SELECT
      (SELECT COUNT(*) FROM wards) AS wards,
      (SELECT COUNT(*) FROM drainage_locations) AS drains,
      (SELECT COUNT(*) FROM flood_incidents) AS floods
  `);
  console.log("SUCCESS! Aiven MySQL counts:", finalCounts);
  await pool.end();
}

run().catch((err) => {
  console.error("FAILED:", err);
  process.exit(1);
});
