# FLOODGUARD – Project Progress Documentation

## 1. Project Overview
**FLOODGUARD – Urban Flood Risk Assessment and Drainage Maintenance Prioritisation System** is a desktop Object-Oriented Java decision-support application built for the OOP Java AAT course. It helps prioritize urban stormwater drainage inspection and maintenance in Bengaluru using public GIS/Census datasets, user-entered inspection/maintenance logs, and an explainable multi-criteria Drainage Priority Score ($DPS$).

## 2. Project Objectives
1. Maintain a registry of stormwater drainage infrastructure (Primary, Secondary, Tertiary).
2. Store and inspect historical flood-prone and low-lying location records.
3. Capture field inspection outcomes (blockage severity, structural damage, drain condition).
4. Calculate and rank transparent, explainable Drainage Priority Scores ($DPS$).
5. Identify Critical and High-priority drainage segments needing immediate intervention.
6. Track maintenance schedules, completions, and pre/post-maintenance conditions.
7. Generate analytical summaries and exportable CSV/PDF reports.

## 3. AAT Rubric Mapping (40 Marks)

| Rubric Component | Marks | Planned Evidence in FLOODGUARD |
|---|---:|---|
| Problem Analysis and Solution Design | 6 | Phase 0 research, data dictionary, Phase 1 SRS, UML/ER diagrams, risk methodology |
| Java OOP and Core Concepts | 8 | Layered domain hierarchy (`Drainage`, `FloodIncident` subtypes), interfaces (`RiskCalculable`, `Validatable`, `DataImportable`), encapsulation, polymorphism, overloading/overriding, `static`/`final` |
| JavaFX/Swing GUI | 6 | 7-module professional JavaFX desktop UI with charts, search/filters, validation, score breakdowns |
| JDBC and Database | 6 | Normalized MySQL schema (PKs, FKs, 1:N), `PreparedStatement` CRUD, externalized config, SQL error handling |
| Advanced Java and Exception Handling | 4 | Custom exceptions, Collections/Generics, JavaFX `Task` multithreading, StAX/CSV/PDF file handling, Streams/Lambdas |
| Teamwork | 3 | Modular package ownership and Git commit history |
| Presentation and Demonstration | 3 | Live working prototype walkthrough, screenshots, demonstration dataset |
| Report and Documentation | 4 | `PROJECT_PROGRESS.md`, `README.md`, `docs/*`, final AAT report & viva Q&A |
| **Total** | **40** | |

## 4. Overall Development Status
- **Overall Completion**: **90%** (Phases 0–8 of 10 phases completed; Phase 9 pending).
- **Current Status**: Phases 0–7 verified; Phase 8 (QA edge-case test suite `QualityAssuranceEdgeCaseTest`, compiler warning cleanup, MySQL FK/provenance cleanliness audit, OpenPDF 1-click viewer support from UI feedback, and traceability matrix in `docs/TESTING.md`) completed and awaiting manual verification & approval to begin Phase 9.

## 5. Current Phase
**Phase 8 – Testing and Quality Assurance** (Deliverables complete; awaiting user verification & Phase 9 approval).

## 6. Phase-wise Completion Table

| Phase | Status | Completion | Deliverables | Verification |
|---|---|---:|---|---|
| Phase 0 | Completed | 100% | Research and feasibility | Verified by user |
| Phase 1 | Completed | 100% | System design | Verified by user |
| Phase 2 | Completed | 100% | Database and setup | Verified by user |
| Phase 3 | Completed | 100% | Data processing | Verified by user |
| Phase 4 | Completed | 100% | OOP business logic | Verified by user |
| Phase 5 | Completed | 100% | Risk engine | Verified by user |
| Phase 6 | Completed | 100% | JavaFX GUI | Verified by user |
| Phase 7 | Completed | 100% | Integration | Verified by user |
| Phase 8 | Completed (Awaiting Sign-off) | 100% | Testing | Pending |
| Phase 9 | Pending | 0% | Final submission | Pending |

## 7. Detailed Work Completed in Each Phase

### Phase 0 – Project Audit and Research
- Audited workspace directory structure (`data/raw`, `data/processed`, `data/sample`, `database`, `docs`, `reports`, `screenshots`, `src`).
- Audited local toolchain (`JDK 27` and `Git 2.52.0` installed; `Maven` and `MySQL` not yet installed).
- Inspected all 12 raw dataset files in `data/raw/` (7 KML, 3 CSV, 2 XLSX) without modifying them.
- Verified coordinate system (WGS84 `lon,lat`), record counts, field schemas, join keys (`WARDNO` ↔ `Ward Num`), and anomalies (missing drain `<name>`, `Length`/`SHAPE_Leng` unit inconsistencies, 4 `<LinearRing>` tertiary placemarks, missing operational inspection/maintenance data).
- Documented UN SDG 6, 11, and 13 alignment, conceptual MCDM/DPS scoring model, initial layered architecture, and feasibility risks.

### Phase 1 – Requirements and System Design
- Verified 100% 1-to-1 join coverage between BBMP 198-ward population CSV (`83390055-...csv`) and Census HH-14 BBMP ward rows (`f00519ff-...csv` `Ward No` 1–198).
- Verified spatial complementarity across all 3 flood KMLs (`200 + 70 + 129 = 399` points; only 1 point overlaps within 50 m).
- Created formal SRS ([docs/SRS.md](docs/SRS.md)) with 28 Functional Requirements (`FR-01`–`FR-28`), 10 Non-Functional Requirements (`NFR-01`–`NFR-10`), 3 actors, 8 core use cases, Use-Case diagram, and Activity diagram.
- Created MySQL ER & schema specification ([docs/DATABASE_DESIGN.md](docs/DATABASE_DESIGN.md)) covering 7 relational tables (`wards`, `drainage_locations`, `flood_incidents`, `inspections`, `maintenance_records`, `risk_assessments`, `import_logs`), indexes, and provenance constraints.
- Finalized UML Class Diagram, OOP Rubric Mapping, and Inspection-to-Risk Sequence Diagram in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).
- Created formal Risk Assessment Algorithm specification ([docs/RISK_METHODOLOGY.md](docs/RISK_METHODOLOGY.md)) defining normalization ($F, C, I, M, P$), missing-data rules (`UNINSPECTED` neutral baseline `50.0`), thresholds, worked example, and sensitivity plan.

### Phase 2 – Project Setup and Database
- Installed Apache Maven `3.9.9` (`C:\Users\Dell\tools\apache-maven-3.9.9`) and added to User `PATH`, plus generated Maven Wrapper (`mvnw` / `mvnw.cmd`).
- Installed MySQL Community Server `8.4.9` (`C:\Users\Dell\tools\mysql-8.4.9`), initialized InnoDB data directory (`C:\Users\Dell\tools\mysql-data`), created start/stop scripts (`start-mysql.cmd`, `stop-mysql.cmd`), and started `mysqld` on `localhost:3306`.
- Initialized Git repository with `.gitignore` excluding `target/`, `logs/`, and local `config/db.properties`.
- Created [pom.xml](pom.xml) configured for Java 21 bytecode on JDK 27, JavaFX `23.0.2`, `mysql-connector-j 9.1.0`, SLF4J/Logback, and JUnit `5.11.4`.
- Created and executed [database/schema.sql](database/schema.sql) creating `floodguard_db` with all 7 tables (`wards`, `drainage_locations`, `flood_incidents`, `inspections`, `maintenance_records`, `risk_assessments`, `import_logs`), FK constraints, indexes, and `v_latest_drain_risk` view.
- Implemented `AppConfig`, `DatabaseConnection`, `FloodGuardException`, `DatabaseException`, `BaseDao<T>`, `AbstractJdbcDao`, 12 domain enums, 7 persistence entities, all 7 `PreparedStatement` DAOs, and Phase 2 `MainApp` JavaFX bootstrap.
- Executed `DaoCrudIntegrationTest` against live MySQL (`2/2` tests passed: full relational CRUD across all 7 tables + transaction rollback verification).

### Phase 3 – Data Import and Processing
- Implemented `DataImportException`, `ValidationException`, `DataImportable<T>`, `ImportResult<T>`, `GeoUtils` (Haversine distance & polyline length), and `CsvUtils` (RFC-4180 parser handling BOM & multiline quoted headers).
- Implemented `WardCensusCsvImporter` (joining `83390055-...csv` and `f00519ff-...csv` + zone mappings), streaming StAX `DrainageKmlImporter`, deduplicating `FloodKmlImporter`, `SpatialLinker` (`<= 500 m`), `DataImportPipeline`, and `ImportRunner`.
- Extended `AbstractJdbcDao`, `WardDao`, `DrainageDao`, and `FloodIncidentDao` with `PreparedStatement` batch upsert/insert methods.
- Executed `ImportRunner` against `data/raw/`, staging cleaned datasets and validation report in `data/processed/` and populating `floodguard_db`:
  - `198` wards (`wards`), `6,839` stormwater drains (`163` Primary, `870` Secondary, `5,806` Tertiary; `156` ward-inferred), `390` deduplicated flood points (`8` duplicates skipped, `1` invalid `"nan,nan"` coordinate quarantined, `371` spatially linked to drains), and `import_logs` entries.
- Re-ran `ImportRunner` to confirm idempotency (`0` duplicate drains/floods inserted).

### Phase 4 – Core OOP and Business Logic
- Implemented `EntityNotFoundException`, `BusinessRuleException`, `ValidationUtils`, `Validatable`, and `RiskCalculable`.
- Implemented `Validatable` on `Ward`, `InspectionRecord` (with `computeConditionScore()`), and `MaintenanceRecordEntity`.
- Implemented abstract/polymorphic domain hierarchy under `com.floodguard.model.domain`:
  - `AbstractGeoAsset` → `Drainage` (`PrimaryDrainage`, `SecondaryDrainage`, `TertiaryDrainage`)
  - `AbstractGeoAsset` → `FloodIncident` (`ZoneMappedFloodIncident`, `RoadFloodIncident`, `LowLyingFloodIncident`)
- Extended `AbstractJdbcDao`, `DrainageDao`, `FloodIncidentDao`, `InspectionDao`, and `MaintenanceDao` with connection-scoped transactional updates and multi-criteria search.
- Implemented `DrainageService`, `FloodIncidentService`, `InspectionService`, and `MaintenanceService` (including pre/post-maintenance condition comparison and deletion/state-transition guards).
- Executed `.\mvnw.cmd clean test`: **10/10** tests passed across all 4 test classes.

### Phase 5 – Risk Assessment Engine
- Implemented `RiskCalculationException`, `RiskConfig` (validated weights & thresholds), `RiskBreakdown` (explainability record), and `RiskContext`.
- Extended `RiskAssessmentDao` (`insertBatch`, `findAllLatest`, `findTopLatest`, `countLatestByPriority`), `InspectionDao` (`findLatestCompletedPerDrain`), and `MaintenanceDao` (`findOverduePendingDrainIds`).
- Implemented `RiskAssessmentEngine`, `PriorityRankingService`, `RiskSensitivityAnalyzer` ($\pm 0.10$ weight perturbations), and `RiskBatchRunner`.
- Scored and persisted all `6,839` drains in `floodguard_db` (`CRITICAL = 0`, `HIGH = 20`, `MODERATE = 1,949`, `LOW = 4,870`), verified top-10 drains and weight sensitivity (`Spearman >= 0.9914`), and updated [docs/RISK_METHODOLOGY.md](docs/RISK_METHODOLOGY.md).
- Executed `.\mvnw.cmd clean test`: **15/15** tests passed across all 5 test suites.

### Phase 6 – JavaFX GUI
- Created `RankedDrainSummary`, `AppServices`, `DashboardService`, and `ReportService` (CSV export for high-priority drains, ward summaries, inspections, and maintenance logs).
- Extended `RiskAssessmentDao` (`findLatestRankedSummaries`, `findTopRankedSummaries`), `DrainageDao` (`countNeedingInspection`, `countByCondition`), `MaintenanceDao` (`countByStatus`), `MaintenanceService` (`getAllWorkOrders`), and `PriorityRankingService` (`getLatestRankedSummaries`).
- Designed cohesive municipal engineering CSS theme ([src/main/resources/styles/floodguard.css](src/main/resources/styles/floodguard.css)), `UiSupport` badge/async helpers, `ModuleView` contract, `MainLayoutController`, and updated `MainApp`.
- Implemented all 7 JavaFX modules cleanly decoupled from JDBC: `DashboardController`, `DrainageController`, `FloodController`, `InspectionController`, `RiskController` (with Explainability Inspector Panel), `MaintenanceController` (with pre/post comparison), and `ReportController` (with ward chart & CSV export).
- Executed `.\mvnw.cmd clean test` (**17/17** passed) and 15-second `.\mvnw.cmd javafx:run` startup smoke test.

### Phase 7 – Integration and Advanced Java
- Added OpenPDF `2.0.3` dependency in [pom.xml](pom.xml) and implemented `ReportExportable<T>` contract + `PdfReportExporter` (landscape A4 formatted table reports with header, timestamp, and provenance/academic disclaimer).
- Implemented `AppExecutor` (bounded daemon `ExecutorService` with pool size `4` and clean shutdown) and wired it into `AppServices`, `UiSupport.runAsync`, and `MainApp.stop()`.
- Added global `Thread.setDefaultUncaughtExceptionHandler` in `MainApp` and SLF4J error logging + `DatabaseException` remediation tips in `UiSupport`.
- Added `PriorityRankingService.topKWithPriorityQueue(List<RiskBreakdown>, int k)` using bounded `PriorityQueue`.
- Updated `ReportService` (implements `ReportExportable<RankedDrainSummary>`, PDF exports, and `getImportLogs()`) and `ReportController` (`High-Priority PDF`, `Ward Summary PDF`, async `Sync Raw Datasets (data/raw)` button, and `Dataset Import Audit Logs` tab).
- Added `IntegrationAndAdvancedJavaTest` (`3/3` passed) verifying PDF generation, `PriorityQueue` top-K equivalence, and `AppExecutor` / `DatabaseException` resilience.
- Executed `.\mvnw.cmd clean test` (**20/20** passed across all 7 test classes) and 15-second `.\mvnw.cmd javafx:run` smoke launch.

### Phase 8 – Testing and Quality Assurance
- Eliminated unchecked generic `XYChart.getData().setAll(...)` varargs warnings in `DashboardController` and `ReportController` (`88` main files compile cleanly with zero warnings).
- Fixed report button wrapping layout (`FlowPane` + `Region.USE_PREF_SIZE` + `.btn-pdf`) and added 1-click OS default PDF/folder launcher (`UiSupport.showExportSuccess`, `openInSystemViewer`, `Open Reports Folder`).
- Created [QualityAssuranceEdgeCaseTest.java](src/test/java/com/floodguard/qa/QualityAssuranceEdgeCaseTest.java) (`4/4` tests covering maintenance state guards, duplicate/nonexistent entity exceptions, cascading delete protection, UTF-8 BOM/quoted CSV & empty PDF edge cases, and `PriorityQueue` ties).
- Fixed Dashboard Modena CSS `-fx-background: transparent` white-on-white chart contrast bug (`DashboardController`, `floodguard.css`) and wrapped `RiskController`'s table & Explainability Inspector inside a vertical `SplitPane` (`1240x720` default window in `MainApp`) verified via live rendered JavaFX snapshots.
- Executed `.\mvnw.cmd clean test` (**24/24** passed across 8 suites in `22.554 s`), verified live MySQL relational integrity (`0` orphan FKs), and visually verified all 7 JavaFX modules via live rendered UI snapshots.
- Expanded [docs/TESTING.md](docs/TESTING.md) with full Phase 8 QA matrix and SRS traceability.

## 8. Files Created and Modified
- Created [docs/RESEARCH_AND_REFERENCES.md](docs/RESEARCH_AND_REFERENCES.md) (Phase 0)
- Created [docs/DATA_DICTIONARY.md](docs/DATA_DICTIONARY.md) (Phase 0)
- Created & updated [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) (Phase 0 & Phase 1 UML/Sequence diagrams)
- Created & updated [README.md](README.md) (Phase 0, Phase 1, Phase 2, Phase 3)
- Created & updated [PROJECT_PROGRESS.md](PROJECT_PROGRESS.md) (Phase 0, Phase 1, Phase 2, Phase 3)
- Created [docs/SRS.md](docs/SRS.md) (Phase 1)
- Created [docs/DATABASE_DESIGN.md](docs/DATABASE_DESIGN.md) (Phase 1)
- Created [docs/RISK_METHODOLOGY.md](docs/RISK_METHODOLOGY.md) (Phase 1)
- Created [.gitignore](.gitignore), [pom.xml](pom.xml), `mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties` (Phase 2)
- Created [config/db.properties.example](config/db.properties.example), `config/db.properties` (git-ignored), [src/main/resources/logback.xml](src/main/resources/logback.xml) (Phase 2)
- Created [database/schema.sql](database/schema.sql) (Phase 2)
- Created & updated [docs/TESTING.md](docs/TESTING.md) (Phase 2 & Phase 3)
- Created 33 Java main source files + `DaoCrudIntegrationTest.java` (Phase 2)
- Created 11 Java main source files (`exception`, `model/contracts`, `util`, `importer`) + `DataImportTest.java`, updated 4 DAO files (Phase 3)
- Generated `data/processed/wards_processed.csv`, `drainage_processed.csv`, `flood_incidents_processed.csv`, `quarantined_records.csv`, and `import_validation_report.md` (Phase 3)
- Created 18 Java main source files (`exception`, `util`, `model/contracts`, `model/domain`, `service`) + `DomainOopTest.java` & `ServiceBusinessLogicTest.java`, updated `Ward.java`, `InspectionRecord.java`, `MaintenanceRecordEntity.java`, and 5 DAO files (Phase 4)
- Created 8 Java main source files (`RiskCalculationException`, `RiskConfig`, `RiskBreakdown`, `RiskContext`, `RiskAssessmentEngine`, `PriorityRankingService`, `RiskSensitivityAnalyzer`, `RiskBatchRunner`) + `RiskAssessmentEngineTest.java`, updated `RiskAssessmentDao`, `InspectionDao`, `MaintenanceDao`, `docs/RISK_METHODOLOGY.md`, `docs/TESTING.md` (Phase 5)
- Created 14 main files (`RankedDrainSummary`, `AppServices`, `DashboardService`, `ReportService`, `floodguard.css`, `ModuleView`, `UiSupport`, `MainLayoutController`, and 7 module controllers) + `DashboardAndReportServiceTest.java`, updated `MainApp`, 3 DAOs, 2 services, `docs/TESTING.md` (Phase 6)
- Created 3 main files (`AppExecutor`, `ReportExportable`, `PdfReportExporter`) + `IntegrationAndAdvancedJavaTest.java`, updated `pom.xml`, `AppServices`, `UiSupport`, `MainApp`, `PriorityRankingService`, `ReportService`, `ReportController`, `docs/TESTING.md`, `README.md` (Phase 7)
- Created `QualityAssuranceEdgeCaseTest.java`, updated `DashboardController`, `ReportController`, `UiSupport`, `floodguard.css`, `docs/TESTING.md`, `README.md`, `PROJECT_PROGRESS.md` (Phase 8 QA)

## 9. Architecture Decisions
- Adopted a 4-layer OOP package structure (`controller` → `service` → `model` + `contracts` → `dao` → MySQL), keeping SQL out of JavaFX controllers and business rules centralized in services.
- Selected streaming StAX (`XMLStreamReader`) for KML import to handle the 27.5 MB `BENGALURU STORMWATER DRAIN MAP.kml` without DOM memory spikes.
- Enforced strict provenance tagging (`PUBLIC_DATASET`, `MANUAL_ENTRY`, `SYNTHETIC_DEMO`) across all records.

## 10. Database Changes
- Phase 2: Executed [database/schema.sql](database/schema.sql) on MySQL `8.4.9` creating `floodguard_db`, `'floodguard_app'@'localhost'`, 7 tables, and `v_latest_drain_risk`.
- Phase 3: Populated `floodguard_db` with `198` wards, `6,839` drainage locations (`156` ward-inferred), `390` deduplicated flood incidents (`371` drain-linked), and `import_logs` audit entries.
- Phase 5: Persisted initial batch risk assessment across all `6,839` drains in `risk_assessments` (`HIGH=20`, `MODERATE=1,949`, `LOW=4,870`).

## 11. Dataset Processing Details
- Raw inspection complete for 12 files in `data/raw/` (preserved unmodified).
- Phase 3 staged normalized CSVs and validation summary in `data/processed/`:
  - `wards_processed.csv` (`198` wards joined across `83390055-...csv` and `f00519ff-...csv`)
  - `drainage_processed.csv` (`6,839` drains with Haversine meters & `SWD-PRI/SEC/TER` codes)
  - `flood_incidents_processed.csv` (`390` deduplicated flood points across 3 KML layers; `8` duplicates skipped)
  - `quarantined_records.csv` (`1` quarantined invalid record: `KARAMCHAND LAYOUT NEAR KARIYANNA PALYA` with `"nan,nan"`)
  - `import_validation_report.md`

## 12. Algorithms Implemented
- Implemented in `RiskAssessmentEngine` & `RiskSensitivityAnalyzer` (matching [docs/RISK_METHODOLOGY.md](docs/RISK_METHODOLOGY.md)):
  - $DPS = 0.30F + 0.25C + 0.20I + 0.15M + 0.10P$ with $[0,100]$ normalization, `UNINSPECTED` baseline ($C=50.0$), unknown maintenance ($M=60.0$), unmapped ward ($P=50.0$, $I_{\text{ward}}=19.1$), configurable thresholds, `RiskBreakdown` explainability, and $\pm 0.10$ sensitivity analysis.

## 13. Testing Performed
- Phase 0–1 read-only Python dataset inspection and joinability verification.
- Phase 2–4 JDBC CRUD, importer, OOP hierarchy, and transactional business service test suites.
- Phase 5 full suite (`.\mvnw.cmd clean test` including `RiskAssessmentEngineTest`) and live `RiskBatchRunner` run across all `6,839` drains.
- Phase 6 full suite (`.\mvnw.cmd clean test` including `DashboardAndReportServiceTest`) and 15-second `.\mvnw.cmd javafx:run` GUI launch smoke test.
- Phase 7 full suite (`.\mvnw.cmd clean test` including `IntegrationAndAdvancedJavaTest`) and 15-second `.\mvnw.cmd javafx:run` GUI launch smoke test.
- Phase 8 full QA suite (`.\mvnw.cmd clean test` including `QualityAssuranceEdgeCaseTest`), live MySQL integrity/provenance queries, and 15-second `.\mvnw.cmd javafx:run` smoke test.

## 14. Test Results
- Phase 8 `.\mvnw.cmd clean test`: **24 tests run, 0 failures, 0 errors, 0 skipped** (`DaoCrudIntegrationTest` 2/2, `DataImportTest` 4/4, `DomainOopTest` 3/3, `QualityAssuranceEdgeCaseTest` 4/4, `DashboardAndReportServiceTest` 2/2, `IntegrationAndAdvancedJavaTest` 3/3, `RiskAssessmentEngineTest` 5/5, `ServiceBusinessLogicTest` 1/1; `Total time: 22.554 s`, `0` compiler warnings).
- Live MySQL QA check: `198` wards, `6,839` drains, `390` floods, `6,839` risk rows (`0` orphan FKs; `0` test rows left behind).
- JavaFX `.\mvnw.cmd javafx:run` launched the Phase 8 desktop build cleanly (`INFO com.floodguard.app.MainApp - FLOODGUARD desktop application started.`).

## 15. Known Bugs
- None observed.

## 16. Pending Tasks
- **Next Phase (Phase 9)**: Final AAT project report / viva preparation, final [README.md](README.md) & [PROJECT_PROGRESS.md](PROJECT_PROGRESS.md) polish (100% sign-off), live demo script, and submission checklist.

## 17. Technical Challenges
1. **Non-admin Environment & Toolchain Setup**: `winget`'s MySQL MSI normally requires elevation; resolved cleanly by unpacking `mysql-8.4.9-winx64.msi` into user-space (`C:\Users\Dell\tools\mysql-8.4.9`), initializing InnoDB data directory, and bundling Maven `3.9.9` + `mvnw.cmd`.
2. **Drain KML Anomalies**: All 6,839 drains lack `<name>` and `ward_num`; `Length`/`SHAPE_Leng` mix km, meters, and degrees; 4 tertiary placemarks use `<LinearRing>`.
3. **Absent Public Operational Data**: No public inspection, blockage, or maintenance dates exist; requires clean missing-data handling in Phase 5 and explicit provenance labels.

## 18. Decisions Made and Their Reasoning
- **Compute drain segment lengths via Haversine from KML coordinates** rather than relying on `Length`/`SHAPE_Leng`, because Secondary KML rows exhibit mixed degree/meter units.
- **Keep `data/raw/` untouched** and stage cleaned data in `data/processed/` in Phase 3 to maintain full reproducibility and auditability.
- **Defer all code/SQL generation until after Phase 1 design**, obeying strict RPI phase gating.

## 19. Changes from the Original Plan
- Expected **BBMP Stormwater Drains Master Plan PDF** is not present in `data/raw/`; two additional Census 2011 HH-14 `.xlsx` files (`a9a3a14c...xlsx` and `c654d156...xlsx`) and an assets CSV (`a7c8acc4...csv`) were found instead and documented.

## 20. Manual Verification Results Supplied by the User
- **Phase 0**: Verified and approved by user (`DONE` on 2026-11-29).
- **Phase 1**: Verified and approved by user (`YES,I VERIFIED` on 2026-11-29).
- **Phase 2**: Verified and approved by user (`it listed table name and table type` / `proceed` on 2026-11-30).
- **Phase 3**: Verified and approved by user (`VERIFIED PROCEED` on 2026-11-30).
- **Phase 4**: Verified and approved by user (`YES` on 2026-12-01).
- **Phase 5**: Verified and approved by user (`YES` on 2026-12-01).
- **Phase 6**: Verified and approved by user (`YES` on 2026-12-01).
- **Phase 7**: Verified and approved by user (`YES` on 2026-12-01).
- **Phase 8**: *Pending Phase 8 manual verification from user.*
