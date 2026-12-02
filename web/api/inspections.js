import { getPool, isDbConfigured, readJsonBody, sendJson } from "./_db.js";

export default async function handler(req, res) {
  if (req.method !== "POST") return sendJson(res, 405, { error: "Method not allowed" });
  if (!isDbConfigured()) return sendJson(res, 503, { error: "Cloud MySQL not configured" });

  try {
    const { drain_code, inspector_name, inspection_date, blockage_severity, damage_severity, overall_condition, remarks } =
      await readJsonBody(req);

    if (!drain_code || !inspector_name || !inspection_date) {
      return sendJson(res, 400, { error: "drain_code, inspector_name, and inspection_date are required." });
    }

    const pool = getPool();
    const [drains] = await pool.query("SELECT drain_id FROM drainage_locations WHERE drain_code = ? LIMIT 1", [drain_code]);
    if (drains.length === 0) return sendJson(res, 404, { error: `Drain ${drain_code} not found.` });

    const drainId = drains[0].drain_id;
    await pool.query("CALL sp_record_inspection(?, ?, ?, ?, ?, ?, ?)", [
      drainId,
      inspector_name,
      inspection_date,
      blockage_severity || "MODERATE",
      damage_severity || "MINOR",
      overall_condition || "POOR",
      remarks || null,
    ]);

    return sendJson(res, 201, { ok: true, drain_code, overall_condition });
  } catch (err) {
    return sendJson(res, 500, { error: err.message });
  }
}
