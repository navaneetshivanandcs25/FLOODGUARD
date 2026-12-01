/**
 * Exact JavaScript port of com.floodguard.service.RiskAssessmentEngine
 * and com.floodguard.util.GeoUtils / CsvUtils.
 */

export const RISK_CONFIG = {
  weightFlood: 0.30,
  weightCondition: 0.25,
  weightImpact: 0.20,
  weightMaintenance: 0.15,
  weightPopulation: 0.10,
  floodSearchRadiusMeters: 500.0,
  floodExposureCap: 3.0,
  maintenanceCapDays: 365,
  criticalThreshold: 75.0,
  highThreshold: 55.0,
  moderateThreshold: 35.0,
};

const UNINSPECTED_CONDITION_BASELINE = 50.0;
const UNKNOWN_MAINTENANCE_BASELINE = 60.0;
const UNMAPPED_WARD_POPULATION_BASELINE = 50.0;
const BBMP_URBAN_DRAINAGE_DEFICIT_BASELINE = 19.1;
const MIN_WARD_POP = 20000.0;
const MAX_WARD_POP = 100000.0;
const LENGTH_SATURATION_METERS = 2000.0;
const DEGREE_BOUND_MARGIN = 0.006;

export function parseCsv(text) {
  const clean = text.charCodeAt(0) === 0xfeff ? text.slice(1) : text;
  const rows = [];
  let row = [];
  let cell = "";
  let inQuotes = false;

  for (let i = 0; i < clean.length; i++) {
    const ch = clean[i];
    if (inQuotes) {
      if (ch === '"') {
        if (clean[i + 1] === '"') {
          cell += '"';
          i++;
        } else {
          inQuotes = false;
        }
      } else {
        cell += ch;
      }
    } else if (ch === '"') {
      inQuotes = true;
    } else if (ch === ",") {
      row.push(cell);
      cell = "";
    } else if (ch === "\n") {
      row.push(cell);
      if (row.some((c) => c !== "")) rows.push(row);
      row = [];
      cell = "";
    } else if (ch !== "\r") {
      cell += ch;
    }
  }
  if (cell !== "" || row.length > 0) {
    row.push(cell);
    if (row.some((c) => c !== "")) rows.push(row);
  }
  if (rows.length === 0) return [];
  const headers = rows[0].map((h) => h.trim());
  return rows.slice(1).map((r) => {
    const obj = {};
    for (let i = 0; i < headers.length; i++) {
      obj[headers[i]] = (r[i] ?? "").trim();
    }
    return obj;
  });
}

export function haversineMeters(lat1, lon1, lat2, lon2) {
  const R = 6371000.0;
  const toRad = (deg) => (deg * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) ** 2;
  return 2 * R * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

function clamp100(v) {
  return Math.max(0.0, Math.min(100.0, v));
}

function round2(v) {
  return Math.round(v * 100) / 100;
}

function tierCriticalityScore(drainType) {
  if (drainType === "PRIMARY") return 90.0;
  if (drainType === "SECONDARY") return 65.0;
  return 40.0;
}

function severityMultiplier(incident) {
  const map = { SEVERE: 1.25, HIGH: 1.15, MODERATE: 1.0, UNKNOWN: 1.0, LOW: 0.75 };
  let base = map[incident.severity_level] ?? 1.0;
  if (incident.incident_category === "ROAD_FLOOD" || incident.incident_category === "LOW_LYING") {
    base = Math.min(1.30, base + 0.05);
  }
  return base;
}

export function computeInspectionConditionScore(blockage, damage) {
  const bMap = { NONE: 0, LOW: 25, MODERATE: 55, HIGH: 80, SEVERE: 100 };
  const dMap = { NONE: 0, MINOR: 20, MODERATE: 50, MAJOR: 80, COLLAPSED: 100 };
  return 0.6 * (bMap[blockage] ?? 50) + 0.4 * (dMap[damage] ?? 50);
}

function conditionBaselineFromDrainState(cond) {
  const map = { GOOD: 15.0, FAIR: 40.0, POOR: 70.0, CRITICAL: 95.0 };
  return map[cond] ?? UNINSPECTED_CONDITION_BASELINE;
}

export function classifyDps(dps, cfg = RISK_CONFIG) {
  if (dps >= cfg.criticalThreshold) return "CRITICAL";
  if (dps >= cfg.highThreshold) return "HIGH";
  if (dps >= cfg.moderateThreshold) return "MODERATE";
  return "LOW";
}

export function evaluateDrain(drain, context, cfg = RISK_CONFIG) {
  // 1. Historical Flood Vulnerability (F)
  let rawExposure = 0.0;
  let nearbyCount = 0;
  for (const inc of context.floodIncidents) {
    if (
      Math.abs(drain.centroid_lat - inc.latitude) > DEGREE_BOUND_MARGIN ||
      Math.abs(drain.centroid_lon - inc.longitude) > DEGREE_BOUND_MARGIN
    ) {
      continue;
    }
    const dist = haversineMeters(drain.centroid_lat, drain.centroid_lon, inc.latitude, inc.longitude);
    if (dist <= cfg.floodSearchRadiusMeters) {
      nearbyCount++;
      const proxWeight = 1.0 - dist / cfg.floodSearchRadiusMeters;
      rawExposure += proxWeight * severityMultiplier(inc);
    }
  }
  const scoreF = clamp100(100.0 * (rawExposure / cfg.floodExposureCap));

  // 2. Physical Drain Condition (C)
  let scoreC;
  let uninspected = false;
  let conditionDetail;
  if (context.latestInspection) {
    scoreC = clamp100(
      computeInspectionConditionScore(
        context.latestInspection.blockage_severity,
        context.latestInspection.damage_severity
      )
    );
    conditionDetail = `Inspected (${context.latestInspection.blockage_severity} blockage, ${context.latestInspection.damage_severity} damage -> ${scoreC.toFixed(1)})`;
  } else if (drain.current_condition && drain.current_condition !== "UNINSPECTED") {
    scoreC = conditionBaselineFromDrainState(drain.current_condition);
    conditionDetail = `Condition=${drain.current_condition} (inferred ${scoreC.toFixed(1)})`;
  } else {
    uninspected = true;
    scoreC = UNINSPECTED_CONDITION_BASELINE;
    conditionDetail = "UNINSPECTED baseline (C=50.0)";
  }

  // 3. Infrastructure Impact (I)
  const tierScore = tierCriticalityScore(drain.drain_type);
  const lengthScore = clamp100(100.0 * (drain.computed_length_m / LENGTH_SATURATION_METERS));
  const ward = context.ward;
  let wardDeficit = BBMP_URBAN_DRAINAGE_DEFICIT_BASELINE;
  if (ward && ward.open_drain_pct != null && ward.no_drain_pct != null) {
    wardDeficit = clamp100(ward.open_drain_pct + 2.0 * ward.no_drain_pct);
  }
  const scoreI = clamp100(0.55 * tierScore + 0.25 * lengthScore + 0.20 * wardDeficit);

  // 4. Maintenance Delay (M)
  let scoreM;
  let maintDetail;
  if (drain.last_maintenance_date) {
    const msPerDay = 86400000;
    const days = Math.max(
      0,
      Math.floor((new Date(context.asOfDate) - new Date(drain.last_maintenance_date)) / msPerDay)
    );
    scoreM = clamp100(100.0 * (days / cfg.maintenanceCapDays));
    maintDetail = `${days} days since maintenance`;
  } else {
    scoreM = UNKNOWN_MAINTENANCE_BASELINE;
    maintDetail = "No maintenance history (baseline 60.0)";
  }
  if (context.hasOverduePendingMaintenance) {
    scoreM = clamp100(scoreM + 20.0);
    maintDetail += " +20 overdue work order";
  }

  // 5. Population Exposure (P)
  let scoreP;
  let popDetail;
  if (ward) {
    scoreP = clamp100(100.0 * ((ward.population - MIN_WARD_POP) / (MAX_WARD_POP - MIN_WARD_POP)));
    popDetail = `Ward ${ward.ward_num} (${ward.ward_name}, pop ${ward.population.toLocaleString()})`;
  } else {
    scoreP = UNMAPPED_WARD_POPULATION_BASELINE;
    popDetail = "Ward unmapped (city baseline 50.0)";
  }

  const wF = round2(cfg.weightFlood * scoreF);
  const wC = round2(cfg.weightCondition * scoreC);
  const wI = round2(cfg.weightImpact * scoreI);
  const wM = round2(cfg.weightMaintenance * scoreM);
  const wP = round2(cfg.weightPopulation * scoreP);

  const totalDps = round2(
    clamp100(
      cfg.weightFlood * scoreF +
        cfg.weightCondition * scoreC +
        cfg.weightImpact * scoreI +
        cfg.weightMaintenance * scoreM +
        cfg.weightPopulation * scoreP
    )
  );
  const priorityCategory = classifyDps(totalDps, cfg);

  const explanationSummary = [
    `DPS=${totalDps.toFixed(2)} (${priorityCategory})`,
    `F=${scoreF.toFixed(1)} (${nearbyCount} flood pts within ${cfg.floodSearchRadiusMeters}m, w=${wF.toFixed(2)})`,
    `C=${scoreC.toFixed(1)} (${conditionDetail}, w=${wC.toFixed(2)})`,
    `I=${scoreI.toFixed(1)} (${drain.drain_type}, ${Math.round(drain.computed_length_m)}m, w=${wI.toFixed(2)})`,
    `M=${scoreM.toFixed(1)} (${maintDetail}, w=${wM.toFixed(2)})`,
    `P=${scoreP.toFixed(1)} (${popDetail}, w=${wP.toFixed(2)})`,
  ].join(" | ");

  return {
    drain_code: drain.drain_code,
    location_name: drain.location_name,
    drain_type: drain.drain_type,
    ward_num: drain.ward_num,
    ward_name: ward ? ward.ward_name : "Unmapped",
    current_condition: drain.current_condition,
    computed_length_m: drain.computed_length_m,
    score_f: round2(scoreF),
    score_c: round2(scoreC),
    score_i: round2(scoreI),
    score_m: round2(scoreM),
    score_p: round2(scoreP),
    w_f: wF,
    w_c: wC,
    w_i: wI,
    w_m: wM,
    w_p: wP,
    total_dps: totalDps,
    priority_category: priorityCategory,
    is_uninspected: uninspected,
    nearby_flood_count: nearbyCount,
    explanation_summary: explanationSummary,
  };
}
