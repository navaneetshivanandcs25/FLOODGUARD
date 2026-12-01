package com.floodguard.importer;

import com.floodguard.model.DrainageRecord;
import com.floodguard.model.FloodIncidentRecord;
import com.floodguard.model.enums.DrainType;
import com.floodguard.util.CsvUtils;
import com.floodguard.util.GeoUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests verifying Phase 3 geospatial utilities, RFC-4180 CSV parsing, KML validation,
 * quarantine behavior, deduplication, and spatial proximity linking.
 */
class DataImportTest {

    @TempDir
    Path tempDir;

    @Test
    void testGeoUtilsDistanceAndBounds() {
        double d = GeoUtils.haversineMeters(12.9716, 77.5946, 12.9761, 77.5946);
        assertEquals(500.0, d, 5.0);
        assertTrue(GeoUtils.isWithinBengaluruBounds(12.9716, 77.5946));
        assertFalse(GeoUtils.isWithinBengaluruBounds(19.0760, 72.8777)); // Mumbai outside bounds
    }

    @Test
    void testCsvUtilsMultilineQuotedHeader() throws IOException {
        Path csv = tempDir.resolve("sample.csv");
        Files.writeString(csv, "\uFEFF\"Ward No\",\"Rural/Urban/Total\nUrban\",Area\n1,Urban,\"BBMP, Ward 1\"\n");
        List<List<String>> rows = CsvUtils.readAll(csv);
        assertEquals(2, rows.size());
        assertEquals("Ward No", rows.get(0).get(0));
        assertEquals("Rural/Urban/Total\nUrban", rows.get(0).get(1));
        assertEquals("BBMP, Ward 1", rows.get(1).get(2));
    }

    @Test
    void testDrainageKmlQuarantinesDegenerateAndOutOfBounds() throws IOException {
        Path kml = tempDir.resolve("drains.kml");
        Files.writeString(kml, """
            <?xml version="1.0" encoding="UTF-8"?>
            <kml xmlns="http://www.opengis.net/kml/2.2"><Document>
              <Placemark>
                <ExtendedData><SchemaData>
                  <SimpleData name="OBJECTID">1</SimpleData>
                  <SimpleData name="Type">Primary\n</SimpleData>
                </SchemaData></ExtendedData>
                <LineString><coordinates>77.5900,12.9700,0 77.5950,12.9700,0</coordinates></LineString>
              </Placemark>
              <Placemark>
                <ExtendedData><SchemaData>
                  <SimpleData name="OBJECTID">2</SimpleData>
                  <SimpleData name="Type">Tertiary</SimpleData>
                </SchemaData></ExtendedData>
                <LineString><coordinates>77.5900,12.9700,0 77.5900,12.9700,0</coordinates></LineString>
              </Placemark>
              <Placemark>
                <ExtendedData><SchemaData>
                  <SimpleData name="OBJECTID">3</SimpleData>
                  <SimpleData name="Type">Secondary</SimpleData>
                </SchemaData></ExtendedData>
                <LineString><coordinates>72.8777,19.0760,0 72.8800,19.0760,0</coordinates></LineString>
              </Placemark>
            </Document></kml>
            """);

        DrainageKmlImporter importer = new DrainageKmlImporter();
        ImportResult<DrainageRecord> res = importer.importFromFile(kml);

        assertEquals(3, res.getTotalRead());
        assertEquals(1, res.getValidRecords().size());
        assertEquals(2, res.getInvalidCount());
        assertEquals("SWD-PRI-0001", res.getValidRecords().get(0).getDrainCode());
        assertEquals(DrainType.PRIMARY, res.getValidRecords().get(0).getDrainType());
        assertTrue(res.getValidRecords().get(0).getComputedLengthMeters() > 400.0);
    }

    @Test
    void testFloodKmlDeduplicationAndSpatialLinking() throws IOException {
        Path kml = tempDir.resolve("floods.kml");
        Files.writeString(kml, """
            <?xml version="1.0" encoding="UTF-8"?>
            <kml xmlns="http://www.opengis.net/kml/2.2"><Document>
              <Placemark>
                <ExtendedData><SchemaData>
                  <SimpleData name="KGISFVLID">10</SimpleData>
                  <SimpleData name="LocationName">Silk Board Junction</SimpleData>
                  <SimpleData name="WARDNO">174</SimpleData>
                  <SimpleData name="ZONE">Bommanahalli</SimpleData>
                </SchemaData></ExtendedData>
                <Point><coordinates>77.6227,12.9177</coordinates></Point>
              </Placemark>
              <Placemark>
                <ExtendedData><SchemaData>
                  <SimpleData name="KGISFVLID">11</SimpleData>
                  <SimpleData name="LocationName">Silk Board Junction</SimpleData>
                  <SimpleData name="WARDNO">174</SimpleData>
                  <SimpleData name="ZONE">Bommanahalli</SimpleData>
                </SchemaData></ExtendedData>
                <Point><coordinates>77.62271,12.91771</coordinates></Point>
              </Placemark>
            </Document></kml>
            """);

        FloodKmlImporter importer = new FloodKmlImporter();
        ImportResult<FloodIncidentRecord> res = importer.importFromFile(kml);

        assertEquals(2, res.getTotalRead());
        assertEquals(1, res.getValidRecords().size());
        assertEquals(1, res.getDuplicateCount());

        DrainageRecord drain = new DrainageRecord();
        drain.setDrainId(42L);
        drain.setDrainCode("SWD-PRI-0042");
        drain.setCentroidLat(12.9180);
        drain.setCentroidLon(77.6230);
        drain.setDescription("Imported");

        int linked = new SpatialLinker().linkFloodsToDrains(
            res.getValidRecords(), List.of(drain), Map.of("SWD-PRI-0042", List.of(new double[]{12.9180, 77.6230})));
        assertEquals(1, linked);
        assertEquals(42L, res.getValidRecords().get(0).getLinkedDrainId());
        assertEquals(174, drain.getWardNum());
    }
}
