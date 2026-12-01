package com.floodguard.importer;

import com.floodguard.exception.DataImportException;
import com.floodguard.model.Ward;
import com.floodguard.model.contracts.DataImportable;
import com.floodguard.model.enums.DataSourceType;
import com.floodguard.util.CsvUtils;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Imports BBMP 198-ward population census CSV and enriches records with Census 2011 HH-14
 * household drainage outlet percentages and optional BBMP zone mappings.
 */
public class WardCensusCsvImporter implements DataImportable<Ward> {

    private final Map<Integer, BigDecimal[]> hh14DrainageByWard = new HashMap<>();
    private final Map<Integer, String> zoneByWard = new HashMap<>();

    public WardCensusCsvImporter() {
    }

    /**
     * Loads Census 2011 Table HH-14 BBMP ward drainage percentages ({@code closed, open, no_drainage}).
     */
    public void loadHh14DrainageCsv(Path hh14CsvPath) {
        List<List<String>> rows = CsvUtils.readAll(hh14CsvPath);
        if (rows.isEmpty()) {
            throw new DataImportException("Empty HH-14 CSV file: " + hh14CsvPath);
        }
        List<String> header = rows.get(0);
        int areaIdx = findColumnIndex(header, "Area Name");
        int wardIdx = findColumnIndex(header, "Ward No");
        int closedIdx = findColumnIndex(header, "Waste water outlet connected to Closed drainage");
        int openIdx = findColumnIndex(header, "Waste water outlet connected to Open drainage");
        int noDrainIdx = findColumnIndex(header, "Waste water outlet connected to No drainage");

        for (int r = 1; r < rows.size(); r++) {
            List<String> row = rows.get(r);
            if (row.size() <= Math.max(noDrainIdx, areaIdx)) {
                continue;
            }
            String area = row.get(areaIdx);
            if (area == null || !area.contains("BBMP")) {
                continue;
            }
            Integer wardNum = parseIntOrNull(row.get(wardIdx));
            if (wardNum == null || wardNum < 1 || wardNum > 198) {
                continue;
            }
            BigDecimal closed = parseDecimalOrNull(row.get(closedIdx));
            BigDecimal open = parseDecimalOrNull(row.get(openIdx));
            BigDecimal noDrain = parseDecimalOrNull(row.get(noDrainIdx));
            hh14DrainageByWard.put(wardNum, new BigDecimal[] { closed, open, noDrain });
        }
    }

    /**
     * Supplies majority BBMP zone names per ward extracted from flood-location KML metadata.
     */
    public void setZoneMappings(Map<Integer, String> zoneMap) {
        zoneByWard.clear();
        if (zoneMap != null) {
            zoneByWard.putAll(zoneMap);
        }
    }

    @Override
    public ImportResult<Ward> importFromFile(Path wardPopulationCsvPath) {
        ImportResult<Ward> result = new ImportResult<>(wardPopulationCsvPath.getFileName().toString(), "WARD_CENSUS");
        List<List<String>> rows = CsvUtils.readAll(wardPopulationCsvPath);
        if (rows.size() < 2) {
            throw new DataImportException("Ward CSV has no data rows: " + wardPopulationCsvPath);
        }

        List<String> header = rows.get(0);
        int wardNumIdx = findColumnIndex(header, "Ward Num");
        int wardNameIdx = findColumnIndex(header, "Ward Name");
        int popIdx = findColumnIndex(header, "Population");
        int maleIdx = findColumnIndex(header, "Male");
        int femaleIdx = findColumnIndex(header, "Female");
        int acIdx = findColumnIndex(header, "Assembly constituency");

        Set<Integer> seenWards = new HashSet<>();
        for (int r = 1; r < rows.size(); r++) {
            List<String> row = rows.get(r);
            if (row.isEmpty() || (row.size() == 1 && row.get(0).isBlank())) {
                continue;
            }
            result.incrementTotalRead();

            Integer wardNum = parseIntOrNull(safeGet(row, wardNumIdx));
            String wardName = safeGet(row, wardNameIdx).trim();
            Integer pop = parseIntOrNull(safeGet(row, popIdx));

            if (wardNum == null || wardNum <= 0 || wardName.isBlank() || pop == null || pop < 0) {
                result.addQuarantined("row-" + (r + 1), "Invalid ward number, name, or population");
                continue;
            }
            if (!seenWards.add(wardNum)) {
                result.incrementDuplicate();
                continue;
            }

            Ward ward = new Ward();
            ward.setWardNum(wardNum);
            ward.setWardName(wardName);
            ward.setPopulation(pop);
            ward.setMalePopulation(parseIntOrNull(safeGet(row, maleIdx)));
            ward.setFemalePopulation(parseIntOrNull(safeGet(row, femaleIdx)));
            ward.setAssemblyConstituency(safeGet(row, acIdx).trim());
            ward.setZoneName(zoneByWard.get(wardNum));
            ward.setDataSource(DataSourceType.PUBLIC_DATASET);

            BigDecimal[] pcts = hh14DrainageByWard.get(wardNum);
            if (pcts != null) {
                ward.setClosedDrainPct(pcts[0]);
                ward.setOpenDrainPct(pcts[1]);
                ward.setNoDrainPct(pcts[2]);
            }
            result.addValid(ward);
        }
        return result;
    }

    private static int findColumnIndex(List<String> header, String name) {
        for (int i = 0; i < header.size(); i++) {
            if (name.equalsIgnoreCase(header.get(i).trim())) {
                return i;
            }
        }
        throw new DataImportException("Missing expected CSV column: " + name);
    }

    private static String safeGet(List<String> row, int idx) {
        return idx >= 0 && idx < row.size() && row.get(idx) != null ? row.get(idx) : "";
    }

    private static Integer parseIntOrNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static BigDecimal parseDecimalOrNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(raw.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
