import { getPool, isDbConfigured, readJsonBody, sendJson } from "./_db.js";

export default async function handler(req, res) {
  if (!isDbConfigured()) return sendJson(res, 503, { error: "Cloud MySQL not configured" });
  const pool = getPool();

  try {
    if (req.method === "POST") {
      const { drain_code, work_type, scheduled_date, assigned_team, remarks } = await readJsonBody(req);
      const [drains] = await pool.query(
        "SELECT drain_id, current_condition FROM drainage_locations WHERE drain_code = ? LIMIT 1",
        [drain_code]
      );
      if (drains.length === 0) return sendJson(res, 404, { error: `Drain ${drain_code} not found.` });

      const { drain_id, current_condition } = drains[0];
      const [result] = await pool.execute(
        `INSERT INTO maintenance_records
          (drain_id, work_type, status, scheduled_date, pre_condition, assigned_team, remarks, data_source)
         VALUES (?, ?, 'PENDING', ?, ?, ?, ?, 'MANUAL_ENTRY')`,
        [drain_id, work_type || "DESILTING", scheduled_date, current_condition, assigned_team || null, remarks || null]
      );
      return sendJson(res, 201, { ok: true, maintenance_id: result.insertId });
    }

    if (req.method === "PATCH") {
      const { id, post_condition } = await readJsonBody(req);
      const today = new Date().toISOString().slice(0, 10);
      const conn = await pool.getConnection();
      try {
        await conn.beginTransaction();
        const [rows] = await conn.query("SELECT drain_id, status FROM maintenance_records WHERE maintenance_id = ?", [id]);
        if (rows.length === 0) {
          await conn.rollback();
          return sendJson(res, 404, { error: "Work order not found" });
        }
        if (rows[0].status === "COMPLETED") {
          await conn.rollback();
          return sendJson(res, 400, { error: "Already completed" });
        }
        const postCond = post_condition || "GOOD";
        await conn.execute(
          "UPDATE maintenance_records SET status = 'COMPLETED', completed_date = ?, post_condition = ? WHERE maintenance_id = ?",
          [today, postCond, id]
        );
        await conn.execute(
          "UPDATE drainage_locations SET last_maintenance_date = ?, current_condition = ? WHERE drain_id = ?",
          [today, postCond, rows[0].drain_id]
        );
        await conn.commit();
        return sendJson(res, 200, { ok: true, id, post_condition: postCond });
      } catch (e) {
        await conn.rollback();
        throw e;
      } finally {
        conn.release();
      }
    }

    return sendJson(res, 405, { error: "Method not allowed" });
  } catch (err) {
    return sendJson(res, 500, { error: err.message });
  }
}
