package com.floodguard.importer;

import com.floodguard.exception.DataImportException;
import com.floodguard.model.DrainageRecord;
import com.floodguard.model.contracts.DataImportable;
import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.DrainCondition;
import com.floodguard.model.enums.DrainType;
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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Streaming StAX KML importer for Bengaluru stormwater drains.
 * Handles LineString, MultiGeometry, and LinearRing tags without loading the 27.5 MB XML DOM into memory.
 */
public class DrainageKmlImporter implements DataImportable<DrainageRecord> {

    private final Map<String, List<double[]>> sampledVerticesByDrainCode = new HashMap<>();

    @Override
    public ImportResult<DrainageRecord> importFromFile(Path kmlPath) {
        sampledVerticesByDrainCode.clear();
        ImportResult<DrainageRecord> result = new ImportResult<>(kmlPath.getFileName().toString(), "DRAIN_KML");
        Set<String> seenDrainCodes = new HashSet<>();

        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);

        try (InputStream in = Files.newInputStream(kmlPath)) {
            XMLStreamReader reader = factory.createXMLStreamReader(in, "UTF-8");
            PlacemarkState current = null;
            String currentSimpleDataName = null;
            StringBuilder textBuf = new StringBuilder();
            boolean captureText = false;

            while (reader.hasNext()) {
                int event = reader.next();
                if (event == XMLStreamConstants.START_ELEMENT) {
                    String tag = reader.getLocalName();
                    if ("Placemark".equals(tag)) {
                        current = new PlacemarkState();
                    } else if (current != null) {
                        if ("SimpleData".equals(tag)) {
                            currentSimpleDataName = reader.getAttributeValue(null, "name");
                            textBuf.setLength(0);
                            captureText = true;
                        } else if ("Data".equals(tag)) {
                            currentSimpleDataName = reader.getAttributeValue(null, "name");
                        } else if ("value".equals(tag) || "name".equals(tag) || "coordinates".equals(tag)) {
                            textBuf.setLength(0);
                            captureText = true;
                        } else if ("LineString".equals(tag) || "MultiGeometry".equals(tag) || "LinearRing".equals(tag)) {
                            if (current.geometryType == null || "MultiGeometry".equals(tag)) {
                                current.geometryType = tag;
                            }
                        }
                    }
                } else if (event == XMLStreamConstants.CHARACTERS || event == XMLStreamConstants.CDATA) {
                    if (captureText) {
                        textBuf.append(reader.getText());
                    }
                } else if (event == XMLStreamConstants.END_ELEMENT) {
                    String tag = reader.getLocalName();
                    if (current != null) {
                        if ("SimpleData".equals(tag)) {
                            current.attributes.put(currentSimpleDataName, textBuf.toString().trim());
                            currentSimpleDataName = null;
                            captureText = false;
                        } else if ("value".equals(tag) && currentSimpleDataName != null) {
                            current.attributes.put(currentSimpleDataName, textBuf.toString().trim());
                            currentSimpleDataName = null;
                            captureText = false;
                        } else if ("name".equals(tag)) {
                            current.name = textBuf.toString().trim();
                            captureText = false;
                        } else if ("coordinates".equals(tag)) {
                            current.coordinateBlocks.add(textBuf.toString().trim());
                            captureText = false;
                        } else if ("Placemark".equals(tag)) {
                            processPlacemark(current, result, seenDrainCodes);
                            current = null;
                        }
                    }
                }
            }
            return result;
        } catch (IOException | XMLStreamException ex) {
            throw new DataImportException("Failed to stream-parse drain KML: " + kmlPath, ex);
        }
    }

    /**
     * Returns lightweight sampled vertices keyed by {@code drainCode} for accurate spatial linking during import.
     */
    public Map<String, List<double[]>> getSampledVerticesByDrainCode() {
        return sampledVerticesByDrainCode;
    }

    private void processPlacemark(PlacemarkState pm, ImportResult<DrainageRecord> result, Set<String> seenCodes) {
        result.incrementTotalRead();

        String rawType = pm.attributes.get("Type");
        DrainType drainType = parseDrainType(rawType);
        Integer objectId = parseIntOrNull(pm.attributes.get("OBJECTID"));
        if (drainType == null || objectId == null) {
            result.addQuarantined("OBJECTID=" + pm.attributes.get("OBJECTID"),
                "Missing or unrecognized drain Type/OBJECTID: " + rawType);
            return;
        }

        String drainCode = formatDrainCode(drainType, objectId);
        if (!seenCodes.add(drainCode)) {
            result.incrementDuplicate();
            return;
        }

        List<List<double[]>> parsedParts = new ArrayList<>();
        int totalVertices = 0;
        for (String block : pm.coordinateBlocks) {
            List<double[]> part = parseCoordinateBlock(block);
            if (!part.isEmpty()) {
                parsedParts.add(part);
                totalVertices += part.size();
            }
        }

        if (parsedParts.isEmpty()) {
            result.addQuarantined(drainCode, "Empty or unparseable geometry coordinates");
            return;
        }

        double totalLengthMeters = 0.0;
        double sumLat = 0.0;
        double sumLon = 0.0;
        double minLat = Double.MAX_VALUE;
        double maxLat = -Double.MAX_VALUE;
        double minLon = Double.MAX_VALUE;
        double maxLon = -Double.MAX_VALUE;

        for (List<double[]> part : parsedParts) {
            totalLengthMeters += GeoUtils.polylineLengthMeters(part);
            for (double[] pt : part) {
                sumLat += pt[0];
                sumLon += pt[1];
                minLat = Math.min(minLat, pt[0]);
                maxLat = Math.max(maxLat, pt[0]);
                minLon = Math.min(minLon, pt[1]);
                maxLon = Math.max(maxLon, pt[1]);
            }
        }

        double centroidLat = sumLat / totalVertices;
        double centroidLon = sumLon / totalVertices;

        if (!GeoUtils.isWithinBengaluruBounds(centroidLat, centroidLon)) {
            result.addQuarantined(drainCode,
                String.format(Locale.ROOT, "Centroid out of Bengaluru bounds (%.6f, %.6f)", centroidLat, centroidLon));
            return;
        }
        if (totalLengthMeters <= 0.0) {
            result.addQuarantined(drainCode, "Zero computed length (degenerate geometry with " + totalVertices + " vertices)");
            return;
        }

        double[] firstPt = parsedParts.get(0).get(0);
        List<double[]> lastPart = parsedParts.get(parsedParts.size() - 1);
        double[] lastPt = lastPart.get(lastPart.size() - 1);

        DrainageRecord rec = new DrainageRecord();
        rec.setDrainCode(drainCode);
        rec.setExternalObjectId(objectId);
        rec.setDrainType(drainType);
        rec.setLocationName(pm.name != null && !pm.name.isBlank()
            ? pm.name
            : buildSyntheticLabel(drainType, objectId, centroidLat, centroidLon));
        rec.setCentroidLat(centroidLat);
        rec.setCentroidLon(centroidLon);
        rec.setComputedLengthMeters(Math.round(totalLengthMeters * 100.0) / 100.0);
        rec.setRawLengthValue(parseDoubleOrNull(pm.attributes.getOrDefault("SHAPE_Leng", pm.attributes.get("Shape_Leng"))));
        rec.setGeometryType(pm.geometryType == null ? "LineString" : pm.geometryType);
        rec.setGeometrySummary(String.format(Locale.ROOT,
            "parts=%d; vertices=%d; start=(%.5f,%.5f); end=(%.5f,%.5f); bbox=[%.5f..%.5f, %.5f..%.5f]",
            parsedParts.size(), totalVertices, firstPt[0], firstPt[1], lastPt[0], lastPt[1],
            minLat, maxLat, minLon, maxLon));
        rec.setCurrentCondition(DrainCondition.UNINSPECTED);
        rec.setDescription("Imported from " + result.getSourceFile() + " (layer="
            + pm.attributes.getOrDefault("Layer", drainType.name()) + ")");
        rec.setDataSource(DataSourceType.PUBLIC_DATASET);

        sampledVerticesByDrainCode.put(drainCode, sampleVertices(parsedParts, 25));
        result.addValid(rec);
    }

    private static List<double[]> sampleVertices(List<List<double[]>> parts, int maxSamples) {
        List<double[]> all = new ArrayList<>();
        for (List<double[]> part : parts) {
            all.addAll(part);
        }
        if (all.size() <= maxSamples) {
            return all;
        }
        List<double[]> sampled = new ArrayList<>(maxSamples);
        int step = Math.max(1, all.size() / maxSamples);
        for (int i = 0; i < all.size(); i += step) {
            sampled.add(all.get(i));
        }
        sampled.add(all.get(all.size() - 1));
        return sampled;
    }

    private static List<double[]> parseCoordinateBlock(String block) {
        List<double[]> pts = new ArrayList<>();
        if (block == null || block.isBlank()) {
            return pts;
        }
        String[] tokens = block.trim().split("\\s+");
        for (String token : tokens) {
            String[] parts = token.split(",");
            if (parts.length >= 2) {
                try {
                    double lon = Double.parseDouble(parts[0]);
                    double lat = Double.parseDouble(parts[1]);
                    if (GeoUtils.isValidWgs84(lat, lon)) {
                        pts.add(new double[] { lat, lon });
                    }
                } catch (NumberFormatException ignored) {
                    // Skip malformed coordinate token
                }
            }
        }
        return pts;
    }

    private static DrainType parseDrainType(String raw) {
        if (raw == null) {
            return null;
        }
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "PRIMARY" -> DrainType.PRIMARY;
            case "SECONDARY" -> DrainType.SECONDARY;
            case "TERTIARY" -> DrainType.TERTIARY;
            default -> null;
        };
    }

    private static String formatDrainCode(DrainType type, int objectId) {
        String prefix = switch (type) {
            case PRIMARY -> "PRI";
            case SECONDARY -> "SEC";
            case TERTIARY -> "TER";
        };
        return String.format(Locale.ROOT, "SWD-%s-%04d", prefix, objectId);
    }

    private static String buildSyntheticLabel(DrainType type, int objectId, double lat, double lon) {
        return String.format(Locale.ROOT, "%s Drain #%d (%.4f, %.4f)", type.name(), objectId, lat, lon);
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

    private static Double parseDoubleOrNull(String val) {
        if (val == null || val.isBlank()) {
            return null;
        }
        try {
            return Double.parseDouble(val.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static final class PlacemarkState {
        String name;
        String geometryType;
        final Map<String, String> attributes = new HashMap<>();
        final List<String> coordinateBlocks = new ArrayList<>();
    }
}
