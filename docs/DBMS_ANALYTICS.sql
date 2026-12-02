-- FLOODGUARD DBMS Analytical Queries
-- Demonstrates Joins, Subqueries, Aggregations, Views, and Conditional Bucketing
USE floodguard_db;

-- 1. Top 15 Highest-Risk Drains with Ward & Flood Context (Multi-table INNER/LEFT JOIN + View)
SELECT
    d.drain_code,
    d.drain_type,
    COALESCE(w.ward_name, 'Unmapped') AS ward_name,
    COALESCE(w.zone_name, 'Unassigned') AS zone_name,
    d.current_condition,
    v.total_dps,
    v.priority_category,
    COUNT(f.incident_id) AS linked_floods
FROM v_latest_drain_risk v
INNER JOIN drainage_locations d ON d.drain_id = v.drain_id
LEFT JOIN wards w ON w.ward_num = d.ward_num
LEFT JOIN flood_incidents f ON f.linked_drain_id = d.drain_id
GROUP BY d.drain_id, d.drain_code, d.drain_type, w.ward_name, w.zone_name,
         d.current_condition, v.total_dps, v.priority_category
ORDER BY v.total_dps DESC
LIMIT 15;

-- 2. Ward-Level Risk Summary using the v_ward_risk_summary View (Aggregation + HAVING)
SELECT
    ward_num,
    ward_name,
    zone_name,
    population,
    total_drains,
    total_flood_incidents,
    high_critical_drains,
    avg_dps
FROM v_ward_risk_summary
WHERE total_flood_incidents > 0
ORDER BY high_critical_drains DESC, avg_dps DESC
LIMIT 20;

-- 3. Drains with Above-Average DPS in Their Own Drain Tier (Correlated Subquery)
SELECT
    d.drain_code,
    d.drain_type,
    v.total_dps,
    v.priority_category
FROM drainage_locations d
INNER JOIN v_latest_drain_risk v ON v.drain_id = d.drain_id
WHERE v.total_dps > (
    SELECT AVG(v2.total_dps)
    FROM v_latest_drain_risk v2
    INNER JOIN drainage_locations d2 ON d2.drain_id = v2.drain_id
    WHERE d2.drain_type = d.drain_type
)
ORDER BY v.total_dps DESC
LIMIT 25;

-- 4. Priority Breakdown by Drain Hierarchy Tier (GROUP BY + CASE Aggregation)
SELECT
    d.drain_type,
    COUNT(*) AS total_assessed,
    SUM(CASE WHEN v.priority_category = 'CRITICAL' THEN 1 ELSE 0 END) AS critical_cnt,
    SUM(CASE WHEN v.priority_category = 'HIGH' THEN 1 ELSE 0 END) AS high_cnt,
    SUM(CASE WHEN v.priority_category = 'MODERATE' THEN 1 ELSE 0 END) AS moderate_cnt,
    SUM(CASE WHEN v.priority_category = 'LOW' THEN 1 ELSE 0 END) AS low_cnt,
    ROUND(AVG(v.total_dps), 2) AS mean_dps
FROM drainage_locations d
INNER JOIN v_latest_drain_risk v ON v.drain_id = d.drain_id
GROUP BY d.drain_type
ORDER BY mean_dps DESC;

-- 5. Uninspected High-Priority Drains Needing Urgent Field Survey (Set Membership / NOT EXISTS)
SELECT
    d.drain_code,
    d.location_name,
    d.drain_type,
    v.total_dps,
    v.priority_category
FROM drainage_locations d
INNER JOIN v_latest_drain_risk v ON v.drain_id = d.drain_id
WHERE v.priority_category IN ('CRITICAL', 'HIGH')
  AND NOT EXISTS (
      SELECT 1 FROM inspections i
      WHERE i.drain_id = d.drain_id AND i.status = 'COMPLETED'
  )
ORDER BY v.total_dps DESC;

-- 6. Maintenance Cost & Pre/Post Condition Summary by Work Type
SELECT
    work_type,
    status,
    COUNT(*) AS work_orders,
    ROUND(COALESCE(SUM(cost_estimate), 0), 2) AS total_estimated_cost
FROM maintenance_records
GROUP BY work_type, status
ORDER BY work_type, status;
