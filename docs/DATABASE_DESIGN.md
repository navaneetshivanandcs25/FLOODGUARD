# FLOODGUARD – Database Design & ER Specification

> **Phase**: Phase 1 – Requirements and System Design  
> **Target RDBMS**: MySQL 8.x (InnoDB, `utf8mb4_unicode_ci`)  
> **Connectivity**: JDBC (`PreparedStatement`, explicit transactions, externalized credentials)

---

## 1. Entity-Relationship (ER) Diagram

```mermaid
erDiagram
    WARDS ||--o{ DRAINAGE_LOCATIONS : "contains (nullable)"
    WARDS ||--o{ FLOOD_INCIDENTS : "occurs in (nullable)"
    DRAINAGE_LOCATIONS ||--o{ FLOOD_INCIDENTS : "nearest spatial link (nullable)"
    DRAINAGE_LOCATIONS ||--o{ INSPECTIONS : "undergoes (1:N)"
    DRAINAGE_LOCATIONS ||--o{ MAINTENANCE_RECORDS : "receives (1:N)"
    DRAINAGE_LOCATIONS ||--o{ RISK_ASSESSMENTS : "evaluated by (1:N)"

    WARDS {
        INT ward_num PK
        VARCHAR ward_name
        VARCHAR zone_name
        INT population
        DECIMAL closed_drain_pct
        DECIMAL open_drain_pct
        DECIMAL no_drain_pct
        VARCHAR assembly_constituency
        VARCHAR data_source
    }

    DRAINAGE_LOCATIONS {
        BIGINT drain_id PK
        VARCHAR drain_code UK
        INT external_object_id
        VARCHAR drain_type
        INT ward_num FK
        DOUBLE centroid_lat
        DOUBLE centroid_lon
        DOUBLE computed_length_m
        DOUBLE raw_length_val
        VARCHAR current_condition
        DATE last_inspection_date
        DATE last_maintenance_date
        TEXT geometry_summary
        TEXT description
        VARCHAR data_source
        TIMESTAMP created_at
        TIMESTAMP updated_at
    }

    FLOOD_INCIDENTS {
        BIGINT incident_id PK
        INT external_id
        VARCHAR location_name
        INT ward_num FK
        VARCHAR zone_name
        DOUBLE latitude
        DOUBLE longitude
        VARCHAR severity_level
        VARCHAR incident_category
        BIGINT linked_drain_id FK
        DOUBLE link_distance_m
        DATE incident_date
        VARCHAR source_file
        VARCHAR data_source
        TEXT notes
        TIMESTAMP created_at
    }

    INSPECTIONS {
        BIGINT inspection_id PK
        BIGINT drain_id FK
        VARCHAR inspector_name
        DATE inspection_date
        VARCHAR blockage_severity
        VARCHAR damage_severity
        VARCHAR overall_condition
        VARCHAR status
        TEXT remarks
        VARCHAR data_source
        TIMESTAMP created_at
    }

    MAINTENANCE_RECORDS {
        BIGINT maintenance_id PK
        BIGINT drain_id FK
        VARCHAR work_type
        VARCHAR status
        DATE scheduled_date
        DATE completed_date
        VARCHAR pre_condition
        VARCHAR post_condition
        DECIMAL cost_estimate
        VARCHAR assigned_team
        TEXT remarks
        VARCHAR data_source
        TIMESTAMP created_at
    }

    RISK_ASSESSMENTS {
        BIGINT assessment_id PK
        BIGINT drain_id FK
        DOUBLE flood_score_f
        DOUBLE condition_score_c
        DOUBLE impact_score_i
        DOUBLE maintenance_delay_m
        DOUBLE population_score_p
        DOUBLE total_dps
        VARCHAR priority_category
        BOOLEAN is_uninspected
        TEXT explanation_summary
        TIMESTAMP assessed_at
    }

    IMPORT_LOGS {
        BIGINT import_id PK
        VARCHAR source_file
        VARCHAR dataset_type
        INT total_read
        INT imported_count
        INT duplicate_count
        INT invalid_count
        VARCHAR status
        TEXT summary_notes
        TIMESTAMP imported_at
    }
```

---

## 2. Relational Table Specifications

### 2.1 `wards`
Stores the 198 BBMP wards from Census 2011 (`83390055-d933-420f-82b7-608e139336c2.csv`) enriched with BBMP ward-level household wastewater drainage outlet percentages from Census HH-14 (`f00519ff-7932-4c94-ba8f-654978f1a03a.csv`).

| Column | MySQL Type | Constraints | Notes |
|---|---|---|---|
| `ward_num` | `INT` | `PRIMARY KEY` | BBMP Ward Number (`1`–`198`) |
| `ward_name` | `VARCHAR(100)` | `NOT NULL` | Max observed: 26 chars |
| `zone_name` | `VARCHAR(60)` | `NULL` | Populated from flood KML / zone mapping where available |
| `population` | `INT` | `NOT NULL, CHECK (population >= 0)` | Total ward population (Census 2011) |
| `male_population` | `INT` | `NULL` | Census demographic field |
| `female_population` | `INT` | `NULL` | Census demographic field |
| `closed_drain_pct` | `DECIMAL(5,2)` | `NULL` | % households connected to closed drainage |
| `open_drain_pct` | `DECIMAL(5,2)` | `NULL` | % households connected to open drainage |
| `no_drain_pct` | `DECIMAL(5,2)` | `NULL` | % households with no drainage outlet |
| `assembly_constituency` | `VARCHAR(100)` | `NULL` | e.g., `150-YELAHANKA` |
| `data_source` | `VARCHAR(30)` | `NOT NULL DEFAULT 'PUBLIC_DATASET'` | Provenance tag |

### 2.2 `drainage_locations`
Stores imported public stormwater drains (6,839 segments) and manually registered drains.

| Column | MySQL Type | Constraints | Notes |
|---|---|---|---|
| `drain_id` | `BIGINT` | `PRIMARY KEY AUTO_INCREMENT` | Internal surrogate key |
| `drain_code` | `VARCHAR(40)` | `NOT NULL UNIQUE` | Deterministic ID e.g. `SWD-PRI-0001`, `SWD-MAN-0001` |
| `external_object_id` | `INT` | `NULL` | Original KML `OBJECTID` (unique only per layer) |
| `drain_type` | `ENUM('PRIMARY','SECONDARY','TERTIARY')` | `NOT NULL` | Stormwater hierarchy |
| `ward_num` | `INT` | `NULL, FK -> wards(ward_num) ON DELETE SET NULL` | Nullable (raw drain KML has no ward field) |
| `location_name` | `VARCHAR(150)` | `NOT NULL` | Generated label for unnamed KML drains or manual location |
| `centroid_lat` | `DOUBLE` | `NOT NULL` | WGS84 centroid latitude |
| `centroid_lon` | `DOUBLE` | `NOT NULL` | WGS84 centroid longitude |
| `computed_length_m` | `DOUBLE` | `NOT NULL, CHECK (computed_length_m >= 0)` | Haversine length computed from coordinates |
| `raw_length_val` | `DOUBLE` | `NULL` | Original raw KML `SHAPE_Leng` / `Length` preserved for audit |
| `geometry_type` | `VARCHAR(30)` | `NOT NULL DEFAULT 'LineString'` | `LineString`, `MultiGeometry`, `LinearRing`, `ManualPoint` |
| `geometry_summary` | `TEXT` | `NULL` | Start/end/bounding coordinates or simplified polyline WKT |
| `current_condition` | `ENUM('GOOD','FAIR','POOR','CRITICAL','UNINSPECTED')` | `NOT NULL DEFAULT 'UNINSPECTED'` | Derived from latest inspection |
| `last_inspection_date` | `DATE` | `NULL` | Updated transactionally by `InspectionService` |
| `last_maintenance_date` | `DATE` | `NULL` | Updated transactionally by `MaintenanceService` |
| `description` | `TEXT` | `NULL` | Engineering notes / KML layer metadata |
| `data_source` | `ENUM('PUBLIC_DATASET','MANUAL_ENTRY','SYNTHETIC_DEMO')` | `NOT NULL` | Strict provenance label |
| `created_at` | `TIMESTAMP` | `DEFAULT CURRENT_TIMESTAMP` | |
| `updated_at` | `TIMESTAMP` | `DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | |

### 2.3 `flood_incidents`
Stores historical flood-prone and low-lying locations from the 3 KMLs (~398 deduplicated points) plus manually entered incidents.

| Column | MySQL Type | Constraints | Notes |
|---|---|---|---|
| `incident_id` | `BIGINT` | `PRIMARY KEY AUTO_INCREMENT` | |
| `external_id` | `INT` | `NULL` | `KGISFVLID` or `OBJECTID` from KML |
| `location_name` | `VARCHAR(150)` | `NOT NULL` | Max observed: 75 chars |
| `ward_num` | `INT` | `NULL, FK -> wards(ward_num) ON DELETE SET NULL` | Present for `FLOOD PRONE LOCATIONS MAP.kml` |
| `zone_name` | `VARCHAR(60)` | `NULL` | BBMP Zone where known |
| `latitude` | `DOUBLE` | `NOT NULL` | WGS84 latitude |
| `longitude` | `DOUBLE` | `NOT NULL` | WGS84 longitude |
| `severity_level` | `ENUM('LOW','MODERATE','HIGH','SEVERE','UNKNOWN')` | `NOT NULL DEFAULT 'UNKNOWN'` | Public KMLs lack severity (`UNKNOWN` until verified) |
| `incident_category` | `ENUM('ROAD_FLOOD','LOW_LYING','RESIDENTIAL','LAKE_OVERFLOW','GENERAL')` | `NOT NULL DEFAULT 'GENERAL'` | Supports OOP subtype mapping |
| `linked_drain_id` | `BIGINT` | `NULL, FK -> drainage_locations(drain_id) ON DELETE SET NULL` | Nullable: not every flood point maps to a drain |
| `link_distance_m` | `DOUBLE` | `NULL` | Spatial distance if proximity-linked |
| `incident_date` | `DATE` | `NULL` | Optional for manual records; NULL for undated KML points |
| `source_file` | `VARCHAR(120)` | `NULL` | Source KML filename or `'GUI_ENTRY'` |
| `data_source` | `ENUM('PUBLIC_DATASET','MANUAL_ENTRY','SYNTHETIC_DEMO')` | `NOT NULL` | Provenance label |
| `notes` | `TEXT` | `NULL` | |
| `created_at` | `TIMESTAMP` | `DEFAULT CURRENT_TIMESTAMP` | |

### 2.4 `inspections`
One-to-many inspection history for each drainage location.

| Column | MySQL Type | Constraints | Notes |
|---|---|---|---|
| `inspection_id` | `BIGINT` | `PRIMARY KEY AUTO_INCREMENT` | |
| `drain_id` | `BIGINT` | `NOT NULL, FK -> drainage_locations(drain_id) ON DELETE CASCADE` | |
| `inspector_name` | `VARCHAR(100)` | `NOT NULL` | |
| `inspection_date` | `DATE` | `NOT NULL` | |
| `blockage_severity` | `ENUM('NONE','LOW','MODERATE','HIGH','SEVERE')` | `NOT NULL` | |
| `damage_severity` | `ENUM('NONE','MINOR','MODERATE','MAJOR','COLLAPSED')` | `NOT NULL` | |
| `overall_condition` | `ENUM('GOOD','FAIR','POOR','CRITICAL')` | `NOT NULL` | Synced to `drainage_locations` |
| `status` | `ENUM('SCHEDULED','COMPLETED','CANCELLED')` | `NOT NULL DEFAULT 'COMPLETED'` | Supports scheduled & completed inspections |
| `remarks` | `TEXT` | `NULL` | |
| `data_source` | `ENUM('MANUAL_ENTRY','SYNTHETIC_DEMO')` | `NOT NULL DEFAULT 'MANUAL_ENTRY'` | Public datasets have no inspections |
| `created_at` | `TIMESTAMP` | `DEFAULT CURRENT_TIMESTAMP` | |

### 2.5 `maintenance_records`
One-to-many maintenance work orders and pre/post-maintenance condition tracking.

| Column | MySQL Type | Constraints | Notes |
|---|---|---|---|
| `maintenance_id` | `BIGINT` | `PRIMARY KEY AUTO_INCREMENT` | |
| `drain_id` | `BIGINT` | `NOT NULL, FK -> drainage_locations(drain_id) ON DELETE CASCADE` | |
| `work_type` | `ENUM('DESILTING','DEBRIS_CLEARANCE','STRUCTURAL_REPAIR','REHABILITATION','INSPECTION_FOLLOWUP')` | `NOT NULL` | |
| `status` | `ENUM('PENDING','IN_PROGRESS','COMPLETED','CANCELLED')` | `NOT NULL DEFAULT 'PENDING'` | |
| `scheduled_date` | `DATE` | `NOT NULL` | |
| `completed_date` | `DATE` | `NULL` | Required when `status = 'COMPLETED'` |
| `pre_condition` | `ENUM('GOOD','FAIR','POOR','CRITICAL','UNINSPECTED')` | `NOT NULL` | Captured at creation |
| `post_condition` | `ENUM('GOOD','FAIR','POOR','CRITICAL','UNINSPECTED')` | `NULL` | Captured after completion / post-inspection |
| `cost_estimate` | `DECIMAL(12,2)` | `NULL, CHECK (cost_estimate >= 0)` | Optional INR estimate |
| `assigned_team` | `VARCHAR(100)` | `NULL` | |
| `remarks` | `TEXT` | `NULL` | |
| `data_source` | `ENUM('MANUAL_ENTRY','SYNTHETIC_DEMO')` | `NOT NULL DEFAULT 'MANUAL_ENTRY'` | |
| `created_at` | `TIMESTAMP` | `DEFAULT CURRENT_TIMESTAMP` | |

### 2.6 `risk_assessments`
Stores computed $DPS$ snapshots and explainability breakdown per drain.

| Column | MySQL Type | Constraints | Notes |
|---|---|---|---|
| `assessment_id` | `BIGINT` | `PRIMARY KEY AUTO_INCREMENT` | |
| `drain_id` | `BIGINT` | `NOT NULL, FK -> drainage_locations(drain_id) ON DELETE CASCADE` | |
| `flood_score_f` | `DOUBLE` | `NOT NULL` | Normalized $0\text{–}100$ |
| `condition_score_c` | `DOUBLE` | `NOT NULL` | Normalized $0\text{–}100$ |
| `impact_score_i` | `DOUBLE` | `NOT NULL` | Normalized $0\text{–}100$ |
| `maintenance_delay_m` | `DOUBLE` | `NOT NULL` | Normalized $0\text{–}100$ |
| `population_score_p` | `DOUBLE` | `NOT NULL` | Normalized $0\text{–}100$ |
| `total_dps` | `DOUBLE` | `NOT NULL` | Weighted score $0\text{–}100$ |
| `priority_category` | `ENUM('CRITICAL','HIGH','MODERATE','LOW')` | `NOT NULL` | Derived from thresholds |
| `is_uninspected` | `BOOLEAN` | `NOT NULL DEFAULT TRUE` | Flags uncertainty when no inspection exists |
| `explanation_summary` | `TEXT` | `NOT NULL` | Human-readable rationale string |
| `assessed_at` | `TIMESTAMP` | `DEFAULT CURRENT_TIMESTAMP` | |

### 2.7 `import_logs`
Audit trail for dataset imports and validation statistics.

| Column | MySQL Type | Constraints | Notes |
|---|---|---|---|
| `import_id` | `BIGINT` | `PRIMARY KEY AUTO_INCREMENT` | |
| `source_file` | `VARCHAR(160)` | `NOT NULL` | Filename from `data/raw/` or `data/processed/` |
| `dataset_type` | `VARCHAR(50)` | `NOT NULL` | `WARD_CENSUS`, `DRAIN_KML`, `FLOOD_KML` |
| `total_read` | `INT` | `NOT NULL` | |
| `imported_count` | `INT` | `NOT NULL` | |
| `duplicate_count` | `INT` | `NOT NULL` | |
| `invalid_count` | `INT` | `NOT NULL` | |
| `status` | `ENUM('SUCCESS','PARTIAL','FAILED')` | `NOT NULL` | |
| `summary_notes` | `TEXT` | `NULL` | |
| `imported_at` | `TIMESTAMP` | `DEFAULT CURRENT_TIMESTAMP` | |

---

## 3. Planned Indexes & Referential Integrity Policies

- **Performance Indexes**:
  - `idx_drain_type_condition` on `drainage_locations(drain_type, current_condition)`
  - `idx_drain_coords` on `drainage_locations(centroid_lat, centroid_lon)`
  - `idx_flood_coords` on `flood_incidents(latitude, longitude)`
  - `idx_flood_ward` on `flood_incidents(ward_num)`
  - `idx_insp_drain_date` on `inspections(drain_id, inspection_date DESC)`
  - `idx_maint_drain_status` on `maintenance_records(drain_id, status)`
  - `idx_risk_dps` on `risk_assessments(total_dps DESC, assessed_at DESC)`
- **Latest Risk View**: A SQL view `v_latest_drain_risk` (or indexed query on max `assessment_id` per `drain_id`) will power Dashboard & Priority Ranking queries cleanly without stale duplicates.
