# FLOODGUARD – Risk Assessment Algorithm Specification

> **Phase**: Phase 1 – Requirements and System Design  
> **Purpose**: Define an explicit, transparent, explainable multi-criteria scoring specification for drainage maintenance prioritisation.

---

## 1. Conceptual & Mathematical Model

FLOODGUARD computes a **Drainage Priority Score ($DPS$)** on a $[0, 100]$ scale for each registered stormwater drain:

$$DPS = w_F \cdot F + w_C \cdot C + w_I \cdot I + w_M \cdot M + w_P \cdot P$$

Where default configurable weights are:
- $w_F = 0.30$ — **Historical Flood Vulnerability ($F$)**
- $w_C = 0.25$ — **Physical Drain Condition ($C$)**
- $w_I = 0.20$ — **Infrastructure Impact & Criticality ($I$)**
- $w_M = 0.15$ — **Maintenance Delay & Backlog ($M$)**
- $w_P = 0.10$ — **Population Exposure ($P$)**

$$\sum w_k = 0.30 + 0.25 + 0.20 + 0.15 + 0.10 = 1.00, \qquad F, C, I, M, P \in [0, 100]$$

> **Important Disclaimer**: $DPS$ is a **relative maintenance prioritisation index** designed for engineering decision support. It is **not** a hydraulic flood probability or rainfall forecast.

---

## 2. Sub-Score Definitions & Normalization ($0\text{–}100$)

### 2.1 Historical Flood Vulnerability ($F$, weight $0.30$)
Measures proximity and concentration of documented historical flood/low-lying locations within a configurable search radius $R_{\max} = 500\text{ m}$ of the drain's centroid/polyline:
- For each flood point $j$ at distance $d_j \le R_{\max}$:
  - Proximity weight: $p_j = 1 - \frac{d_j}{R_{\max}} \in [0, 1]$
  - Severity multiplier $s_j$: `SEVERE = 1.25`, `HIGH = 1.15`, `MODERATE = 1.00`, `UNKNOWN = 1.00` (for undated public KML points), `LOW = 0.75`.
- Raw flood exposure: $E_F = \sum_{d_j \le R_{\max}} p_j \cdot s_j$.
- Saturation normalization (prevents extreme outliers from compressing all other drains):
  $$F = \min\left(100,\; 100 \cdot \frac{E_F}{E_{F,\text{cap}}}\right)$$
  with default cap $E_{F,\text{cap}} = 3.0$ (e.g., 3 nearby flood hotspots at close range yields $F = 100$; 0 hotspots within $500\text{ m}$ yields $F = 0$).

### 2.2 Physical Drain Condition ($C$, weight $0.25$)
Derived from the most recent `COMPLETED` inspection record:
- **Blockage sub-score ($B \in [0,100]$)**: `NONE = 0`, `LOW = 25`, `MODERATE = 55`, `HIGH = 80`, `SEVERE = 100`.
- **Structural damage sub-score ($D \in [0,100]$)**: `NONE = 0`, `MINOR = 20`, `MODERATE = 50`, `MAJOR = 80`, `COLLAPSED = 100`.
- Combined inspected condition score:
  $$C = 0.60 \cdot B + 0.40 \cdot D$$
- **Missing-Data Rule (`UNINSPECTED` Drain)**:
  - When a drain has **no completed inspection**, $C = 50.0$ (neutral mid-point uncertainty baseline) and `is_uninspected = true`.
  - Why $50.0$ instead of $0$ or $100$? Setting $0$ would falsely classify uninspected drains as pristine; setting $100$ would overwhelm confirmed critical drains. A neutral $50.0$ paired with an explicit `UNINSPECTED` flag ensures high-exposure uninspected drains still surface for inspection.

### 2.3 Infrastructure Impact ($I$, weight $0.20$)
Combines drain hierarchy criticality, hydraulic length significance, and ward-level household drainage deficit (from Census 2011 HH-14):
- **Hierarchy criticality ($I_{\text{tier}}$)**: `PRIMARY = 90`, `SECONDARY = 65`, `TERTIARY = 40`.
- **Length factor ($I_{\text{len}}$)**: $\min\left(100,\; 100 \cdot \frac{\text{computed\_length\_m}}{2000.0}\right)$ (capped at 2 km).
- **Ward open/no-drainage deficit ($I_{\text{ward}}$)**: If `ward_num` is linked, $\min(100, \text{open\_drain\_pct} + 2 \cdot \text{no\_drain\_pct})$; if `ward_num` is null, fallback to Bengaluru BBMP urban average (`19.1`, i.e., `13.5% open + 2 * 2.8% no-drainage` observed in `f00519ff` aggregate row).
- Weighted combination:
  $$I = 0.55 \cdot I_{\text{tier}} + 0.25 \cdot I_{\text{len}} + 0.20 \cdot I_{\text{ward}}$$

### 2.4 Maintenance Delay ($M$, weight $0.15$)
Measures elapsed time since `last_maintenance_date` and whether an active overdue work order exists:
- Let $\Delta t$ be days since `last_maintenance_date` (capped at $T_{\max} = 365$ days):
  $$M_{\text{age}} = \min\left(100,\; 100 \cdot \frac{\Delta t}{365.0}\right)$$
- **Missing-Data Rule (No `last_maintenance_date`)**: Assign baseline $M_{\text{age}} = 60.0$ (unknown maintenance history) unless a `COMPLETED` maintenance record exists.
- **Pending Work-Order Modifier**: If a `PENDING` maintenance record exists past its `scheduled_date`, add $+20$ (capped at $100$). If maintenance was completed within the last 30 days and post-condition is `GOOD`, $M$ drops naturally near $0\text{–}8$.

### 2.5 Population Exposure ($P$, weight $0.10$)
Normalizes ward population from Census 2011 (`83390055-...csv`, observed min = `21,171`, max = `95,368`):
- When `ward_num` is linked:
  $$P = \text{clamp}_{[0, 100]}\left(100 \cdot \frac{\text{pop} - 20000}{100000 - 20000}\right)$$
- **Missing-Data Rule (`ward_num` is null)**: Assign BBMP average ward baseline $P = 50.0$ and note `"Ward population estimated at city baseline (ward unmapped)"` in the explanation.

---

## 3. Priority Categories & Configurable Thresholds

| Priority Category | Default $DPS$ Range | Operational Interpretation |
|---|---|---|
| **CRITICAL** | $75.00 \le DPS \le 100.00$ | Immediate inspection / desilting / structural intervention |
| **HIGH** | $55.00 \le DPS < 75.00$ | Schedule priority maintenance in current cycle |
| **MODERATE** | $35.00 \le DPS < 55.00$ | Routine preventive monitoring & scheduled check |
| **LOW** | $0.00 \le DPS < 35.00$ | Low relative urgency; standard annual review |

Thresholds and weights will be stored in a dedicated `RiskConfig` class (loaded from external configuration with validated defaults summing to $1.00$).

---

## 4. Explainability Contract (`RiskBreakdown`)

Every calculated $DPS$ produces a structured `RiskBreakdown` containing:
1. All 5 raw input summaries (e.g., `"2 flood hotspots within 500 m"`, `"Condition: HIGH blockage, MINOR damage"`, `"Type: PRIMARY (1,420 m)"`, `"182 days since maintenance"`, `"Ward 150 population: 58,129"`).
2. All 5 normalized sub-scores ($F, C, I, M, P$) and weighted contributions ($0.30F, 0.25C, \dots$).
3. Data completeness flags (`is_uninspected`, `ward_inferred`, `missing_maintenance_history`).
4. Human-readable `explanation_summary` persisted to `risk_assessments.explanation_summary` and shown in the JavaFX Risk Assessment detail panel.

---

## 5. Worked Illustrative Example (Synthetic Case)

Consider a **Primary Drain** (`SWD-PRI-0012`, length `1,500 m`) in a densely populated ward (`pop = 80,000`, `open_drain = 15%`, `no_drain = 3%`), with 2 flood hotspots (`100 m` and `250 m` away, `UNKNOWN` severity), `HIGH` blockage (`80`), `MODERATE` structural damage (`50`), and `240` days since maintenance:
- $F$: $p_1 = 1 - 100/500 = 0.80$, $p_2 = 1 - 250/500 = 0.50 \Rightarrow E_F = 1.30 \Rightarrow F = 100 \times (1.30 / 3.0) = \mathbf{43.33}$
- $C$: $0.60(80) + 0.40(50) = \mathbf{68.00}$
- $I$: $0.55(90) + 0.25(75) + 0.20(21) = 49.5 + 18.75 + 4.2 = \mathbf{72.45}$
- $M$: $100 \times (240 / 365) = \mathbf{65.75}$
- $P$: $100 \times (80000 - 20000)/80000 = \mathbf{75.00}$
- **Total $DPS$**: $0.30(43.33) + 0.25(68.00) + 0.20(72.45) + 0.15(65.75) + 0.10(75.00) = 13.00 + 17.00 + 14.49 + 9.86 + 7.50 = \mathbf{61.85}$ → **HIGH**.

---

## 6. Sensitivity Analysis Plan & Limitations (Phase 5)

- **Sensitivity Testing (Phase 5)**: Vary each weight by $\pm 0.10$ (renormalizing remaining weights proportionally) across all `6,839` drains and measure rank stability (Spearman rank correlation & Top-50 overlap).
- **Limitations**:
  1. Weights are heuristic MCDM values, not empirically calibrated against hydraulic failure logs.
  2. Linear additive weighting assumes partial compensability (mitigated by flagging `CRITICAL` blockage/damage separately in UI alerts even if $F$ or $P$ is low).
  3. Census population is from 2011; proximity radius ($500\text{ m}$) does not model terrain elevation/slope.

---

## 7. Observed Phase 5 Baseline & Sensitivity Results (`6,839` Drains)

Executed via `RiskBatchRunner` against `floodguard_db` (all drains initially `UNINSPECTED` with unknown maintenance dates):
- **Priority Distribution**: `CRITICAL = 0`, `HIGH = 20`, `MODERATE = 1,949`, `LOW = 4,870`.
  - Top-ranked drains surface severe flood-clustering locations (e.g., `SWD-SEC-0550`, `DPS = 65.78`, `7` flood hotspots within `500 m`; `SWD-PRI-0023`, `DPS = 65.16`, `6` flood hotspots).
  - `CRITICAL` (`>= 75`) remains `0` until field inspections or overdue maintenance confirm physical deterioration, preventing unverified GIS data from falsely inflating critical alerts.
- **Weight Sensitivity (`+/-0.10`, Top-50 Overlap)**:
  - `Flood (F) +0.10`: `90.0%` overlap (`Spearman = 0.9966`) | `Flood (F) -0.10`: `70.0%` overlap (`Spearman = 0.9922`)
  - `Impact (I) +0.10`: `68.0%` overlap (`Spearman = 0.9936`) | `Impact (I) -0.10`: `86.0%` overlap (`Spearman = 0.9914`)
  - `Population (P) +0.10`: `98.0%` overlap (`Spearman = 0.9940`) | `Population (P) -0.10`: `92.0%` overlap (`Spearman = 0.9986`)
  - `Condition (C)` and `Maintenance (M)` (`+/-0.10`): `100.0%` overlap (`Spearman = 1.0000`) while all drains share uniform Day-1 uninspected/unknown baselines.
