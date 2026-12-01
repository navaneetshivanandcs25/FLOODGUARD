# FLOODGUARD – Research Summary, Feasibility Report & References

> **Project**: FLOODGUARD – Urban Flood Risk Assessment and Drainage Maintenance Prioritisation System  
> **Phase**: Phase 0 – Project Audit and Research  
> **Scope Note**: Academic OOP Java decision-support prototype (not an operational BBMP engineering system).

---

## 1. Initial Problem Definition

Urban flooding in cities such as Bengaluru stems from interacting physical, operational, and developmental factors:
- Blocked or silted stormwater drains (*rajakaluves* and roadside tertiary drains).
- Insufficient drainage hydraulic capacity relative to intense rainfall bursts.
- Deferred or reactive drainage maintenance and inspection gaps.
- Encroachment and increased impervious surface runoff due to rapid urbanization.

Because municipal engineering teams operate under constrained budgets and staffing, inspecting and desilting every drain simultaneously is infeasible. FLOODGUARD addresses the **maintenance prioritisation problem**:

> *Which drainage segments should be inspected and maintained first, based on historical flood vulnerability, physical drain condition, infrastructure criticality, maintenance delay, and surrounding population exposure?*

### Scope & Explicit Exclusions
FLOODGUARD **is**:
- A local desktop decision-support system for maintaining a drainage registry, flood incident registry, inspection records, maintenance logs, explainable risk/priority scores, and analytical reports.

FLOODGUARD **is NOT**:
- A real-time hydrodynamic flood prediction or 2D inundation model.
- A meteorological rainfall forecasting system.
- A live emergency dispatch platform.
- A replacement for official municipal GIS/ERP systems.

---

## 2. UN Sustainable Development Goals (SDG) Alignment

| SDG | Connection to FLOODGUARD |
|---|---|
| **SDG 6 – Clean Water and Sanitation** | Tracks stormwater drainage condition, blockage, and Census household wastewater outlet coverage (closed, open, or no drainage), supporting cleaner urban drainage and reduced sewage–stormwater contamination. |
| **SDG 11 – Sustainable Cities and Communities** | Target 11.5 focuses on reducing adverse impacts of water-related disasters; FLOODGUARD prioritizes preventive maintenance of urban drainage infrastructure to lower localized waterlogging disruption. |
| **SDG 13 – Climate Action** | Target 13.1 emphasizes resilience and adaptive capacity to climate-related hazards; structured inspection histories and transparent priority scoring support proactive adaptation to intense urban rainfall events. |

---

## 3. Research Summary: Indicators for Drainage Maintenance Prioritisation

In urban stormwater asset management and Multi-Criteria Decision Making (MCDM) literature (e.g., weighted linear combination / AHP-style prioritisation indices commonly used for municipal sewer and stormwater rehabilitation), drainage maintenance priority is typically modeled across five core dimensions:

1. **Historical Flood / Hazard Exposure ($F$)**: Spatial recurrence or proximity of documented waterlogging / low-lying spots around a drainage segment.
2. **Physical Condition & Blockage ($C$)**: Observed structural deterioration, silt accumulation, solid waste obstruction, or wall damage from field inspections.
3. **Infrastructure Criticality / Impact ($I$)**: Hierarchical role of the conduit (Primary > Secondary > Tertiary trunk/feeder capacity), segment length, and local drainage network coverage (e.g., households connected to open or no drainage).
4. **Maintenance Backlog / Delay ($M$)**: Elapsed time since last preventive cleaning/repair and unresolved pending work orders.
5. **Socio-Demographic Exposure ($P$)**: Surrounding ward population exposed to service disruption or floodwater inundation.

### Initial Proposed Scoring Model (Conceptual Baseline)

$$DPS = 0.30\,F + 0.25\,C + 0.20\,I + 0.15\,M + 0.10\,P$$

Where each normalized component $F, C, I, M, P \in [0, 100]$ and $DPS$ is the **Drainage Priority Score** ($0\text{–}100$).

### Important Methodological Caveats (To Be Refined in Phase 1 & Phase 5)
- The weights $(0.30, 0.25, 0.20, 0.15, 0.10)$ are **initial proposed heuristic weights**, not empirically calibrated hydraulic constants.
- Because real BBMP drain condition and maintenance dates are missing from public datasets, Phase 5 will define explicit default/missing-data rules (e.g., distinguishing uninspected drains from confirmed poor drains) and include sensitivity analysis across weight perturbations.
- $DPS$ represents **relative maintenance priority**, never a probability or guarantee of flooding.

---

## 4. Existing Solutions & Academic Context

- **Municipal GIS portals (e.g., KGIS / OpenCity Bengaluru)**: Publish static spatial layers of stormwater drains and flood-prone points, but do not provide an integrated inspection workflow, maintenance lifecycle tracking, or explainable priority ranking.
- **Enterprise Asset Management / Hydrodynamic tools (e.g., SWMM, commercial EAM)**: Require specialized hydraulic calibration (invert levels, pipe diameters, rainfall hyetographs) unavailable in the public KML/CSV datasets.
- **FLOODGUARD's Niche**: Bridges the gap between open civic spatial/census data and day-to-day engineering inspection/maintenance prioritisation using clean Object-Oriented Java, JavaFX, and MySQL.

---

## 5. Technical Feasibility Report

### Environment Audit (Observed on 2026-11-29)
| Tool / Requirement | Current Status | Notes & Required Action Before Phase 2 |
|---|---|---|
| **Java SDK** | Installed (`jdk-27`, `java version "27"`) | Verify JavaFX & `maven-compiler-plugin` target compatibility (e.g., Java 21/25 bytecode target on JDK 27). |
| **Git** | Installed (`2.52.0.windows.1`) | Initialize repository (`git init`) and configure `.gitignore` before committing code. |
| **Python** | Installed (`3.14.4`) | Useful for reproducible dataset inspection/verification scripts. |
| **Apache Maven (`mvn`)** | **Not installed / not on PATH** | Install Maven or bundle Maven Wrapper (`mvnw`) before Phase 2. |
| **MySQL Server (`mysql`/`mysqld`)** | **Not installed / no service running** | Install MySQL Community Server locally and verify JDBC connectivity before Phase 2. |

### Dataset Feasibility
- All 12 files in `data/raw/` were inspected directly.
- Public spatial data (6,839 stormwater drains + 399 flood/low-lying point records across 3 KMLs) and Census 2011 ward/household datasets (198 BBMP wards + HH-14 drainage outlet metrics) are readable and structurally consistent (WGS84 `lon,lat`).
- **Missing Operational Data**: Inspection conditions, blockage severity, and maintenance histories are absent from public datasets and will be entered manually via the GUI or clearly labeled `SYNTHETIC_DEMO` for testing.
- **Missing Expected File**: No BBMP Stormwater Drains Master Plan PDF is currently in `data/raw/`.

### Overall Feasibility Verdict
**Feasible**, subject to installing **MySQL** and **Maven** prior to Phase 2 and using streaming XML parsing (`XMLStreamReader`) + spatial proximity linking for the 27.5 MB drain KML.

---

## 6. Reference Datasets & Attribution

The raw datasets currently present in `data/raw/` originate from public Bengaluru civic/GIS portals (OpenCity Bengaluru / KSRSAC KGIS / BBMP layers) and Census of India 2011 tables:
1. Bengaluru Stormwater Drain KML layers (Primary, Secondary, Tertiary, Merged — KSRSAC / OpenCity metadata paths observed in KML `path` tags).
2. BBMP / Bengaluru Flood-Prone & Low-Lying Locations KML layers (`flood_vulnerable_locations`, `flood_prone_locations`, `lowlying_locations`).
3. Census of India 2011 – Bengaluru Ward-wise Population (198 BBMP wards) and Table HH-14 (Houselisting & Housing Census Amenities & Assets, Bangalore District Code `572` and Bangalore Rural District Code `583`).

*(Exact source URLs and license attributions will be recorded alongside raw file metadata as confirmed with the user.)*
