# FLOODGUARD – Software Requirements Specification (SRS)

> **Project**: FLOODGUARD – Urban Flood Risk Assessment and Drainage Maintenance Prioritisation System  
> **Phase**: Phase 1 – Requirements and System Design  
> **Document Type**: Academic OOP Engineering Decision-Support Prototype Specification

---

## 1. Purpose & Scope

### 1.1 Purpose
This Software Requirements Specification (SRS) defines the functional requirements, non-functional requirements, user roles, use cases, and operational workflows for **FLOODGUARD**, a local desktop Java/JavaFX decision-support system backed by MySQL.

### 1.2 Scope Boundaries
- **In Scope**: Managing stormwater drainage assets, importing public Bengaluru KML/CSV datasets, logging flood incidents, scheduling and recording drain inspections, tracking maintenance work orders, computing explainable Drainage Priority Scores ($DPS$), and exporting CSV/PDF reports.
- **Out of Scope**: Real-time hydrodynamic simulation, rainfall forecasting, live IoT sensor feeds, emergency dispatch, cloud hosting, Spring Boot, or replacing official BBMP systems.

---

## 2. Actors & User Roles

| Actor | Role Description | Primary Responsibilities |
|---|---|---|
| **Municipal Engineer** | Primary decision-maker | Reviews dashboard KPIs, examines high-priority $DPS$ rankings, analyzes score breakdowns, schedules maintenance, exports reports. |
| **Field Inspector** | Drainage survey & condition staff | Records inspection dates, blockage severity, structural damage, and post-maintenance verification inspections. |
| **Data / System Operator** | Registry & dataset administrator | Imports public KML/CSV datasets, resolves/reviews validation logs, manages drainage/flood records, configures risk thresholds. |

*(Note: FLOODGUARD is a single-workstation desktop application; role context can be represented via an actor/operator profile or user attribution field on inspection/maintenance/import logs rather than complex enterprise SSO.)*

---

## 3. Functional Requirements

### Module 1: Dashboard
- **FR-01**: Display KPI summary cards: total registered drains, total flood-prone locations, drains requiring inspection (uninspected or overdue), and Critical/High-priority drains.
- **FR-02**: Display a risk distribution chart (counts by `CRITICAL`, `HIGH`, `MODERATE`, `LOW` and `UNASSESSED`).
- **FR-03**: Display recent inspections and maintenance status summary counts (`PENDING`, `IN_PROGRESS`, `COMPLETED`).
- **FR-04**: Support refreshing dashboard statistics dynamically from MySQL without freezing the UI.

### Module 2: Drainage Registry
- **FR-05**: Create, view, update, and delete drainage records (`drain_code`, `drain_type`, coordinates, computed length, ward, condition, notes, `data_source`).
- **FR-06**: Search drains by `drain_code`, ward name/number, or description keywords.
- **FR-07**: Filter drains by `DrainType` (`PRIMARY`, `SECONDARY`, `TERTIARY`), `DrainCondition`, and `DataSourceType`.
- **FR-08**: Display current recorded condition, last inspection date, last maintenance date, and provenance badge (`PUBLIC_DATASET`, `MANUAL_ENTRY`, `SYNTHETIC_DEMO`).
- **FR-09**: Prevent deletion (or require explicit confirmation/cascade guard) when dependent inspections or maintenance records exist, preserving referential integrity.

### Module 3: Flood Incident Registry
- **FR-10**: View all imported and manually recorded flood/low-lying locations with coordinates, zone, ward, severity, and `data_source`.
- **FR-11**: Search flood incidents by location name or ward and filter by severity, BBMP zone, or source file.
- **FR-12**: Manually record new flood incidents with input validation on coordinates (Bengaluru bounds / valid WGS84 range) and required fields.
- **FR-13**: Associate a flood incident with a nearby drain via spatial proximity calculation (storing `linked_drain_id` and `link_distance_m`), while explicitly allowing unlinked incidents when no drain lies within threshold distance.

### Module 4: Inspection Management
- **FR-14**: Schedule upcoming inspections and record completed field inspections for any registered drain.
- **FR-15**: Capture `blockage_severity` (`NONE`, `LOW`, `MODERATE`, `HIGH`, `SEVERE`), `damage_severity` (`NONE`, `MINOR`, `MODERATE`, `MAJOR`, `COLLAPSED`), `overall_condition`, inspector name, date, and remarks.
- **FR-16**: Automatically update the parent drain's `current_condition` and `last_inspection_date` upon saving a completed inspection within a database transaction.
- **FR-17**: Display full chronological inspection history per drain.

### Module 5: Risk Assessment Engine
- **FR-18**: Compute normalized $[0, 100]$ component scores ($F, C, I, M, P$) and weighted $DPS = 0.30F + 0.25C + 0.20I + 0.15M + 0.10P$ for individual drains or batch-wide across all drains.
- **FR-19**: Assign priority categories (`CRITICAL`, `HIGH`, `MODERATE`, `LOW`) using configurable threshold settings.
- **FR-20**: Persist computed assessments in `risk_assessments` and rank drains in descending $DPS$ order.
- **FR-21**: Display an explainable score breakdown for any selected drain showing each component's raw inputs, normalized score, weight, weighted contribution, missing-data flags, and human-readable rationale.
- **FR-22**: Explicitly display a disclaimer that $DPS$ is a relative maintenance prioritisation index, not a flood forecast.

### Module 6: Maintenance Management
- **FR-23**: Create maintenance work orders (`DESILTING`, `STRUCTURAL_REPAIR`, `DEBRIS_CLEARANCE`, `REHABILITATION`, `INSPECTION_FOLLOWUP`) linked to a drain.
- **FR-24**: Update maintenance status (`PENDING`, `IN_PROGRESS`, `COMPLETED`, `CANCELLED`), scheduled/completed dates, estimated cost, and remarks.
- **FR-25**: When maintenance is marked `COMPLETED`, update the drain's `last_maintenance_date` and support recording/comparing pre-maintenance and post-maintenance inspection conditions.

### Module 7: Analytics, Reports & Data Import
- **FR-26**: Import raw KML and CSV datasets from `data/raw/` into normalized staging outputs and MySQL using streaming parsing, duplicate detection, validation quarantine, and `import_logs` recording.
- **FR-27**: Generate analytical views and summaries: high-priority drainage lists, ward-wise risk/flood summaries, maintenance history reports, and inspection logs.
- **FR-28**: Export generated reports to **CSV** and **PDF** files in `reports/` (or user-selected path).

---

## 4. Non-Functional Requirements

| ID | Category | Requirement |
|---|---|---|
| **NFR-01** | Performance | Batch KML import of 6,839 drains and batch $DPS$ scoring must run on background threads (`javafx.concurrent.Task`) without blocking the JavaFX Application Thread, completing within reasonable local execution time (< 30 s on standard hardware). |
| **NFR-02** | Security & Privacy | Database credentials must reside in an external local properties file or environment variables (`db.properties`, git-ignored), never hardcoded in source code. |
| **NFR-03** | SQL Safety | All JDBC queries must use `PreparedStatement` with parameterized inputs to prevent SQL injection. |
| **NFR-04** | Data Integrity | Primary keys, foreign keys, `CHECK`/enum constraints, and transactions must prevent orphaned records or partial updates during inspection/maintenance saves. |
| **NFR-05** | Input Validation | Both GUI forms and service/model `validate()` methods must reject invalid coordinates, negative lengths/costs, empty required names, and future completion dates with clear user messages. |
| **NFR-06** | Reliability & Error Handling | Database outages, malformed KML/CSV files, and IO errors must raise custom domain exceptions and surface actionable alerts rather than crashing or swallowing stack traces. |
| **NFR-07** | Provenance Honesty | Every record must track `data_source` (`PUBLIC_DATASET`, `MANUAL_ENTRY`, `SYNTHETIC_DEMO`) and display it clearly in UI and exports. |
| **NFR-08** | Usability | Clean, consistent engineering desktop theme with sidebar navigation, sortable/filterable tables, status color badges, and confirmation dialogs for destructive actions. |
| **NFR-09** | Maintainability | Strict 4-layer separation of concerns (`controller` → `service` → `model` → `dao`), avoiding monolithic classes. |
| **NFR-10** | Portability | Built with Maven and standard JavaFX/JDBC libraries; runs locally on Windows/Linux/macOS with Java and MySQL. |

---

## 5. Use-Case Diagram & Key Use Cases

```mermaid
flowchart LR
    OP["Data / System Operator"]
    FI["Field Inspector"]
    ME["Municipal Engineer"]

    UC1(["UC-01: Import Public KML/CSV Datasets"])
    UC2(["UC-02: Manage Drainage Registry (CRUD)"])
    UC3(["UC-03: Manage Flood Incidents & Spatial Links"])
    UC4(["UC-04: Schedule & Record Drain Inspection"])
    UC5(["UC-05: Run Risk Assessment & View Breakdown"])
    UC6(["UC-06: Create & Complete Maintenance Work Order"])
    UC7(["UC-07: View Dashboard KPIs & Charts"])
    UC8(["UC-08: Generate & Export CSV/PDF Reports"])

    OP --> UC1
    OP --> UC2
    OP --> UC3
    FI --> UC4
    FI --> UC6
    ME --> UC5
    ME --> UC6
    ME --> UC7
    ME --> UC8
```

### Summary of Core Use Cases
- **UC-01 (Import Public Datasets)**: Operator selects `data/raw/` files → background `Task` parses KML/CSV via StAX/CSV reader → validates geometry/fields → writes cleaned CSVs to `data/processed/` → inserts into MySQL with duplicate detection → records `import_logs`.
- **UC-04 (Record Inspection)**: Inspector selects drain → enters blockage/damage ratings & condition → system validates → transactionally inserts `inspections` row, updates `drainage_locations.current_condition` & `last_inspection_date`, and triggers updated $DPS$ calculation.
- **UC-05 (Run Risk Assessment)**: Engineer triggers single-drain or batch recalculation → `RiskAssessmentEngine` computes $F, C, I, M, P$ and $DPS$ → saves `risk_assessments` → UI displays ranked list and component breakdown explanation.
- **UC-06 (Maintenance Lifecycle)**: Engineer creates `PENDING` work order → Inspector/team completes work and records post-maintenance inspection → system compares `pre_condition` vs `post_condition` and updates `last_maintenance_date`.

---

## 6. Activity Diagram: Inspection to Maintenance Prioritisation Workflow

```mermaid
flowchart TD
    A(["Start: Select Drain or Run Batch"]) --> B{"Has Inspection Record?"}
    B -- "No" --> C["Assign Neutral Condition Baseline (C = 50, UNINSPECTED)"]
    B -- "Yes" --> D["Compute Condition Score C from Blockage & Damage"]
    C --> E["Compute Flood Exposure F, Impact I, Delay M, Population P"]
    D --> E
    E --> F["Calculate DPS = 0.30F + 0.25C + 0.20I + 0.15M + 0.10P"]
    F --> G["Classify Priority: CRITICAL / HIGH / MODERATE / LOW"]
    G --> H["Persist RiskAssessment & Rank Drains"]
    H --> I{"Priority >= HIGH?"}
    I -- "Yes" --> J["Flag on Dashboard & Schedule Inspection / Maintenance"]
    I -- "No" --> K["Monitor in Periodic Registry"]
    J --> L["Record Maintenance Completion & Post-Inspection"]
    L --> M["Recompute DPS & Compare Pre/Post Condition"]
    K --> N(["End"])
    M --> N
```
