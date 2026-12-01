package com.floodguard.importer;

import com.floodguard.exception.DataImportException;
import com.floodguard.model.FloodIncidentRecord;
import com.floodguard.model.contracts.DataImportable;
import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.IncidentCategory;
import com.floodguard.model.enums.SeverityLevel;
import com.floodguard.util.GeoUtils;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * StAX KML importer for Bengaluru flood-prone and low-lying location datasets.
 * Supports cross-file deduplication when importing multiple KML layers sequentially.
 */
public class FloodKmlImporter implements DataImportable<FloodIncidentRecord> {

    private static final double DUPLICATE_NAME_RADIUS_METERS = 50.0;
    private static final double DUPLICATE_EXACT_RADIUS_METERS = 15.0;

    private final List<FloodIncidentRecord> acceptedSoFar = new ArrayList<>();

    public void resetDeduplicationState() {
        acceptedSoFar.clear();
    }

    /**
     * Extracts majority BBMP zone name per ward number from {@code FLOOD PRONE LOCATIONS MAP.kml}.
     */
    public Map<Integer, String> extractWardZoneMap(Path kmlPath) {
        Map<Integer, Map<String, Integer>> counts = new HashMap<>();
        ImportResult<FloodIncidentRecord> temp = parseSingleFile(kmlPath, false);
        for (FloodIncidentRecord r : temp.getValidRecords()) {
            if (r.getWardNum() != null && r.getZoneName() != null && !r.getZoneName().isBlank()) {
                counts.computeIfAbsent(r.getWardNum(), k -> new HashMap<>())
                    .merge(r.getZoneName(), 1, Integer::sum);
            }
        }
        Map<Integer, String> result = new HashMap<>();
        for (Map.Entry<Integer, Map<String, Integer>> entry : counts.entrySet()) {
            String bestZone = entry.getValue().entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse(null);
            if (bestZone != null) {
                result.put(entry.getKey(), bestZone);
            }
        }
        return result;
    }

    @Override
    public ImportResult<FloodIncidentRecord> importFromFile(Path kmlPath) {
        return parseSingleFile(kmlPath, true);
    }

    private ImportResult<FloodIncidentRecord> parseSingleFile(Path kmlPath, boolean deduplicate) {
        String sourceFile = kmlPath.getFileName().toString();
        ImportResult<FloodIncidentRecord> result = new ImportResult<>(sourceFile, "FLOOD_KML");

        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);

        try (InputStream in = Files.newInputStream(kmlPath)) {
            XMLStreamReader reader = factory.createXMLStreamReader(in, "UTF-8");
            String name = null;
            String coords = null;
            Map<String, String> attrs = null;
            String attrKey = null;
            StringBuilder textBuf = new StringBuilder();
            boolean capture = false;

            while (reader.hasNext()) {
                int ev = reader.next();
                if (ev == XMLStreamConstants.START_ELEMENT) {
                    String tag = reader.getLocalName();
                    if ("Placemark".equals(tag)) {
                        name = null;
                        coords = null;
                        attrs = new HashMap<>();
                    } else if (attrs != null) {
                        if ("SimpleData".equals(tag)) {
                            attrKey = reader.getAttributeValue(null, "name");
                            textBuf.setLength(0);
                            capture = true;
                        } else if ("Data".equals(tag)) {
                            attrKey = reader.getAttributeValue(null, "name");
                        } else if ("value".equals(tag) || "name".equals(tag) || "coordinates".equals(tag)) {
                            textBuf.setLength(0);
                            capture = true;
                        }
                    }
                } else if (ev == XMLStreamConstants.CHARACTERS || ev == XMLStreamConstants.CDATA) {
                    if (capture) {
                        textBuf.append(reader.getText());
                    }
                } else if (ev == XMLStreamConstants.END_ELEMENT) {
                    String tag = reader.getLocalName();
                    if (attrs != null) {
                        if ("SimpleData".equals(tag) && attrKey != null) {
                            attrs.put(attrKey, textBuf.toString().trim());
                            attrKey = null;
                            capture = false;
                        } else if ("value".equals(tag) && attrKey != null) {
                            attrs.put(attrKey, textBuf.toString().trim());
                            attrKey = null;
                            capture = false;
                        } else if ("name".equals(tag)) {
                            name = textBuf.toString().trim();
                            capture = false;
                        } else if ("coordinates".equals(tag)) {
                            coords = textBuf.toString().trim();
                            capture = false;
                        } else if ("Placemark".equals(tag)) {
                            processFloodPlacemark(sourceFile, name, coords, attrs, result, deduplicate);
                            attrs = null;
                        }
                    }
                }
            }
            return result;
        } catch (IOException | XMLStreamException ex) {
            throw new DataImportException("Failed to parse flood KML: " + kmlPath, ex);
        }
    }

    private void processFloodPlacemark(String sourceFile, String tagName, String coords,
                                       Map<String, String> attrs, ImportResult<FloodIncidentRecord> result,
                                       boolean deduplicate) {
        result.incrementTotalRead();

        String locationName = attrs.getOrDefault("LocationName", tagName);
        if (locationName == null || locationName.isBlank()) {
            result.addQuarantined("OBJECTID=" + attrs.get("OBJECTID"), "Missing flood location name");
            return;
        }
        if (coords == null || coords.isBlank()) {
            result.addQuarantined(locationName, "Missing coordinates");
            return;
        }

        String[] parts = coords.trim().split("\\s+")[0].split(",");
        if (parts.length < 2) {
            result.addQuarantined(locationName, "Malformed coordinate tuple: " + coords);
            return;
        }

        double lon;
        double lat;
        try {
            lon = Double.parseDouble(parts[0]);
            lat = Double.parseDouble(parts[1]);
        } catch (NumberFormatException ex) {
            result.addQuarantined(locationName, "Non-numeric coordinate tuple: " + coords);
            return;
        }

        if (!GeoUtils.isWithinBengaluruBounds(lat, lon)) {
            result.addQuarantined(locationName,
                String.format(Locale.ROOT, "Coordinates out of Bengaluru bounds (%.6f, %.6f)", lat, lon));
            return;
        }

        if (deduplicate && isDuplicate(locationName, lat, lon)) {
            result.incrementDuplicate();
            return;
        }

        FloodIncidentRecord rec = new FloodIncidentRecord();
        rec.setExternalId(parseIntOrNull(attrs.getOrDefault("KGISFVLID", attrs.get("OBJECTID"))));
        rec.setLocationName(locationName.trim());
        Integer wardNum = parseIntOrNull(attrs.get("WARDNO"));
        if (wardNum != null && wardNum >= 1 && wardNum <= 198) {
            rec.setWardNum(wardNum);
        }
        String zone = attrs.get("ZONE");
        rec.setZoneName(zone != null && !zone.isBlank() ? zone.trim() : null);
        rec.setLatitude(lat);
        rec.setLongitude(lon);
        rec.setSeverityLevel(SeverityLevel.UNKNOWN);
        rec.setIncidentCategory(inferCategory(sourceFile, locationName));
        rec.setSourceFile(sourceFile);
        rec.setDataSource(DataSourceType.PUBLIC_DATASET);
        rec.setNotes("Imported from public KML layer (" + sourceFile + ")");

        if (deduplicate) {
            acceptedSoFar.add(rec);
        }
        result.addValid(rec);
    }

    private boolean isDuplicate(String locationName, double lat, double lon) {
        String normalized = normalizeName(locationName);
        for (FloodIncidentRecord existing : acceptedSoFar) {
            double dist = GeoUtils.haversineMeters(lat, lon, existing.getLatitude(), existing.getLongitude());
            if (dist <= DUPLICATE_EXACT_RADIUS_METERS) {
                return true;
            }
            if (dist <= DUPLICATE_NAME_RADIUS_METERS && normalizeName(existing.getLocationName()).equals(normalized)) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeName(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static IncidentCategory inferCategory(String sourceFile, String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.contains("lake") || lower.contains("tank") || lower.contains("kere")) {
            return IncidentCategory.LAKE_OVERFLOW;
        }
        if (lower.contains("road") || lower.contains("junction") || lower.contains("circle")
            || lower.contains("underpass") || lower.contains("flyover") || lower.contains("cross")) {
            return IncidentCategory.ROAD_FLOOD;
        }
        if (sourceFile.toLowerCase(Locale.ROOT).contains("low lying")) {
            return IncidentCategory.LOW_LYING;
        }
        return IncidentCategory.GENERAL;
    }

    private static Integer parseIntOrNull(String val) {
        if (val == null || val.isBlank()) {
            return null;
        }
        try {
            return Integer.parseInt(val.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
