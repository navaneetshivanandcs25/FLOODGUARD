package com.floodguard.util;

import com.floodguard.exception.DataImportException;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * RFC-4180 compliant CSV reader and writer supporting UTF-8 BOM, quoted commas, and multiline headers.
 */
public final class CsvUtils {

    private CsvUtils() {
    }

    /**
     * Reads all records from a UTF-8 CSV file, preserving multiline quoted values and stripping UTF-8 BOM.
     */
    public static List<List<String>> readAll(Path path) {
        List<List<String>> records = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            List<String> currentRow = new ArrayList<>();
            StringBuilder field = new StringBuilder();
            boolean inQuotes = false;
            boolean firstChar = true;
            int ch;

            while ((ch = reader.read()) != -1) {
                char c = (char) ch;
                if (firstChar) {
                    firstChar = false;
                    if (c == '\uFEFF') {
                        continue;
                    }
                }

                if (inQuotes) {
                    if (c == '"') {
                        reader.mark(1);
                        int next = reader.read();
                        if (next == '"') {
                            field.append('"');
                        } else {
                            inQuotes = false;
                            if (next != -1) {
                                reader.reset();
                            }
                        }
                    } else {
                        field.append(c);
                    }
                } else {
                    if (c == '"') {
                        inQuotes = true;
                    } else if (c == ',') {
                        currentRow.add(field.toString());
                        field.setLength(0);
                    } else if (c == '\r') {
                        // Ignore CR; handle on LF or standalone CR
                        reader.mark(1);
                        int next = reader.read();
                        if (next != '\n' && next != -1) {
                            reader.reset();
                        }
                        currentRow.add(field.toString());
                        field.setLength(0);
                        records.add(currentRow);
                        currentRow = new ArrayList<>();
                    } else if (c == '\n') {
                        currentRow.add(field.toString());
                        field.setLength(0);
                        records.add(currentRow);
                        currentRow = new ArrayList<>();
                    } else {
                        field.append(c);
                    }
                }
            }

            if (field.length() > 0 || !currentRow.isEmpty()) {
                currentRow.add(field.toString());
                records.add(currentRow);
            }
            return records;
        } catch (IOException ex) {
            throw new DataImportException("Failed to read CSV file: " + path, ex);
        }
    }

    /**
     * Writes header and rows to a UTF-8 CSV file, creating parent directories if required.
     */
    public static void writeAll(Path path, List<String> headers, List<List<String>> rows) {
        try {
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            try (BufferedWriter writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                writer.write(formatRow(headers));
                writer.newLine();
                for (List<String> row : rows) {
                    writer.write(formatRow(row));
                    writer.newLine();
                }
            }
        } catch (IOException ex) {
            throw new DataImportException("Failed to write CSV file: " + path, ex);
        }
    }

    public static String formatRow(List<String> values) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(escapeCsv(values.get(i)));
        }
        return sb.toString();
    }

    private static String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        boolean needsQuotes = value.contains(",") || value.contains("\"")
            || value.contains("\n") || value.contains("\r");
        if (!needsQuotes) {
            return value;
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }
}
