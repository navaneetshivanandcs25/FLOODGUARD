import { getPool, isDbConfigured, sendJson } from "./_db.js";

export default async function handler(req, res) {
  if (!isDbConfigured()) {
    return sendJson(res, 200, { configured: false });
  }

  try {
    const pool = getPool();

    const [[counts]] = await pool.query(`
      SELECT
        (SELECT COUNT(*) FROM wards) AS wards,
        (SELECT COUNT(*) FROM drainage_locations) AS drains,
        (SELECT COUNT(*) FROM flood_incidents) AS floods
    `);

    const [drainUpdates] = await pool.query(
      `SELECT drain_code, current_condition, last_inspection_date, last_maintenance_date
       FROM drainage_locations
       WHERE current_condition <> 'UNINSPECTED'
          OR last_inspection_date IS NOT NULL
          OR last_maintenance_date IS NOT NULL`
    );

    const [manualFloods] = await pool.query(
      `SELECT incident_id AS id, location_name, ward_num, zone_name, latitude, longitude,
              severity_level, incident_category, linked_drain_id, link_distance_m, source_file, data_source
       FROM flood_incidents
       WHERE data_source <> 'PUBLIC_DATASET'
       ORDER BY incident_id DESC`
    );

    const [inspections] = await pool.query(
      `SELECT i.inspection_id AS id, d.drain_code, i.inspector_name, i.inspection_date,
              i.blockage_severity, i.damage_severity, i.overall_condition, i.status, i.remarks
       FROM inspections i
       INNER JOIN drainage_locations d ON d.drain_id = i.drain_id
       ORDER BY i.inspection_id DESC LIMIT 200`
    );

    const [maintenance] = await pool.query(
      `SELECT m.maintenance_id AS id, d.drain_code, m.work_type, m.status, m.scheduled_date,
              m.completed_date, m.pre_condition, m.post_condition, m.assigned_team, m.remarks
       FROM maintenance_records m
       INNER JOIN drainage_locations d ON d.drain_id = m.drain_id
       ORDER BY m.maintenance_id DESC LIMIT 200`
    );

    return sendJson(res, 200, {
      configured: true,
      counts,
      drainUpdates,
      manualFloods,
      inspections,
      maintenance,
    });
  } catch (err) {
    return sendJson(res, 500, { configured: true, error: err.message });
  }
}
