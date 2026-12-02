import { evaluateDrain, haversineMeters, parseCsv } from "./dpsEngine.js";

const STORAGE_KEY = "floodguard_web_state_v1";

function loadLocalEdits() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return { floods: [], inspections: [], maintenance: [] };
    const parsed = JSON.parse(raw);
    return {
      floods: Array.isArray(parsed.floods) ? parsed.floods : [],
      inspections: Array.isArray(parsed.inspections) ? parsed.inspections : [],
      maintenance: Array.isArray(parsed.maintenance) ? parsed.maintenance : [],
    };
  } catch {
    return { floods: [], inspections: [], maintenance: [] };
  }
}

export class FloodGuardStore {
  constructor() {
    this.mode = "OFFLINE_CSV"; // "AIVEN_MYSQL" | "OFFLINE_CSV"
    this.statusNote = "";
    this.wards = [];
    this.wardMap = new Map();
    this.baseDrains = [];
    this.baseFloods = [];
    this.edits = loadLocalEdits();
    this.drains = [];
    this.floods = [];
    this.assessments = [];
    this.assessmentMap = new Map();
    this.ready = false;
  }

  async initLocal(onProgress) {
    if (onProgress) onProgress(15, "Loading datasets…");
    await this.loadFromCsv();
    if (onProgress) onProgress(45, "Computing DPS…");
    this.mode = "OFFLINE_CSV";
    this.statusNote = "Local CSV Ready";
    this.recomputeAll();
    this.ready = true;
    if (onProgress) onProgress(65, "Syncing Aiven MySQL…");
  }

  async syncCloud(onProgress) {
    try {
      const apiRes = await fetch("./api/bootstrap", { cache: "no-store" });
      if (onProgress) onProgress(90, "Applying Cloud MySQL state…");
      if (apiRes.ok) {
        const data = await apiRes.json();
        if (data.configured && data.counts && data.counts.drains > 0) {
          this.mode = "AIVEN_MYSQL";
          this.statusNote = "Aiven Cloud MySQL Connected";
          this.applyApiDelta(data);
          this.recomputeAll();
          if (onProgress) onProgress(100, "Aiven Cloud MySQL Connected");
          return true;
        }
        if (data.configured && (!data.counts || data.counts.drains === 0)) {
          this.statusNote = "Aiven connected (empty tables) — CSV Mode";
        } else if (data.error) {
          this.statusNote = "Offline CSV Mode (Aiven unavailable)";
        }
      }
    } catch {
      this.statusNote = "Offline CSV Mode";
    }
    if (onProgress) onProgress(100, this.statusNote);
    return false;
  }

  applyApiDelta(data) {
    const drainByCode = new Map(this.baseDrains.map((d) => [d.drain_code, d]));
    for (const u of data.drainUpdates || []) {
      const d = drainByCode.get(u.drain_code);
      if (d) {
        d.current_condition = u.current_condition || d.current_condition;
        d.last_inspection_date = u.last_inspection_date ? String(u.last_inspection_date).slice(0, 10) : null;
        d.last_maintenance_date = u.last_maintenance_date ? String(u.last_maintenance_date).slice(0, 10) : null;
      }
    }

    const manualFloods = (data.manualFloods || []).map((f) => ({
      ...f,
      ward_num: f.ward_num ? Number(f.ward_num) : null,
      latitude: Number(f.latitude),
      longitude: Number(f.longitude),
      link_distance_m: f.link_distance_m != null ? Number(f.link_distance_m) : null,
    }));
    this.baseFloods = [...manualFloods, ...this.baseFloods];

    this.edits = {
      floods: [],
      inspections: (data.inspections || []).map((i) => ({
        ...i,
        inspection_date: String(i.inspection_date).slice(0, 10),
      })),
      maintenance: (data.maintenance || []).map((m) => ({
        ...m,
        scheduled_date: String(m.scheduled_date).slice(0, 10),
        completed_date: m.completed_date ? String(m.completed_date).slice(0, 10) : "",
      })),
    };
  }

  async loadFromCsv() {
    const [wardsTxt, drainsTxt, floodsTxt] = await Promise.all([
      fetch("./data/wards_processed.csv").then((r) => r.text()),
      fetch("./data/drainage_processed.csv").then((r) => r.text()),
      fetch("./data/flood_incidents_processed.csv").then((r) => r.text()),
    ]);

    this.wards = parseCsv(wardsTxt).map((w) => ({
      ...w,
      ward_num: Number(w.ward_num),
      population: Number(w.population) || 0,
      closed_drain_pct: w.closed_drain_pct ? Number(w.closed_drain_pct) : null,
      open_drain_pct: w.open_drain_pct ? Number(w.open_drain_pct) : null,
      no_drain_pct: w.no_drain_pct ? Number(w.no_drain_pct) : null,
    }));
    this.wardMap = new Map(this.wards.map((w) => [w.ward_num, w]));

    this.baseDrains = parseCsv(drainsTxt).map((d) => ({
      ...d,
      ward_num: d.ward_num ? Number(d.ward_num) : null,
      centroid_lat: Number(d.centroid_lat),
      centroid_lon: Number(d.centroid_lon),
      computed_length_m: Number(d.computed_length_m) || 0,
      last_inspection_date: null,
      last_maintenance_date: null,
    }));

    this.baseFloods = parseCsv(floodsTxt).map((f, idx) => ({
      id: idx + 1,
      ...f,
      ward_num: f.ward_num ? Number(f.ward_num) : null,
      latitude: Number(f.latitude),
      longitude: Number(f.longitude),
      link_distance_m: f.link_distance_m ? Number(f.link_distance_m) : null,
    }));
  }

  saveEdits() {
    if (this.mode === "OFFLINE_CSV") {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(this.edits));
    }
  }

  resetEdits() {
    if (this.mode === "AIVEN_MYSQL") {
      return;
    }
    this.edits = { floods: [], inspections: [], maintenance: [] };
    localStorage.removeItem(STORAGE_KEY);
    this.recomputeAll();
  }

  recomputeAll() {
    const today = new Date().toISOString().slice(0, 10);

    this.drains = this.baseDrains.map((d) => ({ ...d }));
    const drainByCode = new Map(this.drains.map((d) => [d.drain_code, d]));

    const latestInspByCode = new Map();
    for (const insp of this.edits.inspections) {
      if (insp.status === "COMPLETED") {
        const prev = latestInspByCode.get(insp.drain_code);
        if (!prev || insp.inspection_date >= prev.inspection_date) {
          latestInspByCode.set(insp.drain_code, insp);
        }
      }
    }

    const overdueByCode = new Set();
    const latestCompletedMaintByCode = new Map();
    for (const m of this.edits.maintenance) {
      if (m.status === "PENDING" && m.scheduled_date < today) {
        overdueByCode.add(m.drain_code);
      }
      if (m.status === "COMPLETED" && m.completed_date) {
        const prev = latestCompletedMaintByCode.get(m.drain_code);
        if (!prev || m.completed_date >= prev.completed_date) {
          latestCompletedMaintByCode.set(m.drain_code, m);
        }
      }
    }

    for (const [code, insp] of latestInspByCode.entries()) {
      const d = drainByCode.get(code);
      if (d) {
        d.current_condition = insp.overall_condition;
        d.last_inspection_date = insp.inspection_date;
      }
    }
    for (const [code, m] of latestCompletedMaintByCode.entries()) {
      const d = drainByCode.get(code);
      if (d) {
        d.last_maintenance_date = m.completed_date;
        if (m.post_condition && m.post_condition !== "UNINSPECTED") {
          d.current_condition = m.post_condition;
        }
      }
    }

    this.floods = [...this.baseFloods, ...this.edits.floods];

    this.assessments = this.drains.map((d) =>
      evaluateDrain(d, {
        ward: d.ward_num ? this.wardMap.get(d.ward_num) : null,
        floodIncidents: this.floods,
        latestInspection: latestInspByCode.get(d.drain_code) ?? null,
        hasOverduePendingMaintenance: overdueByCode.has(d.drain_code),
        asOfDate: today,
      })
    );

    this.assessments.sort((a, b) => b.total_dps - a.total_dps);
    this.assessmentMap = new Map(this.assessments.map((a) => [a.drain_code, a]));
  }

  async addFloodIncident(payload) {
    if (this.mode === "AIVEN_MYSQL") {
      const res = await fetch("./api/floods", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(payload),
      });
      if (!res.ok) throw new Error((await res.json()).error || "Failed to save flood incident");
      const data = await res.json();
      this.baseFloods.unshift({
        id: data.incident_id,
        ...payload,
        linked_drain_id: data.linked_drain_id || "",
        link_distance_m: data.link_distance_m,
        source_file: "WEB_MANUAL_ENTRY",
        data_source: "MANUAL_ENTRY",
      });
      this.recomputeAll();
      return;
    }

    let nearestCode = null;
    let nearestDist = Infinity;
    for (const d of this.drains) {
      const dist = haversineMeters(payload.latitude, payload.longitude, d.centroid_lat, d.centroid_lon);
      if (dist <= 500 && dist < nearestDist) {
        nearestDist = dist;
        nearestCode = d.drain_code;
      }
    }
    this.edits.floods.push({
      id: Date.now(),
      external_id: "",
      ...payload,
      ward_num: payload.ward_num ? Number(payload.ward_num) : null,
      zone_name: payload.zone_name || "",
      latitude: Number(payload.latitude),
      longitude: Number(payload.longitude),
      linked_drain_id: nearestCode || "",
      link_distance_m: nearestCode ? Math.round(nearestDist * 100) / 100 : null,
      source_file: "WEB_MANUAL_ENTRY",
      data_source: "MANUAL_ENTRY",
    });
    this.saveEdits();
    this.recomputeAll();
  }

  async addInspection(insp) {
    if (this.mode === "AIVEN_MYSQL") {
      const res = await fetch("./api/inspections", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(insp),
      });
      if (!res.ok) throw new Error((await res.json()).error || "Failed to save inspection");
    }

    this.edits.inspections.unshift({
      id: Date.now(),
      ...insp,
      data_source: "MANUAL_ENTRY",
    });
    this.saveEdits();
    this.recomputeAll();
  }

  async addMaintenance(workOrder) {
    let createdId = Date.now();
    if (this.mode === "AIVEN_MYSQL") {
      const res = await fetch("./api/maintenance", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(workOrder),
      });
      if (!res.ok) throw new Error((await res.json()).error || "Failed to create work order");
      createdId = (await res.json()).maintenance_id;
    }

    const drain = this.drains.find((d) => d.drain_code === workOrder.drain_code);
    this.edits.maintenance.unshift({
      id: createdId,
      ...workOrder,
      pre_condition: drain ? drain.current_condition : "UNINSPECTED",
      post_condition: "",
      completed_date: "",
      data_source: "MANUAL_ENTRY",
    });
    this.saveEdits();
    this.recomputeAll();
  }

  async completeMaintenance(id, postCondition) {
    if (this.mode === "AIVEN_MYSQL") {
      const res = await fetch("./api/maintenance", {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ id, post_condition: postCondition }),
      });
      if (!res.ok) throw new Error((await res.json()).error || "Failed to complete work order");
    }

    const item = this.edits.maintenance.find((m) => m.id === id);
    if (!item || item.status === "COMPLETED") return;
    item.status = "COMPLETED";
    item.completed_date = new Date().toISOString().slice(0, 10);
    item.post_condition = postCondition;
    this.saveEdits();
    this.recomputeAll();
  }

  getWardSummaries() {
    const byWard = new Map();
    for (const w of this.wards) {
      byWard.set(w.ward_num, {
        ward_num: w.ward_num,
        ward_name: w.ward_name,
        zone_name: w.zone_name || "-",
        population: w.population,
        drain_count: 0,
        flood_count: 0,
        high_critical_count: 0,
        dps_sum: 0,
      });
    }
    for (const a of this.assessments) {
      if (!a.ward_num || !byWard.has(a.ward_num)) continue;
      const row = byWard.get(a.ward_num);
      row.drain_count++;
      row.dps_sum += a.total_dps;
      if (a.priority_category === "CRITICAL" || a.priority_category === "HIGH") {
        row.high_critical_count++;
      }
    }
    for (const f of this.floods) {
      if (f.ward_num && byWard.has(f.ward_num)) {
        byWard.get(f.ward_num).flood_count++;
      }
    }
    return [...byWard.values()]
      .map((r) => ({
        ...r,
        avg_dps: r.drain_count > 0 ? Math.round((r.dps_sum / r.drain_count) * 100) / 100 : 0,
      }))
      .sort((a, b) => b.high_critical_count - a.high_critical_count || b.flood_count - a.flood_count);
  }
}
