# FLOODGUARD – Testing & Quality Assurance Log

> **Document Purpose**: Tracks test plans, unit/integration test suites, executed runs, and verified results across phases.

---

## 1. Phase 2 – Database & JDBC Integration Testing

### Test Suite Executed
- **Class**: `com.floodguard.dao.DaoCrudIntegrationTest`
- **Command**: `mvn clean test` (with local MySQL 8.4.9 running on `localhost:3306`)
- **Date**: 2026-11-29

### Test Cases Covered
1. **`testFullRelationalCrudAcrossAllTables`**:
   - Verified `DatabaseConnection.testConnection()` succeeds against `floodguard_db`.
   - Exercised `save`, `findById`, `update`, and `deleteById` using `PreparedStatement` across all 7 tables: `wards`, `drainage_locations`, `flood_incidents`, `inspections`, `maintenance_records`, `risk_assessments`, and `import_logs`.
   - Verified foreign-key relationships (`drainage_locations.ward_num -> wards.ward_num`, `flood_incidents.linked_drain_id -> drainage_locations.drain_id`, `inspections.drain_id -> drainage_locations.drain_id`, `maintenance_records.drain_id -> drainage_locations.drain_id`, `risk_assessments.drain_id -> drainage_locations.drain_id`).
   - Verified `v_latest_drain_risk` SQL view retrieval via `RiskAssessmentDao.findLatestByDrainId`.
   - Cleaned up synthetic test rows (`ward_num = 9999`, `drain_code = 'SWD-TEST-9999'`).
2. **`testTransactionRollbackOnFailure`**:
   - Verified `DatabaseConnection.executeInTransaction(...)` rolls back partial SQL inserts when an exception occurs mid-transaction, leaving zero orphaned rows in `wards`.

### Observed Result
- **Tests Run**: `2` | **Failures**: `0` | **Errors**: `0` | **Skipped**: `0` | **Status**: **PASSED** (`5.429 s`).

---

## 2. Phase 3 – Data Import, Geospatial Utilities & Pipeline Verification

### Unit Test Suite Executed
- **Class**: `com.floodguard.importer.DataImportTest`
- **Command**: `.\mvnw.cmd clean test` (runs both Phase 2 and Phase 3 test suites)
- **Date**: 2026-11-30

### Test Cases Covered
1. `testGeoUtilsDistanceAndBounds`: Verifies Haversine meter accuracy and Bengaluru metropolitan bounding validation.
2. `testCsvUtilsMultilineQuotedHeader`: Verifies UTF-8 BOM stripping, escaped quotes, and multiline quoted headers (`Rural/Urban/Total\nUrban`).
3. `testDrainageKmlQuarantinesDegenerateAndOutOfBounds`: Verifies StAX parsing, `Type` whitespace normalization, deterministic `SWD-PRI-0001` ID generation, and quarantining of zero-length and out-of-bounds geometries.
4. `testFloodKmlDeduplicationAndSpatialLinking`: Verifies duplicate flood-point suppression and `< 500 m` spatial linking + ward inference.

### Observed Result (`.\mvnw.cmd clean test`)
- `DaoCrudIntegrationTest`: **2/2 PASSED** (`4.341 s`)
- `DataImportTest`: **4/4 PASSED** (`1.337 s`)
- **Total**: **6 tests run, 0 failures, 0 errors, 0 skipped — BUILD SUCCESS**.

### Live Import Pipeline Execution (`ImportRunner`)
- **Initial Load**: Loaded `198` BBMP wards, `6,839` stormwater drains (`163` Primary, `870` Secondary, `5,806` Tertiary), `390` deduplicated flood points (`8` duplicates skipped, `1` invalid `"nan,nan"` coordinate quarantined in `quarantined_records.csv`), linked `371` flood points to drains within `500 m`, and inferred `ward_num` on `156` flood-adjacent drains.
- **Idempotency Re-Run**: Re-running `ImportRunner` inserted `0` duplicate drains (`6,839` skipped) and `0` duplicate flood points (`398` skipped, `1` quarantined).

---

## 3. Phase 4 – Core OOP Domain & Business Services Testing

### Test Suites Executed
- **Classes**: `com.floodguard.model.DomainOopTest`, `com.floodguard.service.ServiceBusinessLogicTest`
- **Command**: `.\mvnw.cmd clean test` (runs Phases 2, 3, and 4 test suites together)
- **Date**: 2026-11-30

### Test Cases Covered
1. `DomainOopTest` (3 unit tests):
   - `testDrainagePolymorphismAndInspectionIntervals`: Verifies polymorphic `List<Drainage>` (`PrimaryDrainage`, `SecondaryDrainage`, `TertiaryDrainage`) cadence (`90` vs `180` vs `365` days) and `RiskCalculable.calculateImpactBaseScore()` ordering.
   - `testFloodIncidentSubtypesAndPolymorphicMultipliers`: Verifies `ZoneMappedFloodIncident`, `RoadFloodIncident`, and `LowLyingFloodIncident` severity multipliers and operational guidance overrides.
   - `testValidationRejectsInvalidInputs`: Verifies `Validatable.validate()` throws `ValidationException` on out-of-bounds coordinates and future completed inspection dates.
2. `ServiceBusinessLogicTest` (1 live MySQL transactional service test):
   - `testInspectionAndMaintenanceLifecycleSynchronizesDrainState`: Verifies `DrainageService` registration & overloaded search, `InspectionService.recordInspection` updating parent drain condition & date, deletion guard `BusinessRuleException`, `MaintenanceService` creation & pre-condition capture, date validation, completion synchronizing `last_maintenance_date` & `current_condition`, duplicate completion guard, and pre/post condition comparison.

### Observed Result (`.\mvnw.cmd clean test`)
- `DaoCrudIntegrationTest`: **2/2 PASSED** (`9.946 s`)
- `DataImportTest`: **4/4 PASSED** (`1.008 s`)
- `DomainOopTest`: **3/3 PASSED** (`0.186 s`)
- `ServiceBusinessLogicTest`: **1/1 PASSED** (`0.790 s`)
- **Total**: **10 tests run, 0 failures, 0 errors, 0 skipped — BUILD SUCCESS**.

---

## 4. Phase 5 – Risk Assessment Engine, Boundary & Sensitivity Testing

### Test Suite Executed
- **Class**: `com.floodguard.service.RiskAssessmentEngineTest` (plus live `RiskBatchRunner` scoring all `6,839` drains in `floodguard_db`)
- **Command**: `.\mvnw.cmd clean test`
- **Date**: 2026-12-01

### Test Cases Covered (`RiskAssessmentEngineTest`, 5 tests)
1. `testWorkedExampleMatchesMethodologySpecification`: Verifies worked numerical example (`F=43.33, C=68.00, I=72.45, M=65.75, P=75.00 -> DPS=61.85 HIGH`) and disclaimer text.
2. `testMissingDataDefaultsAndOverdueModifier`: Verifies `UNINSPECTED` condition (`C=50.0`), unmapped ward (`P=50.0`), unknown maintenance (`M=60.0`), and overdue work-order modifier (`+20 -> 80.0`).
3. `testBoundaryThresholdsAndSaturation`: Verifies classification edges (`34.99` vs `35.00`, `54.99` vs `55.00`, `74.99` vs `75.00`), saturated Primary drain max (`98.90 CRITICAL`), and minimum Tertiary drain (`LOW`).
4. `testInvalidRiskConfigThrowsException`: Verifies `RiskCalculationException` when weights do not sum to `1.0` or thresholds are inverted.
5. `testSensitivityAnalyzerReturnsTenPerturbations`: Verifies `RiskSensitivityAnalyzer` generates 10 normalized $\pm 0.10$ perturbation checks across all 5 criteria.

### Observed Result (`.\mvnw.cmd clean test`)
- `DaoCrudIntegrationTest`: **2/2 PASSED** (`9.209 s`)
- `DataImportTest`: **4/4 PASSED** (`1.645 s`)
- `DomainOopTest`: **3/3 PASSED** (`0.257 s`)
- `RiskAssessmentEngineTest`: **5/5 PASSED** (`0.693 s`)
- `ServiceBusinessLogicTest`: **1/1 PASSED** (`0.909 s`)
- **Total**: **15 tests run, 0 failures, 0 errors, 0 skipped — BUILD SUCCESS**.

### Live Batch Scoring & Sensitivity Execution (`RiskBatchRunner`)
- Assessed and persisted all `6,839` drains in `risk_assessments`: `CRITICAL = 0`, `HIGH = 20`, `MODERATE = 1,949`, `LOW = 4,870`.
- Top-ranked drain: `SWD-SEC-0550` (`DPS = 65.78`, `HIGH`, `7` nearby flood points).
- Sensitivity analysis ($\pm 0.10$ across all 5 weights): Spearman rank correlation $\ge 0.9914$ across all 10 perturbations.

---

## 5. Phase 6 – JavaFX GUI, Dashboard & Report Service Testing

### Test Suite & Smoke Launch Executed
- **Class**: `com.floodguard.service.DashboardAndReportServiceTest`
- **Commands**: `.\mvnw.cmd clean test` and `.\mvnw.cmd javafx:run` (15-second startup smoke verification)
- **Date**: 2026-12-01

### Test Cases Covered (`DashboardAndReportServiceTest`, 2 tests)
1. `testDashboardSnapshotAndRankedJoinQueries`: Verifies `DashboardService.loadSnapshot()` returns exact totals (`6,839` drains, `390` flood locations, `20` High priority, `10` top drains sorted descending) and `RiskAssessmentDao.findLatestRankedSummaries()` returns `6,839` joined rows.
2. `testReportServiceGeneratesCsvExports`: Verifies `ReportService` exports valid non-empty High-Priority (`21` lines incl. header) and Ward Summary (`199` lines incl. header) CSV files.

### Observed Result
- `.\mvnw.cmd clean test`: **17 tests run, 0 failures, 0 errors, 0 skipped — BUILD SUCCESS** (`DaoCrudIntegrationTest` 2/2, `DataImportTest` 4/4, `DomainOopTest` 3/3, `DashboardAndReportServiceTest` 2/2, `RiskAssessmentEngineTest` 5/5, `ServiceBusinessLogicTest` 1/1).
- `.\mvnw.cmd javafx:run`: Full 7-module JavaFX desktop application launched cleanly on JDK 27 + JavaFX `23.0.2` for 15 seconds with zero startup/CSS errors.

---

## 6. Phase 7 – Integration, OpenPDF Export, ExecutorService & Resilience Testing

### Test Suite & Smoke Launch Executed
- **Class**: `com.floodguard.service.IntegrationAndAdvancedJavaTest`
- **Commands**: `.\mvnw.cmd clean test` and `.\mvnw.cmd javafx:run` (15-second startup smoke verification)
- **Date**: 2026-12-01

### Test Cases Covered (`IntegrationAndAdvancedJavaTest`, 3 tests)
1. `testPdfReportExportsAreGeneratedWithValidHeader`: Verifies `ReportService.exportToPdf(...)` and `ReportService.exportWardSummaryPdf(...)` generate valid PDF files (`%PDF-` signature, non-empty size) using OpenPDF `2.0.3`.
2. `testPriorityQueueTopKMatchesSortedOrder`: Verifies bounded max/min heap `PriorityRankingService.topKWithPriorityQueue(...)` produces the exact same top-`K` drain sequence as full deterministic `Comparator` sorting.
3. `testAppExecutorAndGracefulDatabaseFailureHandling`: Verifies bounded daemon `AppExecutor` submits tasks concurrently, handles `DatabaseException` gracefully, and supports clean shutdown.

### Observed Result
- `.\mvnw.cmd clean test`: **20 tests run, 0 failures, 0 errors, 0 skipped — BUILD SUCCESS** (`88` main source files compiled, `7` test files compiled; `DaoCrudIntegrationTest` 2/2 in `1.213 s`, `DataImportTest` 4/4 in `0.259 s`, `DomainOopTest` 3/3 in `0.047 s`, `DashboardAndReportServiceTest` 2/2 in `1.907 s`, `IntegrationAndAdvancedJavaTest` 3/3 in `1.094 s`, `RiskAssessmentEngineTest` 5/5 in `0.065 s`, `ServiceBusinessLogicTest` 1/1 in `0.209 s`; Total time `21.905 s`).
- `.\mvnw.cmd javafx:run`: Phase 7 desktop application (with `AppExecutor` async wiring, global uncaught exception handler, PDF exports, in-app raw dataset sync, and import audit logs) ran cleanly for 15 seconds (`INFO com.floodguard.app.MainApp - FLOODGUARD desktop application started.`).

---

## 7. Phase 8 – Quality Assurance, Edge-Case Verification & Traceability Audit

### QA Activities & Test Suite Executed
- **New QA Suite**: `com.floodguard.qa.QualityAssuranceEdgeCaseTest` (`4` comprehensive edge-case tests)
- **Compiler & Static Hygiene**: Eliminated unchecked generic `XYChart.getData().setAll(...)` varargs notes in `DashboardController` and `ReportController` (compiling `88` main files + `8` test files cleanly with zero unchecked notes).
- **Visual UI QA Fixes Verified via Snapshot**: Replaced `ScrollPane` `-fx-background: transparent;` in `DashboardController` (which made Modena chart titles, legends, and bar axes white-on-white), styled `.chart-*`/`.axis*` in `floodguard.css`, wrapped `RiskController` table & Explainability Inspector in a vertical `SplitPane`, and sized `MainApp` to `1240x720` (`minHeight=640`).
- **Commands**: `.\mvnw.cmd clean test`, live MySQL integrity audit queries, and 15-second `.\mvnw.cmd javafx:run` smoke verification.
- **Date**: 2026-12-01

### Edge-Case Tests Covered (`QualityAssuranceEdgeCaseTest`, 4 tests)
1. `testMaintenanceStateTransitionGuardsAndPrePostEdgeCases`: Verifies `BusinessRuleException` & `ValidationException` guards (`COMPLETED` lock, invalid date/before-schedule rejection, `UNINSPECTED` rejection, `POOR -> GOOD` improvement tracking).
2. `testDrainageAndInspectionGuardrailsAndOverloadedSearch`: Verifies duplicate `drain_code` rejection, `EntityNotFoundException` vs `ValidationException` boundaries, future inspection rejection, dependent-record non-cascade deletion lock, and overloaded search on live Bengaluru records (`SWD-SEC-0550`).
3. `testCsvAndPdfEdgeCasesIncludingBomQuotesAndEmptyRows`: Verifies UTF-8 BOM stripping, escaped quotes, trailing empty CSV fields, and empty-row PDF generation (`%PDF-` signature without NPE).
4. `testPriorityQueueTopKEdgeCases`: Verifies `k <= 0`, `null`/empty lists, `k > size`, and deterministic DPS tie-breaking by `drainId`.

### Observed Full QA Test Results (`.\mvnw.cmd clean test`)
- `DaoCrudIntegrationTest`: **2/2 PASSED** (`1.240 s`)
- `DataImportTest`: **4/4 PASSED** (`0.201 s`)
- `DomainOopTest`: **3/3 PASSED** (`0.026 s`)
- `QualityAssuranceEdgeCaseTest`: **4/4 PASSED** (`0.832 s`)
- `DashboardAndReportServiceTest`: **2/2 PASSED** (`1.787 s`)
- `IntegrationAndAdvancedJavaTest`: **3/3 PASSED** (`1.142 s`)
- `RiskAssessmentEngineTest`: **5/5 PASSED** (`0.077 s`)
- `ServiceBusinessLogicTest`: **1/1 PASSED** (`0.302 s`)
- **Total**: **24 tests run, 0 failures, 0 errors, 0 skipped — BUILD SUCCESS** (`22.554 s`).

### Database Relational Integrity & Provenance Audit (`floodguard_db`)
- `wards`: `198` | `drainage_locations`: `6,839` (`PUBLIC_DATASET = 6,839`, `0` orphan ward FKs)
- `flood_incidents`: `390` (`PUBLIC_DATASET = 390`, `0` orphan drain FKs)
- `inspections`: `0`, `maintenance_records`: `0` (zero uncleaned test artifacts left in DB)
- `risk_assessments` & `v_latest_drain_risk`: `6,839` (`LOW = 4,870`, `MODERATE = 1,949`, `HIGH = 20`, `0` orphan FKs)

### High-Level Requirements Traceability Summary
- **Data Ingestion & Quality (`FR-01`–`FR-06`)**: `DataImportTest` (`4/4`) + live `198`/`6,839`/`390` idempotent import & quarantine log.
- **Drain, Flood, Inspection & Maintenance Ops (`FR-07`–`FR-18`)**: `DomainOopTest` (`3/3`), `ServiceBusinessLogicTest` (`1/1`), `QualityAssuranceEdgeCaseTest` (`4/4`), `DaoCrudIntegrationTest` (`2/2`).
- **Explainable Risk Scoring & Ranking (`FR-19`–`FR-23`)**: `RiskAssessmentEngineTest` (`5/5`), `RiskBatchRunner`, `RiskSensitivityAnalyzer` ($\ge 0.9914$).
- **GUI Analytics, Reports, Concurrency & Resilience (`FR-24`–`FR-28`, `NFR-01`–`NFR-10`)**: `DashboardAndReportServiceTest` (`2/2`), `IntegrationAndAdvancedJavaTest` (`3/3`), `MainApp` 15-second smoke launch & `floodguard.log` clean shutdown.



