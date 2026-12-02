import { getPool, isDbConfigured, sendJson } from "./_db.js";

export default async function handler(req, res) {
  if (!isDbConfigured()) {
    return sendJson(res, 200, {
      ok: true,
      configured: false,
      mode: "OFFLINE_CSV",
      message: "Cloud MySQL env vars not set; using static CSV + localStorage fallback.",
    });
  }

  try {
    const pool = getPool();
    const [[counts]] = await pool.query(`
      SELECT
        (SELECT COUNT(*) FROM wards) AS wards,
        (SELECT COUNT(*) FROM drainage_locations) AS drains,
        (SELECT COUNT(*) FROM flood_incidents) AS floods,
        (SELECT COUNT(*) FROM inspections) AS inspections,
        (SELECT COUNT(*) FROM maintenance_records) AS maintenance
    `);
    return sendJson(res, 200, {
      ok: true,
      configured: true,
      mode: "AIVEN_MYSQL",
      counts,
    });
  } catch (err) {
    return sendJson(res, 500, {
      ok: false,
      configured: true,
      error: err.message,
    });
  }
}
