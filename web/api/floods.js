import { getPool, isDbConfigured, readJsonBody, sendJson } from "./_db.js";

export default async function handler(req, res) {
  if (req.method !== "POST") return sendJson(res, 405, { error: "Method not allowed" });
  if (!isDbConfigured()) return sendJson(res, 503, { error: "Cloud MySQL not configured" });

  try {
    const body = await readJsonBody(req);
    const { location_name, ward_num, zone_name, latitude, longitude, severity_level, incident_category, notes } = body;
    const lat = Number(latitude);
    const lon = Number(longitude);
    if (!location_name || lat < 12.75 || lat > 13.20 || lon < 77.35 || lon > 77.85) {
      return sendJson(res, 400, { error: "Valid location_name and Bengaluru coordinates (12.75-13.20, 77.35-77.85) required." });
    }

    const pool = getPool();
    const [nearest] = await pool.query(
      `SELECT drain_id,
              (6371000 * ACOS(LEAST(1.0,
                COS(RADIANS(?)) * COS(RADIANS(centroid_lat)) * COS(RADIANS(centroid_lon) - RADIANS(?))
                + SIN(RADIANS(?)) * SIN(RADIANS(centroid_lat))
              ))) AS dist_m
       FROM drainage_locations
       HAVING dist_m <= 500
       ORDER BY dist_m ASC
       LIMIT 1`,
      [lat, lon, lat]
    );

    const linkedDrainId = nearest.length > 0 ? nearest[0].drain_id : null;
    const linkDist = nearest.length > 0 ? Math.round(nearest[0].dist_m * 100) / 100 : null;

    const [result] = await pool.execute(
      `INSERT INTO flood_incidents
        (location_name, ward_num, zone_name, latitude, longitude, severity_level, incident_category, linked_drain_id, link_distance_m, source_file, data_source, notes)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'WEB_MANUAL_ENTRY', 'MANUAL_ENTRY', ?)`,
      [
        location_name,
        ward_num || null,
        zone_name || null,
        lat,
        lon,
        severity_level || "MODERATE",
        incident_category || "ROAD_FLOOD",
        linkedDrainId,
        linkDist,
        notes || null,
      ]
    );

    return sendJson(res, 201, { ok: true, incident_id: result.insertId, linked_drain_id: linkedDrainId, link_distance_m: linkDist });
  } catch (err) {
    return sendJson(res, 500, { error: err.message });
  }
}
