# FLOODGUARD – Dataset Inventory & Data Dictionary

> **Phase**: Phase 0 – Project Audit and Research  
> **Raw Directory**: [data/raw/](file:///d:/AAT/FLOODGUARD/data/raw) (12 files observed; preserved unmodified)  
> **Coordinate System (all KMLs)**: WGS84 geographic coordinates (`longitude,latitude[,altitude]`).

---

## 1. Dataset Inventory Summary

| # | Filename | Format | Size | Records | Domain |
|---|---|---|---:|---:|---|
| 1 | `FLOOD PRONE LOCATIONS MAP.kml` | KML | 106,139 B | 200 | Flood-vulnerable points with BBMP Ward & Zone |
| 2 | `BBMP LOW LYING AREAS.kml` | KML | 22,370 B | 70 | Low-lying / flood-prone points |
| 3 | `MAP OF LOCATIONS VULNERABLE TO FLOODING IN BENGALURU URBAN.kml` | KML | 40,900 B | 129 | Vulnerable / low-lying points |
| 4 | `BENGALURU PRIMARY STORMWATER .kml` | KML | 494,239 B | 163 | Primary stormwater drain polylines |
| 5 | `BENGALURU SECONDARY STORMWATER.kml` | KML | 1,262,361 B | 870 | Secondary stormwater drain polylines |
| 6 | `BENGALURU TERTIARY STORMWATER.kml` | KML | 24,737,864 B | 5,806 | Tertiary stormwater drain polylines |
| 7 | `BENGALURU STORMWATER DRAIN MAP.kml` | KML | 27,465,279 B | 6,839 | Merged drain KML (Primary + Secondary + Tertiary) |
| 8 | `83390055-d933-420f-82b7-608e139336c2.csv` | CSV | 16,236 B | 198 | BBMP 198-ward Census 2011 population |
| 9 | `f00519ff-7932-4c94-ba8f-654978f1a03a.csv` | CSV | 495,686 B | 837 | Census 2011 HH-14 (Bangalore District, 145 columns) |
| 10 | `a7c8acc4-6540-4152-9fee-aa084baac188.csv` | CSV | 87,969 B | 837 | Census 2011 HH-14 household assets subset (16 columns) |
| 11 | `a9a3a14c-bf5f-4713-a970-c9f6fdb7506f.xlsx` | XLSX | 719,822 B | 843 rows | Census 2011 HH-14 raw Excel (Bangalore District) |
| 12 | `c654d156-e7c0-463b-84cd-c6a14edb7b19.xlsx` | XLSX | 895,995 B | 1,110 rows | Census 2011 HH-14 raw Excel (Bangalore Rural, Code `583`) |

*(Note: No PDF datasets are currently present in `data/raw/`.)*

---

## 2. Detailed Field Data Dictionary

### A. Flood & Low-Lying Location Datasets

#### 1. `FLOOD PRONE LOCATIONS MAP.kml` (Folder: `flood_vulnerable_locations`)
- **Geometry**: `Point` (200/200). Lat `[12.8675, 13.1103]`, Lon `[77.4781, 77.7468]`.
- **Ward Coverage**: 103 unique `WARDNO` values across 8 BBMP zones (`West`: 38, `South`: 34, `Mahadevapura`: 30, `RR Nagar`: 29, `East`: 28, `Bommanahalli`: 19, `Dasarahalli`: 11, `Yelahanka`: 11).

| Field | Type / Format | Example | Notes / Quality |
|---|---|---|---|
| `KGISFVLID` | Integer String | `"1"` | KGIS Flood Vulnerable Location ID |
| `OBJECTID` | Integer String | `"1"` | GIS object identifier |
| `LocationName` | String | `"Mantri Lake view Appartment Next to Talagattapura Lake"` | Present in all 200 records |
| `WARDNO` | Integer String | `"198"` | Directly joinable to BBMP Ward CSV (`Ward Num`) |
| `WARD_NAME` | String | `"Hemmigepura"` | Ward name |
| `ZONE` | String | `"RR Nagar"` | BBMP administrative zone |
| `coordinates` | `lon,lat` | `77.5324350003062,12.867499000001` | WGS84 point |

#### 2. `BBMP LOW LYING AREAS.kml` (Folder: `flood_prone_locations`)
- **Geometry**: `Point` (70/70). Lat `[12.8710, 13.0484]`, Lon `[77.4827, 77.6823]`.

| Field | Type / Format | Example | Notes |
|---|---|---|---|
| `name` | String | `"Bhadrappa layout"` | Present in all 70 records |
| `OBJECTID` | Integer String | `"1"` | GIS object identifier |
| `coordinates` | `lon,lat` | `77.5760195323719,13.0484082909097` | WGS84 point; no ward or zone columns |

#### 3. `MAP OF LOCATIONS VULNERABLE TO FLOODING IN BENGALURU URBAN.kml` (Folder: `lowlying_locations`)
- **Geometry**: `Point` (129/129). Lat `[12.8578, 13.1073]`, Lon `[77.4820, 77.7632]`.

| Field | Type / Format | Example | Notes |
|---|---|---|---|
| `name` | String | `"Gurudarshan Layout,Near Doddabommasandra"` | Present in all 129 records |
| `OBJECTID` | Integer String | `"1"` | GIS object identifier |
| `coordinates` | `lon,lat` | `77.5593241390377,13.0715371271425` | WGS84 point; no ward or zone columns |

---

### B. Stormwater Drainage Datasets

#### 4–7. `BENGALURU STORMWATER DRAIN MAP.kml` (Merged) & Individual Layer KMLs
- **Relationship**: `BENGALURU STORMWATER DRAIN MAP.kml` (`Folder: merged`, 6,839 placemarks) is the exact union of:
  - `BENGALURU PRIMARY STORMWATER .kml`: **163** `MultiGeometry` placemarks (`Type = Primary`).
  - `BENGALURU SECONDARY STORMWATER.kml`: **870** `MultiGeometry` placemarks (`Type = Secondary`).
  - `BENGALURU TERTIARY STORMWATER.kml`: **5,806** placemarks (5,794 `LineString`, 8 `MultiGeometry`, 4 `LinearRing`) (`Type = Tertiary`).
- **Bounds**: Lat `[12.8394, 13.1383]`, Lon `[77.4607, 77.7781]`.

| Field | Source Layers | Example | Notes & Anomalies |
|---|---|---|---|
| `Type` | Merged KML | `"Primary"`, `"Secondary"`, `"Tertiary"` | Contains trailing newline (`"Primary\n"`), requires `.trim()` |
| `OBJECTID` / `OBJECTID_1` | All drain KMLs | `"1"` | Unique only within layer, not globally unique across Primary/Secondary/Tertiary |
| `Length` | All drain KMLs | `"7.53637565"` (Primary) / `"1.505e-05"` (Secondary) | **Inconsistent units**: km in some rows, degrees in others |
| `SHAPE_Leng` / `Shape.STLength()` / `Shape_STLength__` | All drain KMLs | `"7536.37574677"` / `"0.01507481"` | **Inconsistent units**: meters in most rows, degrees in some Secondary rows |
| `Bengaluru_GIS.DBO.SWD_Secondary.area` | Secondary | `"0.01507481"` | GIS artifact field |
| `Layer`, `Entity`, `Color`, `Elevation`, `LineWt`, `Linetype`, `RefName`, `FID_` | Tertiary | `"Line_Water"`, `"LWPolyline"` | CAD export metadata |
| `path` | Merged KML | `D:/OpenCity/.../Bangalore_SWD_Primary-appended.kml...` | Original OpenCity/KSRSAC layer provenance |
| `name` | All drain KMLs | *(absent)* | **Missing in all 6,839 records**; deterministic code required (e.g., `SWD-PRI-0001`) |
| `coordinates` | Geometry | `77.53348...,12.83969...,0 ...` | WGS84 polyline vertices; 4 Tertiary placemarks use `<LinearRing>` |

---

### C. Census & Demographic Datasets

#### 8. `83390055-d933-420f-82b7-608e139336c2.csv` (198 BBMP Wards)
- **Completeness**: 198 data rows, 198 unique `Ward Num` (`1`–`198`), **0 empty cells**. Population range: `21,171` to `95,368`.

| Column | Type | Example | Purpose in FLOODGUARD |
|---|---|---|---|
| `Ward Num` | Integer | `1` | Primary join key with `FLOOD PRONE LOCATIONS MAP.kml` (`WARDNO`) |
| `Ward Name` | String | `Kempegowda Ward` | Display & ward summary |
| `Population` | Integer | `34783` | Population exposure indicator ($P$) |
| `Male`, `Female` | Integer | `18197`, `16586` | Demographic metadata |
| `SC Population`, `SC male`, `SC Female`, `ST Population`, `ST Male`, `ST Female` | Integer | `2816`, ... | Demographic census attributes |
| `Assembly constituency` | String | `150-YELAHANKA` | Administrative grouping |

#### 9. `f00519ff-7932-4c94-ba8f-654978f1a03a.csv` (Census 2011 Table HH-14, Bangalore District)
- **Scope**: 837 rows across `District Code = 572` (Bangalore), including 1 aggregate BBMP row (`Ward No = 0`, `BBMP (M Corp. + OG)`) and 208 BBMP ward-level rows (`Ward No` `1`–`209`). Values are percentages of households.
- **Key Columns for Drainage Analysis**:
  - Identifiers: `District Code`, `District Name`, `Tehsil Name`, `Ward No`, `Area Name`, `Rural/Urban/Total\nUrban`.
  - Drainage & Sanitation indicators: `Waste water outlet connected to Closed drainage`, `Waste water outlet connected to Open drainage`, `Waste water outlet connected to No drainage`, `Type of structure of census house - Permanent`, `Semi-Permanent`, `Total Temporary`, `HH condition - Good / Livable / Dilapidated`.

#### 10–12. Supporting Census Files
- `a7c8acc4-6540-4152-9fee-aa084baac188.csv` (837 rows, 16 columns): Household asset percentages subset (TV, computer, phone, vehicles) for Bangalore District.
- `a9a3a14c-bf5f-4713-a970-c9f6fdb7506f.xlsx` (843 rows): Raw multi-header Excel source of Census 2011 HH-14 for Bangalore District.
- `c654d156-e7c0-463b-84cd-c6a14edb7b19.xlsx` (1,110 rows): Raw Census 2011 HH-14 for **Bangalore Rural** (`District Code = 583`), outside BBMP limits.

---

## 3. Dataset Joinability & Missing Data Policy

1. **Direct Key Joins**:
   - `FLOOD PRONE LOCATIONS MAP.kml` (`WARDNO`) ↔ `83390055-...csv` (`Ward Num`) — 103 flood-affected wards matched directly.
   - `83390055-...csv` (`Ward Num` `1..198`) ↔ `f00519ff-...csv` (`Ward No` `1..198` for BBMP rows) — provides household drainage outlet % (`Closed`, `Open`, `No drainage`).
2. **Spatial Joins (Inferred)**:
   - Drain polylines (`BENGALURU STORMWATER DRAIN MAP.kml`) contain **no ward column** and **no flood foreign key**.
   - During Phase 3, flood points will be linked to nearest drain segments via Haversine point-to-segment distance within a configurable radius, storing `link_distance_m` and marking the relationship as proximity-inferred.
3. **Missing Operational Data Policy**:
   - Public datasets contain **no inspection dates, blockage levels, drain widths, structural condition, or maintenance records**.
   - Every record in the database will carry a `data_source` provenance tag:
     - `PUBLIC_DATASET` (imported from `data/raw/`)
     - `MANUAL_ENTRY` (entered by user via JavaFX UI)
     - `SYNTHETIC_DEMO` (explicitly labeled demonstration/test records, never presented as actual BBMP records)
