# FLOODGUARD – Data Import & Validation Report

- **Generated At**: 2026-11-30T23:27:10.249899100
- **Raw Source Directory**: `data/raw/` (preserved unmodified)
- **Provenance Tag**: `PUBLIC_DATASET`

## Summary Counts
| Dataset | Total Read | Valid / Staged | Inserted (New DB Rows) | Duplicates Skipped | Quarantined (Invalid) |
|---|---:|---:|---:|---:|---:|
| BBMP Wards (`83390055-d933-420f-82b7-608e139336c2.csv` + `f00519ff-7932-4c94-ba8f-654978f1a03a.csv`) | 198 | 198 | 198 (upserted) | 0 | 0 |
| Stormwater Drains (`BENGALURU STORMWATER DRAIN MAP.kml`) | 6839 | 6839 | 0 | 6839 | 0 |
| Flood Locations (3 KML Layers) | 399 | 390 | 0 | 398 | 1 |

## Spatial Proximity Linking
- Threshold radius: **500 meters** (WGS84 Haversine distance to drain centroid/sampled vertices)
- Flood points linked to nearest drain in this run: **0**

## Quarantined Records
See `quarantined_records.csv` (1 item(s) logged with exact reasons; never silently dropped).
