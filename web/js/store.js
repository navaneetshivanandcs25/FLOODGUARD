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

  async init() {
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

    this.recomputeAll();
    this.ready = true;
  }

  saveEdits() {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(this.edits));
  }

  resetEdits() {
    this.edits = { floods: [], inspections: [], maintenance: [] };
    localStorage.removeItem(STORAGE_KEY);
    this.recomputeAll();
  }

  recomputeAll() {
    const today = new Date().toISOString().slice(0, 10);

    // Clone base drains and apply inspection & maintenance state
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

  addFloodIncident({ location_name, ward_num, zone_name, latitude, longitude, severity_level, incident_category, notes }) {
    let nearestCode = null;
    let nearestDist = Infinity;
    for (const d of this.drains) {
      const dist = haversineMeters(latitude, longitude, d.centroid_lat, d.centroid_lon);
      if (dist <= 500 && dist < nearestDist) {
        nearestDist = dist;
        nearestCode = d.drain_code;
      }
    }
    this.edits.floods.push({
      id: Date.now(),
      external_id: "",
      location_name,
      ward_num: ward_num ? Number(ward_num) : null,
      zone_name: zone_name || "",
      latitude: Number(latitude),
      longitude: Number(longitude),
      severity_level,
      incident_category,
      linked_drain_id: nearestCode || "",
      link_distance_m: nearestCode ? Math.round(nearestDist * 100) / 100 : null,
      source_file: "WEB_MANUAL_ENTRY",
      data_source: "MANUAL_ENTRY",
      notes: notes || "",
    });
    this.saveEdits();
    this.recomputeAll();
  }

  addInspection(insp) {
    this.edits.inspections.unshift({
      id: Date.now(),
      ...insp,
      data_source: "MANUAL_ENTRY",
    });
    this.saveEdits();
    this.recomputeAll();
  }

  addMaintenance(workOrder) {
    const drain = this.drains.find((d) => d.drain_code === workOrder.drain_code);
    this.edits.maintenance.unshift({
      id: Date.now(),
      ...workOrder,
      pre_condition: drain ? drain.current_condition : "UNINSPECTED",
      post_condition: "",
      completed_date: "",
      data_source: "MANUAL_ENTRY",
    });
    this.saveEdits();
    this.recomputeAll();
  }

  completeMaintenance(id, postCondition) {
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
