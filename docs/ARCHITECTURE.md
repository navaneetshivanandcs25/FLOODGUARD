# FLOODGUARD – System Architecture Document

> **Phase**: Phase 1 – Requirements and System Design (Finalized Design)  
> **Style**: 4-Layer Modular Object-Oriented Desktop Architecture (Java + JavaFX + JDBC + MySQL)

---

## 1. Layered Architecture Overview

```
+-------------------------------------------------------------------+
|                  Presentation Layer (JavaFX UI)                   |
|  Dashboard | Drainage | Floods | Inspections | Risk | Maint | Rpt |
|               (FXML Views + Controllers + Charts)                 |
+---------------------------------+---------------------------------+
                                  |
                                  v
+-------------------------------------------------------------------+
|                     Service / Business Layer                      |
|  RiskAssessmentEngine | InspectionService | MaintenanceService    |
|  PriorityRankingService | ReportService | DataImportPipeline      |
+---------------------------------+---------------------------------+
                                  |
                                  v
+-------------------------------------------------------------------+
|                   Domain Model & Contracts Layer                  |
|  Drainage (Primary/Secondary/Tertiary) | FloodIncident subtypes   |
|  Ward | Inspection | MaintenanceRecord | RiskAssessment           |
|  Interfaces: RiskCalculable, Validatable, DataImportable          |
+---------------------------------+---------------------------------+
                                  |
                                  v
+-------------------------------------------------------------------+
|                 Persistence Layer (JDBC + DAOs)                   |
|  DatabaseConnection | BaseDao~T~ | WardDao | DrainageDao          |
|  FloodIncidentDao | InspectionDao | MaintenanceDao | RiskDao      |
|                     (PreparedStatement + MySQL)                   |
+-------------------------------------------------------------------+
```

---

## 2. UML Class Diagram (Domain, Contracts, Services & DAOs)

```mermaid
classDiagram
    class Validatable {
        <<interface>>
        +validate() void
    }
    class RiskCalculable {
        <<interface>>
        +calculateImpactBaseScore() double
        +getRiskLabel() String
    }
    class DataImportable~T~ {
        <<interface>>
        +importFromFile(Path path) ImportResult~T~
    }
    class ReportExportable {
        <<interface>>
        +exportToCsv(Path path, List rows) void
        +exportToPdf(Path path, List rows) void
    }

    class AbstractGeoAsset {
        <<abstract>>
        #long id
        #double latitude
        #double longitude
        #DataSourceType dataSource
        +getId() long
        +getLatitude() double
        +getLongitude() double
        +distanceToMeters(AbstractGeoAsset other) double
    }

    class Drainage {
        <<abstract>>
        -String drainCode
        -DrainType drainType
        -Integer wardNum
        -double computedLengthMeters
        -DrainCondition currentCondition
        -LocalDate lastInspectionDate
        -LocalDate lastMaintenanceDate
        +getHierarchyCriticalityScore() double*
        +getRecommendedInspectionIntervalDays() int*
        +validate() void
        +calculateImpactBaseScore() double
    }

    class PrimaryDrainage {
        +getHierarchyCriticalityScore() double
        +getRecommendedInspectionIntervalDays() int
    }
    class SecondaryDrainage {
        +getHierarchyCriticalityScore() double
        +getRecommendedInspectionIntervalDays() int
    }
    class TertiaryDrainage {
        +getHierarchyCriticalityScore() double
        +getRecommendedInspectionIntervalDays() int
    }

    class FloodIncident {
        -String locationName
        -Integer wardNum
        -String zoneName
        -SeverityLevel severityLevel
        -Long linkedDrainId
        -Double linkDistanceMeters
        +getSeverityMultiplier() double
        +validate() void
    }
    class ZoneMappedFloodIncident {
        -int kgisFvlId
        +getSeverityMultiplier() double
    }
    class LowLyingFloodIncident {
        -String sourceLayer
        +getSeverityMultiplier() double
    }

    class Inspection {
        -long inspectionId
        -long drainId
        -String inspectorName
        -LocalDate inspectionDate
        -BlockageSeverity blockageSeverity
        -DamageSeverity damageSeverity
        -DrainCondition overallCondition
        +computeConditionScore() double
        +validate() void
    }

    class MaintenanceRecord {
        -long maintenanceId
        -long drainId
        -MaintenanceWorkType workType
        -MaintenanceStatus status
        -LocalDate scheduledDate
        -LocalDate completedDate
        -DrainCondition preCondition
        -DrainCondition postCondition
        +validate() void
    }

    class RiskAssessment {
        -long assessmentId
        -long drainId
        -double floodScoreF
        -double conditionScoreC
        -double impactScoreI
        -double maintenanceDelayM
        -double populationScoreP
        -double totalDps
        -PriorityCategory priorityCategory
        -boolean uninspected
        -String explanationSummary
    }

    class BaseDao~T~ {
        <<interface>>
        +findById(long id) Optional~T~
        +findAll() List~T~
        +save(T entity) long
        +update(T entity) boolean
        +deleteById(long id) boolean
    }

    class RiskAssessmentEngine {
        -RiskConfig config
        +assessDrain(Drainage d, RiskContext ctx) RiskAssessment
        +assessBatch(List~Drainage~ drains) List~RiskAssessment~
    }

    class InspectionService {
        +recordInspection(Inspection insp) long
        +getHistoryForDrain(long drainId) List~Inspection~
    }

    class MaintenanceService {
        +createWorkOrder(MaintenanceRecord rec) long
        +completeWorkOrder(long id, LocalDate date, DrainCondition post) void
    }

    Validatable <|.. Drainage
    RiskCalculable <|.. Drainage
    Validatable <|.. FloodIncident
    Validatable <|.. Inspection
    Validatable <|.. MaintenanceRecord

    AbstractGeoAsset <|-- Drainage
    AbstractGeoAsset <|-- FloodIncident
    Drainage <|-- PrimaryDrainage
    Drainage <|-- SecondaryDrainage
    Drainage <|-- TertiaryDrainage
    FloodIncident <|-- ZoneMappedFloodIncident
    FloodIncident <|-- LowLyingFloodIncident

    Drainage "1" --> "0..*" Inspection : inspected by
    Drainage "1" --> "0..*" MaintenanceRecord : maintained via
    Drainage "1" --> "0..*" RiskAssessment : scored in
    RiskAssessmentEngine --> RiskAssessment : produces
    RiskAssessmentEngine --> Drainage : evaluates
    InspectionService --> Inspection : manages
    MaintenanceService --> MaintenanceRecord : manages
```

---

## 3. Module Interaction Sequence Diagram (Record Inspection & Recompute DPS)

```mermaid
sequenceDiagram
    actor Inspector as Field Inspector
    participant UI as InspectionController (JavaFX)
    participant IS as InspectionService
    participant DB as DatabaseConnection / DAOs
    participant RE as RiskAssessmentEngine

    Inspector->>UI: Enter blockage, damage, condition & Save
    UI->>IS: recordInspection(inspection)
    IS->>IS: inspection.validate()
    IS->>DB: Begin Transaction
    IS->>DB: InspectionDao.save(inspection)
    IS->>DB: DrainageDao.updateConditionAndDate(drainId, condition, date)
    IS->>DB: Commit Transaction
    IS->>RE: assessDrain(drain, riskContext)
    RE->>RE: Normalize F, C, I, M, P and compute DPS
    RE->>DB: RiskAssessmentDao.save(assessment)
    IS-->>UI: Return saved Inspection + updated RiskAssessment
    UI-->>Inspector: Refresh Inspection History & Priority Badge
```

---

## 4. Package Structure (`src/main/java/com/floodguard/`)

| Package | Responsibility |
|---|---|
| `app` | `MainApp` (JavaFX lifecycle), `AppConfig` (reads external `db.properties` / environment variables), `RiskConfig` |
| `model` | `AbstractGeoAsset`, `Drainage` + 3 subclasses, `FloodIncident` + 2 subclasses, `Ward`, `Inspection`, `MaintenanceRecord`, `RiskAssessment`, `ImportLog`, enums |
| `model.contracts` | `RiskCalculable`, `Validatable`, `DataImportable<T>`, `ReportExportable` |
| `dao` | `DatabaseConnection`, `BaseDao<T>`, `WardDao`, `DrainageDao`, `FloodIncidentDao`, `InspectionDao`, `MaintenanceDao`, `RiskAssessmentDao`, `ImportLogDao` |
| `service` | `RiskAssessmentEngine`, `PriorityRankingService`, `InspectionService`, `MaintenanceService`, `DashboardService`, `ReportService` |
| `importer` | `DrainageKmlImporter`, `FloodKmlImporter`, `WardCensusCsvImporter`, `SpatialLinker`, `DataImportPipeline` |
| `controller` | JavaFX FXML controllers (`MainLayoutController`, `DashboardController`, `DrainageController`, `FloodController`, `InspectionController`, `RiskController`, `MaintenanceController`, `ReportController`) |
| `exception` | `FloodGuardException`, `DatabaseException`, `ValidationException`, `DataImportException`, `RiskCalculationException` |
| `util` | `GeoUtils` (Haversine distance & polyline length), `ValidationUtils`, `CsvExporter`, `PdfExporter` |

---

## 5. OOP Concepts Mapping (AAT Rubric Compliance)

| OOP Concept | Concrete Application in FLOODGUARD |
|---|---|
| **Classes & Objects** | `Drainage`, `FloodIncident`, `Ward`, `Inspection`, `MaintenanceRecord`, `RiskAssessment`, `RiskAssessmentEngine` |
| **Constructors** | Overloaded constructors for new unsaved entries vs. DB-hydrated records with IDs and timestamps |
| **Encapsulation** | Private fields with domain-validated setters/factory methods (`ValidationException` on invalid coordinates/lengths) |
| **Abstraction** | `AbstractGeoAsset`, `Drainage` abstract base class, `RiskCalculable` & `DataImportable<T>` interfaces |
| **Inheritance** | `PrimaryDrainage`/`SecondaryDrainage`/`TertiaryDrainage` extend `Drainage`; `ZoneMappedFloodIncident`/`LowLyingFloodIncident` extend `FloodIncident` |
| **Polymorphism** | `List<Drainage>` evaluated uniformly by `RiskAssessmentEngine` via `getHierarchyCriticalityScore()` and `RiskCalculable` |
| **Method Overloading** | `DrainageService.search(...)` overloaded by keyword vs. `(DrainType, DrainCondition, DataSourceType)` |
| **Method Overriding** | `validate()`, `getHierarchyCriticalityScore()`, `getSeverityMultiplier()`, `equals()`, `hashCode()`, `toString()` |
| **`static` & `final`** | `GeoUtils.EARTH_RADIUS_METERS` (`static final`), `RiskConfig` immutable weights, static factory/validation helpers |

---

## 6. Known Limitations & Design Boundaries

- **No Real-Time Hydrodynamics**: Scores reflect maintenance priority from static geometry, historical flood points, census exposure, and user-logged condition—not live water depth or rainfall forecasts.
- **Spatial Linking Uncertainty**: Because public drain KMLs lack ward numbers and explicit flood IDs, drain–flood links rely on configurable coordinate proximity (`<= 500 m`).
- **Historical Data Age**: Census data reflects 2011 boundaries (198 BBMP wards); public operational inspection histories are absent and must be user-entered or explicitly flagged as `SYNTHETIC_DEMO`.
