# FLOODGUARD – Urban Flood Risk Assessment and Drainage Maintenance Prioritisation System

> **Academic OOP Java Project** | Desktop Decision-Support Prototype (Java + JavaFX + JDBC + MySQL)

---

## 1. Project Description

**FLOODGUARD** is a local desktop decision-support application designed to help municipal engineering teams prioritize stormwater drainage inspection and maintenance in urban areas such as Bengaluru. Rather than merely listing flood-prone locations, it integrates drainage infrastructure inventories, historical flood-location data, field inspections, maintenance logs, and an explainable multi-criteria **Drainage Priority Score (DPS)** to identify which drains require attention first.

> **Disclaimer**: FLOODGUARD is an academic Object-Oriented Programming (OOP) decision-support prototype. It is **not** an operational BBMP system, nor is it a real-time flood prediction or rainfall forecasting platform.

---

## 2. Problem Statement

Urban flooding in Bengaluru is driven by blocked stormwater drains, insufficient drainage capacity, deferred maintenance, and rapid urban runoff. Municipal authorities cannot inspect or desilt every drain simultaneously due to limited resources. FLOODGUARD addresses the core operational question:

> *Which drainage locations should be inspected and maintained first, considering their historical flood vulnerability, physical condition, infrastructure criticality, maintenance delay, and surrounding population exposure?*

---

## 3. Objectives

1. Maintain a structured registry of stormwater drainage infrastructure (Primary, Secondary, Tertiary).
2. Store and inspect historical flood-prone and low-lying location records.
3. Capture field inspection results (blockage severity, structural damage, drain condition).
4. Compute transparent, explainable Drainage Priority Scores ($DPS$) and rank maintenance needs.
5. Flag critical and high-priority drainage locations requiring immediate attention.
6. Track maintenance work orders and compare pre/post-maintenance conditions.
7. Generate analytical summaries and exportable CSV/PDF reports.

---

## 4. Implementation Status

| Feature / Module | Status |
|---|---|
| Phase 0 – Project Audit, Dataset Inspection & Research | **Completed & Verified** |
| Phase 1 – SRS, UML Diagrams & Database ER Design | **Completed & Verified** |
| Phase 2 – Maven, JavaFX, MySQL & JDBC DAO Layer | **Completed & Verified** |
| Phase 3 – KML/CSV Data Processing & Import Pipeline | **Completed & Verified** |
| Phase 4 – Core OOP Domain & Inspection/Maintenance Services | **Completed & Verified** |
| Phase 5 – Explainable Risk Assessment Engine | **Completed & Verified** |
| Phase 6 – JavaFX Engineering GUI (7 Modules) | **Completed & Verified** |
| Phase 7 – Multithreading, File Handling & Error Resilience | **Completed & Verified** |
| Phase 8 – Testing & Quality Assurance | **Completed (Awaiting Verification)** |
| Phase 9 – Final Report, Presentation & Viva Preparation | Planned |

---

## 5. UN Sustainable Development Goals (SDG) Alignment

- **SDG 6 – Clean Water and Sanitation**: Tracks stormwater drainage condition and Census household drainage outlet coverage (closed, open, or no drainage).
- **SDG 11 – Sustainable Cities and Communities**: Supports preventive urban drainage maintenance to mitigate localized waterlogging impacts.
- **SDG 13 – Climate Action**: Improves climate-resilience planning and transparent resource allocation for extreme rainfall readiness.

---

## 6. Technology Stack

| Component | Technology |
|---|---|
| Language | Java (`JDK 27`, compiled with Maven `--release 21`) |
| Desktop GUI | JavaFX `23.0.2` *(7-module desktop GUI implemented in Phase 6)* |
| Database | MySQL `8.4.9` (Local) / **Aiven for MySQL** (Cloud MySQL 8 with SSL) |
| Connectivity | JDBC (`mysql-connector-j 9.1.0`) + `mysql2` (Vercel Serverless API) |
| Web & Hosting | Static HTML/CSS/ES6 JS (`web/`) + Vercel Serverless Functions (`/api/*`) |
| Build Tool | Apache Maven `3.9.9` + Maven Wrapper (`mvnw.cmd`) |
| Data Formats | KML, CSV, PDF (`OpenPDF 2.0.3`) |

---

## 7. System Architecture & Database Overview (Designed)

- **Layered OOP Design**: JavaFX Controllers → Business Services & Risk Engine → Domain Models & Interfaces (`RiskCalculable`, `Validatable`, `DataImportable`, `ReportExportable`) → JDBC DAOs → MySQL.
- **Core Tables (7 Designed)**: `wards`, `drainage_locations`, `flood_incidents`, `inspections`, `maintenance_records`, `risk_assessments`, `import_logs`.
- **Design Docs**:
  - [docs/SRS.md](docs/SRS.md) (Requirements, Use-Case & Activity Diagrams)
  - [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) (UML Class & Sequence Diagrams)
  - [docs/DATABASE_DESIGN.md](docs/DATABASE_DESIGN.md) (MySQL ER Diagram & Table Specs)
  - [docs/RISK_METHODOLOGY.md](docs/RISK_METHODOLOGY.md) (DPS Algorithm Specification)

---

## 8. Risk Assessment Methodology (Conceptual Baseline)

FLOODGUARD proposes a transparent weighted scoring model normalized to $[0, 100]$:

$$DPS = 0.30\,F + 0.25\,C + 0.20\,I + 0.15\,M + 0.10\,P$$

- **$F$**: Historical flood vulnerability (proximity/count of nearby flood points)
- **$C$**: Drain condition (blockage and structural damage from inspections)
- **$I$**: Infrastructure impact (drain hierarchy, length, local drainage coverage)
- **$M$**: Maintenance delay (elapsed time / pending backlog)
- **$P$**: Population exposure (Census 2011 ward population)

*Note: Weights are initial conceptual values subject to justification, missing-data rules, and sensitivity analysis in Phases 1 and 5.*

---

## 9. Dataset Sources & Attribution (`data/raw/`)

Raw datasets inspected in `data/raw/` (preserved unmodified):
- **Stormwater Drains (KML)**: Primary (163), Secondary (870), Tertiary (5,806), and Merged Map (6,839 segments) — Bengaluru civic/KSRSAC/OpenCity GIS layers.
- **Flood-Prone & Low-Lying Locations (KML)**: Flood-prone map (200 points across 8 BBMP zones), BBMP low-lying areas (70 points), Bengaluru Urban vulnerable locations (129 points).
- **Census of India 2011 (CSV/XLSX)**: BBMP 198-ward population (`83390055-d933-420f-82b7-608e139336c2.csv`) and Census Table HH-14 household amenities & drainage outlets (`f00519ff-7932-4c94-ba8f-654978f1a03a.csv`, `a7c8acc4...csv`, `a9a3a14c...xlsx`, `c654d156...xlsx`).

Full field definitions and data quality notes are documented in [docs/DATA_DICTIONARY.md](docs/DATA_DICTIONARY.md).

---

## 10. Current Project Structure

```
FLOODGUARD/
├── data/
│   ├── raw/            # 12 original public KML, CSV, XLSX datasets (read-only)
│   ├── processed/      # Cleaned CSVs & validation logs (Phase 3)
│   └── sample/         # Sample/demo data (clearly labeled)
├── database/           # SQL schema & migration scripts (Phase 2)
├── docs/               # Architecture, Data Dictionary, Research & References
├── reports/            # Generated CSV/PDF analytical reports (Phase 7)
├── screenshots/        # Application screenshots (Phase 6/9)
├── src/                # Java/JavaFX source & tests (Phase 2+)
├── web/                # Self-contained Web UI + Vercel /api/* serverless routes
├── vercel.json         # Vercel deployment & /api/* routing configuration
├── PROJECT_PROGRESS.md # Mandatory phase-by-phase progress log
└── README.md           # Project overview
```

---

## 11. Prerequisites, Setup & Testing (Phase 2 Verified)

- **Installed locally**:
  - `JDK 27` (`C:\Program Files\Java\jdk-27`)
  - `Apache Maven 3.9.9` (`C:\Users\Dell\tools\apache-maven-3.9.9`, plus `mvnw.cmd` wrapper in project root)
  - `MySQL Community Server 8.4.9` (`C:\Users\Dell\tools\mysql-8.4.9`, data in `C:\Users\Dell\tools\mysql-data`)
  - `Git 2.52.0`
- **Database Configuration (Local or Cloud — Aiven for MySQL)**:
  - **Why Aiven for MySQL?** We chose **Aiven for MySQL (Free Tier)** over **Supabase (PostgreSQL)** and **TiDB Cloud** because FLOODGUARD's [schema.sql](database/schema.sql) (MySQL `ENUM`, `AUTO_INCREMENT`, `ENGINE=InnoDB`, `v_latest_drain_risk` & `v_ward_risk_summary` views, and `sp_record_inspection` stored procedure) and Java DAOs (`mysql-connector-j`) are built natively for **MySQL 8**. Aiven provides genuine MySQL 8 with SSL (`sslMode=REQUIRED`) so both the Java desktop app and the Vercel web app share one live cloud database with **zero SQL/Java rewrites**.
  1. For local MySQL: ensure `mysqld` is running on port `3306`; for cloud MySQL: create a free MySQL 8 service on **Aiven**.
  2. Run [database/schema.sql](database/schema.sql) to initialize `floodguard_db` (7 tables, 2 views, and `sp_record_inspection` stored procedure).
  3. Copy [config/db.properties.example](config/db.properties.example) to `config/db.properties` (git-ignored) and set your local or Aiven SSL credentials, or set `FLOODGUARD_DB_URL`, `FLOODGUARD_DB_USER`, `FLOODGUARD_DB_PASSWORD`.
- **Build & Test**:
  - Run full test suite: `.\mvnw.cmd clean test` (**24/24** tests passing across 8 suites in Phase 8 QA).
  - Run JavaFX desktop application: `.\mvnw.cmd javafx:run`.
  - See [docs/TESTING.md](docs/TESTING.md) for test logs.

---

## 12. Known Limitations

- Public datasets lack drain structural condition, width/depth, blockage logs, and actual municipal maintenance dates; operational records must be entered manually or explicitly labeled `SYNTHETIC_DEMO`.
- Census ward population data reflects Census 2011 (198 BBMP wards).
- Drain-to-flood associations rely on spatial coordinate proximity rather than official BBMP hydraulic network IDs.
- No BBMP Stormwater Drains Master Plan PDF is currently present in `data/raw/`.

---

## 13. Future Enhancements

- Integration of rainfall intensity thresholds and updated BBMP ward delimitation boundaries.
- Interactive GIS map tile visualization for drain polylines and flood clusters.

---

## 14. Contributors

- Academic OOP Java Project Team (details to be added in Phase 9).
