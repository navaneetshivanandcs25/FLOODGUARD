import { FloodGuardStore } from "./store.js";

const store = new FloodGuardStore();
let activeView = "dashboard";
let selectedDrainCode = null;

const VIEW_META = {
  dashboard: ["Dashboard", "Bengaluru stormwater drainage overview and DPS risk distribution"],
  drainage: ["Drainage Registry", "Search and filter 6,839 Bengaluru primary, secondary, and tertiary drains"],
  floods: ["Flood Incidents", "Inspect historical flood-prone locations and log new spatially-linked incidents"],
  inspections: ["Inspections", "Record field blockage/damage inspections and update drain condition & DPS"],
  risk: ["Risk Assessment", "Explainable Drainage Priority Score (DPS) rankings and component breakdown"],
  map: ["Map View", "Interactive Bengaluru map of flood-prone locations and highest-priority drains"],
  maintenance: ["Maintenance", "Schedule drainage work orders and compare pre/post-maintenance condition"],
  reports: ["Analytics & Reports", "Ward-level flood/risk analytics and CSV / printable PDF exports"],
};

function esc(val) {
  return String(val ?? "")
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;");
}

function showToast(msg) {
  const toast = document.getElementById("toast");
  toast.textContent = msg;
  toast.classList.remove("hidden");
  clearTimeout(showToast._t);
  showToast._t = setTimeout(() => toast.classList.add("hidden"), 2800);
}

function downloadCsv(filename, headers, rows) {
  const lines = [headers.join(",")];
  for (const r of rows) {
    lines.push(
      r
        .map((c) => {
          const s = String(c ?? "");
          return /[",\n]/.test(s) ? `"${s.replaceAll('"', '""')}"` : s;
        })
        .join(",")
    );
  }
  const blob = new Blob(["\ufeff" + lines.join("\n")], { type: "text/csv;charset=utf-8;" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}

function setView(viewKey) {
  activeView = viewKey;
  document.querySelectorAll(".nav-btn").forEach((btn) => {
    btn.classList.toggle("active", btn.dataset.view === viewKey);
  });
  const [title, subtitle] = VIEW_META[viewKey] || VIEW_META.dashboard;
  document.getElementById("pageTitle").textContent = title;
  document.getElementById("pageSubtitle").textContent = subtitle;
  renderActiveView();
}

function renderActiveView() {
  if (!store.ready) return;
  const container = document.getElementById("viewContainer");
  switch (activeView) {
    case "dashboard":
      renderDashboard(container);
      break;
    case "drainage":
      renderDrainage(container);
      break;
    case "floods":
      renderFloods(container);
      break;
    case "inspections":
      renderInspections(container);
      break;
    case "risk":
      renderRisk(container);
      break;
    case "map":
      renderMap(container);
      break;
    case "maintenance":
      renderMaintenance(container);
      break;
    case "reports":
      renderReports(container);
      break;
  }
}

function renderDashboard(el) {
  const counts = { CRITICAL: 0, HIGH: 0, MODERATE: 0, LOW: 0 };
  let uninspected = 0;
  for (const a of store.assessments) {
    counts[a.priority_category]++;
    if (a.is_uninspected) uninspected++;
  }
  const total = store.drains.length;
  const top10 = store.assessments.slice(0, 10);

  const bar = (label, count, color) => {
    const pct = total ? ((count / total) * 100).toFixed(1) : 0;
    return `
      <div class="bar-row">
        <div><strong>${label}</strong> (${count.toLocaleString()})</div>
        <div class="bar-track"><div class="bar-fill" style="width:${pct}%;background:${color}"></div></div>
        <div>${pct}%</div>
      </div>
    `;
  };

  el.innerHTML = `
    <div class="kpi-grid">
      <div class="kpi-card">
        <div class="kpi-label">Registered Drains</div>
        <div class="kpi-value">${total.toLocaleString()}</div>
        <div class="kpi-sub">Primary, Secondary &amp; Tertiary</div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">Flood-Prone Locations</div>
        <div class="kpi-value">${store.floods.length.toLocaleString()}</div>
        <div class="kpi-sub">${store.edits.floods.length} added locally</div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">Uninspected Drains</div>
        <div class="kpi-value">${uninspected.toLocaleString()}</div>
        <div class="kpi-sub">${store.edits.inspections.length} local inspections</div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">Critical + High DPS</div>
        <div class="kpi-value">${(counts.CRITICAL + counts.HIGH).toLocaleString()}</div>
        <div class="kpi-sub">CRITICAL: ${counts.CRITICAL} | HIGH: ${counts.HIGH}</div>
      </div>
    </div>

    <div class="grid-2">
      <div class="card">
        <h3 style="margin-bottom:12px">Priority Distribution</h3>
        ${bar("CRITICAL (>=75)", counts.CRITICAL, "var(--critical)")}
        ${bar("HIGH (55-74.99)", counts.HIGH, "var(--high)")}
        ${bar("MODERATE (35-54.99)", counts.MODERATE, "var(--moderate)")}
        ${bar("LOW (<35)", counts.LOW, "var(--low)")}
      </div>

      <div class="card">
        <h3 style="margin-bottom:12px">Dataset &amp; Storage Mode</h3>
        <p style="color:var(--muted);line-height:1.6">
          Loaded <strong>${store.wards.length}</strong> BBMP wards, <strong>${total.toLocaleString()}</strong> stormwater drains,
          and <strong>${store.floods.length}</strong> flood points directly from <code>web/data/</code>.
          New inspections, flood reports, and maintenance work orders are saved in your browser's
          <code>localStorage</code> and immediately recalculate DPS scores.
        </p>
      </div>
    </div>

    <div class="card">
      <h3 style="margin-bottom:10px">Top 10 Highest-Priority Drains (DPS)</h3>
      <div class="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Rank</th>
              <th>Drain Code</th>
              <th>Type</th>
              <th>Ward</th>
              <th>Nearby Floods</th>
              <th>DPS</th>
              <th>Priority</th>
            </tr>
          </thead>
          <tbody>
            ${top10
              .map(
                (a, i) => `
              <tr>
                <td>#${i + 1}</td>
                <td><strong>${esc(a.drain_code)}</strong></td>
                <td>${esc(a.drain_type)}</td>
                <td>${esc(a.ward_name)}</td>
                <td>${a.nearby_flood_count}</td>
                <td><strong>${a.total_dps.toFixed(2)}</strong></td>
                <td><span class="badge badge-${a.priority_category}">${a.priority_category}</span></td>
              </tr>`
              )
              .join("")}
          </tbody>
        </table>
      </div>
    </div>
  `;
}

function renderDrainage(el) {
  el.innerHTML = `
    <div class="card toolbar">
      <input id="drainSearch" type="text" placeholder="Search drain code, location, or ward..." style="min-width:240px" />
      <select id="drainTypeFilter">
        <option value="">All Drain Types</option>
        <option value="PRIMARY">PRIMARY</option>
        <option value="SECONDARY">SECONDARY</option>
        <option value="TERTIARY">TERTIARY</option>
      </select>
      <select id="drainCondFilter">
        <option value="">All Conditions</option>
        <option value="UNINSPECTED">UNINSPECTED</option>
        <option value="GOOD">GOOD</option>
        <option value="FAIR">FAIR</option>
        <option value="POOR">POOR</option>
        <option value="CRITICAL">CRITICAL</option>
      </select>
      <span id="drainCount" style="margin-left:auto;color:var(--muted);font-size:12.5px"></span>
    </div>
    <div class="card">
      <div class="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Drain Code</th>
              <th>Type</th>
              <th>Location</th>
              <th>Ward</th>
              <th>Length (m)</th>
              <th>Condition</th>
              <th>DPS</th>
            </tr>
          </thead>
          <tbody id="drainTbody"></tbody>
        </table>
      </div>
    </div>
  `;

  const searchEl = document.getElementById("drainSearch");
  const typeEl = document.getElementById("drainTypeFilter");
  const condEl = document.getElementById("drainCondFilter");

  const update = () => {
    const q = searchEl.value.trim().toLowerCase();
    const t = typeEl.value;
    const c = condEl.value;
    const matched = store.drains.filter((d) => {
      if (t && d.drain_type !== t) return false;
      if (c && d.current_condition !== c) return false;
      if (q) {
        const w = d.ward_num ? store.wardMap.get(d.ward_num)?.ward_name?.toLowerCase() || "" : "";
        return (
          d.drain_code.toLowerCase().includes(q) ||
          d.location_name.toLowerCase().includes(q) ||
          w.includes(q) ||
          String(d.ward_num || "").includes(q)
        );
      }
      return true;
    });
    const shown = matched.slice(0, 200);
    document.getElementById("drainCount").textContent = `Showing ${shown.length} of ${matched.length.toLocaleString()} matching drains`;
    document.getElementById("drainTbody").innerHTML = shown
      .map((d) => {
        const wName = d.ward_num ? store.wardMap.get(d.ward_num)?.ward_name || `Ward ${d.ward_num}` : "Unmapped";
        const dps = store.assessmentMap.get(d.drain_code)?.total_dps ?? 0;
        return `
          <tr>
            <td><strong>${esc(d.drain_code)}</strong></td>
            <td>${esc(d.drain_type)}</td>
            <td>${esc(d.location_name)}</td>
            <td>${esc(wName)}</td>
            <td>${Math.round(d.computed_length_m).toLocaleString()}</td>
            <td><span class="badge badge-${d.current_condition}">${d.current_condition}</span></td>
            <td><strong>${dps.toFixed(2)}</strong></td>
          </tr>`;
      })
      .join("");
  };

  searchEl.addEventListener("input", update);
  typeEl.addEventListener("change", update);
  condEl.addEventListener("change", update);
  update();
}

function renderFloods(el) {
  el.innerHTML = `
    <div class="card">
      <h3 style="margin-bottom:10px">Log New Flood Incident (Bengaluru Bounds)</h3>
      <form id="floodForm" class="form-grid">
        <div class="field"><label>Location Name</label><input id="fLoc" type="text" required placeholder="e.g., Silk Board Junction" /></div>
        <div class="field"><label>Latitude (12.75–13.20)</label><input id="fLat" type="number" step="0.000001" required value="12.9172" /></div>
        <div class="field"><label>Longitude (77.35–77.85)</label><input id="fLon" type="number" step="0.000001" required value="77.6229" /></div>
        <div class="field">
          <label>Severity</label>
          <select id="fSev">
            <option value="MODERATE">MODERATE</option>
            <option value="HIGH">HIGH</option>
            <option value="SEVERE">SEVERE</option>
            <option value="LOW">LOW</option>
          </select>
        </div>
        <div class="field">
          <label>Category</label>
          <select id="fCat">
            <option value="ROAD_FLOOD">ROAD_FLOOD</option>
            <option value="LOW_LYING">LOW_LYING</option>
            <option value="LAKE_OVERFLOW">LAKE_OVERFLOW</option>
            <option value="GENERAL">GENERAL</option>
          </select>
        </div>
        <button class="btn btn-primary" type="submit">Add Flood Incident</button>
      </form>
    </div>

    <div class="card toolbar">
      <input id="floodSearch" type="text" placeholder="Search flood location or zone..." style="min-width:240px" />
      <select id="floodSevFilter">
        <option value="">All Severities</option>
        <option value="SEVERE">SEVERE</option>
        <option value="HIGH">HIGH</option>
        <option value="MODERATE">MODERATE</option>
        <option value="LOW">LOW</option>
        <option value="UNKNOWN">UNKNOWN</option>
      </select>
      <span id="floodCount" style="margin-left:auto;color:var(--muted);font-size:12.5px"></span>
    </div>

    <div class="card">
      <div class="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Location</th>
              <th>Zone</th>
              <th>Ward #</th>
              <th>Severity</th>
              <th>Category</th>
              <th>Linked Drain</th>
              <th>Source</th>
            </tr>
          </thead>
          <tbody id="floodTbody"></tbody>
        </table>
      </div>
    </div>
  `;

  document.getElementById("floodForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const lat = Number(document.getElementById("fLat").value);
    const lon = Number(document.getElementById("fLon").value);
    if (lat < 12.75 || lat > 13.20 || lon < 77.35 || lon > 77.85) {
      showToast("Coordinates must be within Bengaluru bounds (12.75–13.20, 77.35–77.85).");
      return;
    }
    try {
      await store.addFloodIncident({
        location_name: document.getElementById("fLoc").value.trim(),
        latitude: lat,
        longitude: lon,
        severity_level: document.getElementById("fSev").value,
        incident_category: document.getElementById("fCat").value,
      });
      showToast("Flood incident saved & DPS scores recalculated.");
      renderFloods(el);
    } catch (err) {
      showToast(`Error: ${err.message}`);
    }
  });

  const searchEl = document.getElementById("floodSearch");
  const sevEl = document.getElementById("floodSevFilter");
  const update = () => {
    const q = searchEl.value.trim().toLowerCase();
    const s = sevEl.value;
    const matched = store.floods.filter((f) => {
      if (s && f.severity_level !== s) return false;
      if (q) {
        return f.location_name.toLowerCase().includes(q) || (f.zone_name || "").toLowerCase().includes(q);
      }
      return true;
    });
    const shown = matched.slice(0, 200);
    document.getElementById("floodCount").textContent = `Showing ${shown.length} of ${matched.length} flood records`;
    document.getElementById("floodTbody").innerHTML = shown
      .map(
        (f) => `
        <tr>
          <td><strong>${esc(f.location_name)}</strong></td>
          <td>${esc(f.zone_name || "-")}</td>
          <td>${esc(f.ward_num || "-")}</td>
          <td>${esc(f.severity_level)}</td>
          <td>${esc(f.incident_category)}</td>
          <td>${esc(f.linked_drain_id || "Unlinked")} ${f.link_distance_m ? `(${f.link_distance_m}m)` : ""}</td>
          <td>${esc(f.data_source)}</td>
        </tr>`
      )
      .join("");
  };
  searchEl.addEventListener("input", update);
  sevEl.addEventListener("change", update);
  update();
}

function renderInspections(el) {
  const today = new Date().toISOString().slice(0, 10);
  el.innerHTML = `
    <div class="card">
      <h3 style="margin-bottom:10px">Record Drain Field Inspection</h3>
      <form id="inspForm" class="form-grid">
        <div class="field"><label>Drain Code</label><input id="iCode" type="text" required placeholder="e.g., SWD-PRI-0001" value="${esc(store.assessments[0]?.drain_code || "SWD-PRI-0001")}" /></div>
        <div class="field"><label>Inspector Name</label><input id="iName" type="text" required placeholder="e.g., A. Kumar" /></div>
        <div class="field"><label>Inspection Date</label><input id="iDate" type="date" required value="${today}" max="${today}" /></div>
        <div class="field">
          <label>Blockage Severity</label>
          <select id="iBlock">
            <option value="NONE">NONE</option>
            <option value="LOW">LOW</option>
            <option value="MODERATE" selected>MODERATE</option>
            <option value="HIGH">HIGH</option>
            <option value="SEVERE">SEVERE</option>
          </select>
        </div>
        <div class="field">
          <label>Structural Damage</label>
          <select id="iDmg">
            <option value="NONE">NONE</option>
            <option value="MINOR" selected>MINOR</option>
            <option value="MODERATE">MODERATE</option>
            <option value="MAJOR">MAJOR</option>
            <option value="COLLAPSED">COLLAPSED</option>
          </select>
        </div>
        <div class="field">
          <label>Overall Condition</label>
          <select id="iCond">
            <option value="GOOD">GOOD</option>
            <option value="FAIR">FAIR</option>
            <option value="POOR" selected>POOR</option>
            <option value="CRITICAL">CRITICAL</option>
          </select>
        </div>
        <button class="btn btn-primary" type="submit">Save Inspection</button>
      </form>
    </div>

    <div class="card">
      <h3 style="margin-bottom:10px">Recorded Inspections (${store.edits.inspections.length})</h3>
      <div class="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Date</th>
              <th>Drain Code</th>
              <th>Inspector</th>
              <th>Blockage</th>
              <th>Damage</th>
              <th>Overall Condition</th>
            </tr>
          </thead>
          <tbody>
            ${
              store.edits.inspections.length === 0
                ? `<tr><td colspan="6" style="color:var(--muted)">No inspections recorded yet. Submit the form above to inspect a drain and update its DPS.</td></tr>`
                : store.edits.inspections
                    .map(
                      (i) => `
                  <tr>
                    <td>${esc(i.inspection_date)}</td>
                    <td><strong>${esc(i.drain_code)}</strong></td>
                    <td>${esc(i.inspector_name)}</td>
                    <td>${esc(i.blockage_severity)}</td>
                    <td>${esc(i.damage_severity)}</td>
                    <td><span class="badge badge-${i.overall_condition}">${i.overall_condition}</span></td>
                  </tr>`
                    )
                    .join("")
            }
          </tbody>
        </table>
      </div>
    </div>
  `;

  document.getElementById("inspForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const code = document.getElementById("iCode").value.trim().toUpperCase();
    if (!store.drains.some((d) => d.drain_code === code)) {
      showToast(`Drain code "${code}" not found.`);
      return;
    }
    try {
      await store.addInspection({
        drain_code: code,
        inspector_name: document.getElementById("iName").value.trim(),
        inspection_date: document.getElementById("iDate").value,
        blockage_severity: document.getElementById("iBlock").value,
        damage_severity: document.getElementById("iDmg").value,
        overall_condition: document.getElementById("iCond").value,
        status: "COMPLETED",
      });
      showToast(`Inspection saved for ${code} & DPS updated.`);
      renderInspections(el);
    } catch (err) {
      showToast(`Error: ${err.message}`);
    }
  });
}

function renderRisk(el) {
  el.innerHTML = `
    <div class="card toolbar">
      <input id="riskSearch" type="text" placeholder="Search drain code or ward..." style="min-width:230px" />
      <select id="riskPriFilter">
        <option value="">All Priorities</option>
        <option value="CRITICAL">CRITICAL</option>
        <option value="HIGH">HIGH</option>
        <option value="MODERATE">MODERATE</option>
        <option value="LOW">LOW</option>
      </select>
      <select id="riskTypeFilter">
        <option value="">All Drain Types</option>
        <option value="PRIMARY">PRIMARY</option>
        <option value="SECONDARY">SECONDARY</option>
        <option value="TERTIARY">TERTIARY</option>
      </select>
      <span id="riskCount" style="margin-left:auto;color:var(--muted);font-size:12.5px"></span>
    </div>

    <div class="card">
      <div class="table-wrap" style="max-height:300px">
        <table>
          <thead>
            <tr>
              <th>Drain Code</th>
              <th>Type</th>
              <th>Ward</th>
              <th>Condition</th>
              <th>F</th>
              <th>C</th>
              <th>I</th>
              <th>M</th>
              <th>P</th>
              <th>Total DPS</th>
              <th>Priority</th>
            </tr>
          </thead>
          <tbody id="riskTbody"></tbody>
        </table>
      </div>
    </div>

    <div class="card" id="explainPanel">
      <h3 style="margin-bottom:10px">Explainability Inspector Panel</h3>
      <p style="color:var(--muted)">Click any drain row above to inspect its weighted DPS breakdown.</p>
    </div>
  `;

  const searchEl = document.getElementById("riskSearch");
  const priEl = document.getElementById("riskPriFilter");
  const typeEl = document.getElementById("riskTypeFilter");

  const renderExplain = (a) => {
    if (!a) return;
    selectedDrainCode = a.drain_code;
    const row = (label, score, weighted) => `
      <div class="bar-row">
        <div>${label}</div>
        <div class="bar-track"><div class="bar-fill" style="width:${score}%"></div></div>
        <div>${score.toFixed(1)} (+${weighted.toFixed(2)})</div>
      </div>`;
    document.getElementById("explainPanel").innerHTML = `
      <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:12px">
        <h3>${esc(a.drain_code)} — ${esc(a.location_name)}</h3>
        <span class="badge badge-${a.priority_category}">DPS ${a.total_dps.toFixed(2)} (${a.priority_category})</span>
      </div>
      ${row("Flood Exposure (F, 30%)", a.score_f, a.w_f)}
      ${row("Drain Condition (C, 25%)", a.score_c, a.w_c)}
      ${row("Infra Impact (I, 20%)", a.score_i, a.w_i)}
      ${row("Maint. Delay (M, 15%)", a.score_m, a.w_m)}
      ${row("Population (P, 10%)", a.score_p, a.w_p)}
      <p style="margin-top:10px;font-size:12.5px;color:#334155;background:#f8fafc;padding:10px;border-radius:6px;border:1px solid var(--border)">
        ${esc(a.explanation_summary)}
      </p>
    `;
  };

  const update = () => {
    const q = searchEl.value.trim().toLowerCase();
    const p = priEl.value;
    const t = typeEl.value;
    const matched = store.assessments.filter((a) => {
      if (p && a.priority_category !== p) return false;
      if (t && a.drain_type !== t) return false;
      if (q) {
        return (
          a.drain_code.toLowerCase().includes(q) ||
          a.location_name.toLowerCase().includes(q) ||
          a.ward_name.toLowerCase().includes(q)
        );
      }
      return true;
    });
    const shown = matched.slice(0, 200);
    document.getElementById("riskCount").textContent = `Showing ${shown.length} of ${matched.length.toLocaleString()} drains`;
    const tbody = document.getElementById("riskTbody");
    tbody.innerHTML = shown
      .map(
        (a) => `
        <tr data-code="${esc(a.drain_code)}" class="${a.drain_code === selectedDrainCode ? "selected" : ""}" style="cursor:pointer">
          <td><strong>${esc(a.drain_code)}</strong></td>
          <td>${esc(a.drain_type)}</td>
          <td>${esc(a.ward_name)}</td>
          <td><span class="badge badge-${a.current_condition}">${a.current_condition}</span></td>
          <td>${a.score_f.toFixed(1)}</td>
          <td>${a.score_c.toFixed(1)}</td>
          <td>${a.score_i.toFixed(1)}</td>
          <td>${a.score_m.toFixed(1)}</td>
          <td>${a.score_p.toFixed(1)}</td>
          <td><strong>${a.total_dps.toFixed(2)}</strong></td>
          <td><span class="badge badge-${a.priority_category}">${a.priority_category}</span></td>
        </tr>`
      )
      .join("");

    tbody.querySelectorAll("tr").forEach((tr) => {
      tr.addEventListener("click", () => {
        const item = store.assessmentMap.get(tr.dataset.code);
        renderExplain(item);
        tbody.querySelectorAll("tr").forEach((r) => r.classList.remove("selected"));
        tr.classList.add("selected");
      });
    });

    if (!selectedDrainCode && shown.length > 0) {
      renderExplain(shown[0]);
    } else if (selectedDrainCode && store.assessmentMap.has(selectedDrainCode)) {
      renderExplain(store.assessmentMap.get(selectedDrainCode));
    }
  };

  searchEl.addEventListener("input", update);
  priEl.addEventListener("change", update);
  typeEl.addEventListener("change", update);
  update();
}

function renderMap(el) {
  el.innerHTML = `
    <div class="card toolbar">
      <label style="display:flex;align-items:center;gap:6px;cursor:pointer">
        <input id="toggleFloods" type="checkbox" checked /> Flood Locations (${store.floods.length})
      </label>
      <label style="display:flex;align-items:center;gap:6px;cursor:pointer">
        <input id="toggleDrains" type="checkbox" checked /> Top 150 Priority Drains
      </label>
      <span style="margin-left:auto;color:var(--muted);font-size:12.5px">
        Red/Orange = High/Critical Drains | Blue = Flood Points
      </span>
    </div>
    <div class="card">
      <div id="mapContainer"></div>
    </div>
  `;

  if (!window.L) {
    document.getElementById("mapContainer").innerHTML =
      `<p style="padding:20px;color:var(--muted)">Leaflet map library could not load (check internet connection).</p>`;
    return;
  }

  const map = window.L.map("mapContainer").setView([12.9716, 77.5946], 11);
  window.L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
    attribution: "&copy; OpenStreetMap contributors",
    maxZoom: 18,
  }).addTo(map);

  const floodLayer = window.L.layerGroup().addTo(map);
  for (const f of store.floods) {
    if (!Number.isFinite(f.latitude) || !Number.isFinite(f.longitude)) continue;
    window.L.circleMarker([f.latitude, f.longitude], {
      radius: 5,
      color: "#0284c7",
      fillColor: "#38bdf8",
      fillOpacity: 0.75,
      weight: 1.5,
    })
      .bindPopup(`<strong>${esc(f.location_name)}</strong><br/>Severity: ${esc(f.severity_level)}<br/>Zone: ${esc(f.zone_name || "-")}`)
      .addTo(floodLayer);
  }

  const drainLayer = window.L.layerGroup().addTo(map);
  const drainByCode = new Map(store.drains.map((d) => [d.drain_code, d]));
  for (const a of store.assessments.slice(0, 150)) {
    const d = drainByCode.get(a.drain_code);
    if (!d || !Number.isFinite(d.centroid_lat) || !Number.isFinite(d.centroid_lon)) continue;
    const color =
      a.priority_category === "CRITICAL"
        ? "#dc2626"
        : a.priority_category === "HIGH"
          ? "#ea580c"
          : "#d97706";
    window.L.circleMarker([d.centroid_lat, d.centroid_lon], {
      radius: 6,
      color,
      fillColor: color,
      fillOpacity: 0.85,
      weight: 1.5,
    })
      .bindPopup(
        `<strong>${esc(a.drain_code)}</strong> (${esc(a.drain_type)})<br/>Ward: ${esc(a.ward_name)}<br/>Condition: ${esc(a.current_condition)}<br/><strong>DPS: ${a.total_dps.toFixed(2)} (${a.priority_category})</strong>`
      )
      .addTo(drainLayer);
  }

  document.getElementById("toggleFloods").addEventListener("change", (e) => {
    if (e.target.checked) floodLayer.addTo(map);
    else map.removeLayer(floodLayer);
  });
  document.getElementById("toggleDrains").addEventListener("change", (e) => {
    if (e.target.checked) drainLayer.addTo(map);
    else map.removeLayer(drainLayer);
  });
}

function renderMaintenance(el) {
  const today = new Date().toISOString().slice(0, 10);
  el.innerHTML = `
    <div class="card">
      <h3 style="margin-bottom:10px">Schedule Maintenance Work Order</h3>
      <form id="maintForm" class="form-grid">
        <div class="field"><label>Drain Code</label><input id="mCode" type="text" required value="${esc(store.assessments[0]?.drain_code || "SWD-PRI-0001")}" /></div>
        <div class="field">
          <label>Work Type</label>
          <select id="mType">
            <option value="DESILTING">DESILTING</option>
            <option value="DEBRIS_CLEARANCE">DEBRIS_CLEARANCE</option>
            <option value="STRUCTURAL_REPAIR">STRUCTURAL_REPAIR</option>
            <option value="REHABILITATION">REHABILITATION</option>
            <option value="INSPECTION_FOLLOWUP">INSPECTION_FOLLOWUP</option>
          </select>
        </div>
        <div class="field"><label>Scheduled Date</label><input id="mDate" type="date" required value="${today}" /></div>
        <div class="field"><label>Assigned Team</label><input id="mTeam" type="text" required placeholder="e.g., Zone South Crew 2" /></div>
        <button class="btn btn-primary" type="submit">Create Work Order</button>
      </form>
    </div>

    <div class="card">
      <h3 style="margin-bottom:10px">Maintenance Work Orders (${store.edits.maintenance.length})</h3>
      <div class="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Drain Code</th>
              <th>Work Type</th>
              <th>Scheduled</th>
              <th>Team</th>
              <th>Pre → Post Condition</th>
              <th>Status</th>
              <th>Action</th>
            </tr>
          </thead>
          <tbody id="maintTbody">
            ${
              store.edits.maintenance.length === 0
                ? `<tr><td colspan="7" style="color:var(--muted)">No maintenance work orders yet. Create one above to track pre/post conditions.</td></tr>`
                : store.edits.maintenance
                    .map(
                      (m) => `
                  <tr>
                    <td><strong>${esc(m.drain_code)}</strong></td>
                    <td>${esc(m.work_type)}</td>
                    <td>${esc(m.scheduled_date)}</td>
                    <td>${esc(m.assigned_team)}</td>
                    <td>${esc(m.pre_condition)} → ${esc(m.post_condition || "-")}</td>
                    <td><span class="badge badge-${m.status}">${m.status}</span></td>
                    <td>
                      ${
                        m.status !== "COMPLETED"
                          ? `<button class="btn btn-secondary complete-btn" data-id="${m.id}">Mark Completed (GOOD)</button>`
                          : `Completed ${esc(m.completed_date)}`
                      }
                    </td>
                  </tr>`
                    )
                    .join("")
            }
          </tbody>
        </table>
      </div>
    </div>
  `;

  document.getElementById("maintForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const code = document.getElementById("mCode").value.trim().toUpperCase();
    if (!store.drains.some((d) => d.drain_code === code)) {
      showToast(`Drain code "${code}" not found.`);
      return;
    }
    try {
      await store.addMaintenance({
        drain_code: code,
        work_type: document.getElementById("mType").value,
        status: "PENDING",
        scheduled_date: document.getElementById("mDate").value,
        assigned_team: document.getElementById("mTeam").value.trim(),
      });
      showToast(`Work order created for ${code}.`);
      renderMaintenance(el);
    } catch (err) {
      showToast(`Error: ${err.message}`);
    }
  });

  el.querySelectorAll(".complete-btn").forEach((btn) => {
    btn.addEventListener("click", async () => {
      try {
        await store.completeMaintenance(Number(btn.dataset.id), "GOOD");
        showToast("Work order completed & DPS recalculated.");
        renderMaintenance(el);
      } catch (err) {
        showToast(`Error: ${err.message}`);
      }
    });
  });
}

function renderReports(el) {
  const wardRows = store.getWardSummaries();
  const highDrains = store.assessments.filter(
    (a) => a.priority_category === "CRITICAL" || a.priority_category === "HIGH"
  );

  el.innerHTML = `
    <div class="card toolbar">
      <button id="expHighCsv" class="btn btn-primary">Export High-Priority CSV (${highDrains.length})</button>
      <button id="expWardCsv" class="btn btn-secondary">Export Ward Summary CSV (${wardRows.length})</button>
      <button id="printPdfBtn" class="btn btn-secondary">Print / Save PDF</button>
    </div>

    <div class="card">
      <h3 style="margin-bottom:10px">Ward-Level Flood &amp; Priority Summary (Top 50 by High/Critical Drains)</h3>
      <div class="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Ward #</th>
              <th>Ward Name</th>
              <th>Zone</th>
              <th>Population</th>
              <th>Drains</th>
              <th>Floods</th>
              <th>High/Critical</th>
              <th>Avg DPS</th>
            </tr>
          </thead>
          <tbody>
            ${wardRows
              .slice(0, 50)
              .map(
                (w) => `
              <tr>
                <td>${w.ward_num}</td>
                <td><strong>${esc(w.ward_name)}</strong></td>
                <td>${esc(w.zone_name)}</td>
                <td>${w.population.toLocaleString()}</td>
                <td>${w.drain_count}</td>
                <td>${w.flood_count}</td>
                <td><strong>${w.high_critical_count}</strong></td>
                <td>${w.avg_dps.toFixed(2)}</td>
              </tr>`
              )
              .join("")}
          </tbody>
        </table>
      </div>
    </div>
  `;

  document.getElementById("expHighCsv").addEventListener("click", () => {
    downloadCsv(
      "high_priority_drains_web.csv",
      ["Drain Code", "Type", "Ward", "Condition", "F", "C", "I", "M", "P", "Total DPS", "Priority"],
      highDrains.map((a) => [
        a.drain_code,
        a.drain_type,
        a.ward_name,
        a.current_condition,
        a.score_f,
        a.score_c,
        a.score_i,
        a.score_m,
        a.score_p,
        a.total_dps,
        a.priority_category,
      ])
    );
    showToast("Downloaded high_priority_drains_web.csv");
  });

  document.getElementById("expWardCsv").addEventListener("click", () => {
    downloadCsv(
      "ward_summaries_web.csv",
      ["Ward #", "Ward Name", "Zone", "Population", "Drains", "Floods", "High/Critical", "Avg DPS"],
      wardRows.map((w) => [
        w.ward_num,
        w.ward_name,
        w.zone_name,
        w.population,
        w.drain_count,
        w.flood_count,
        w.high_critical_count,
        w.avg_dps,
      ])
    );
    showToast("Downloaded ward_summaries_web.csv");
  });

  document.getElementById("printPdfBtn").addEventListener("click", () => window.print());
}

async function bootstrap() {
  document.querySelectorAll(".nav-btn").forEach((btn) => {
    btn.addEventListener("click", () => setView(btn.dataset.view));
  });

  document.getElementById("refreshBtn").addEventListener("click", () => {
    store.recomputeAll();
    renderActiveView();
    showToast("Recalculated DPS across all 6,839 drains.");
  });

  document.getElementById("resetLocalBtn").addEventListener("click", () => {
    store.resetEdits();
    renderActiveView();
    showToast("Cleared local browser edits.");
  });

  const pill = document.getElementById("dataStatusPill");
  const setProgress = (pct, label) => {
    if (pct < 100) {
      pill.textContent = `${label} ${pct}%`;
      pill.className = "status-pill loading";
    } else {
      pill.textContent = `${store.statusNote} (${store.drains.length.toLocaleString()} drains)`;
      pill.className = "status-pill ok";
    }
  };

  try {
    await store.initLocal(setProgress);
    renderActiveView(); // Show the full website immediately!

    // Sync with Aiven Cloud MySQL in the background while showing live % in the top pill
    let fakePct = 65;
    const ticker = setInterval(() => {
      if (fakePct < 88) {
        fakePct += 3;
        setProgress(fakePct, "Syncing Aiven MySQL…");
      }
    }, 400);

    const synced = await store.syncCloud((pct, msg) => {
      clearInterval(ticker);
      setProgress(pct, msg);
    });
    clearInterval(ticker);
    setProgress(100, store.statusNote);
    if (synced) {
      renderActiveView();
      showToast("Synced live data from Aiven Cloud MySQL.");
    }
  } catch (err) {
    document.getElementById("viewContainer").innerHTML = `
      <div class="card">
        <h3>Failed to load datasets</h3>
        <p style="color:var(--muted);margin-top:6px">${esc(err.message)}</p>
      </div>`;
  }
}

bootstrap();
