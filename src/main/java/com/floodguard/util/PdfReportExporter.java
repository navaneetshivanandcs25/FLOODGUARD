package com.floodguard.util;

import com.floodguard.app.RiskConfig;
import com.floodguard.exception.FloodGuardException;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;

import java.awt.Color;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Generates formatted landscape engineering PDF reports with headers, disclaimers, and tabular summaries.
 */
public final class PdfReportExporter {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private PdfReportExporter() {
    }

    public static Path writeTableReport(Path outputFile, String title, String subtitle,
                                        List<String> headers, List<List<String>> rows) {
        try {
            if (outputFile.getParent() != null) {
                Files.createDirectories(outputFile.getParent());
            }
            Document doc = new Document(PageSize.A4.rotate(), 28, 28, 30, 30);
            try (OutputStream out = Files.newOutputStream(outputFile)) {
                PdfWriter.getInstance(doc, out);
                doc.open();

                Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 15, new Color(15, 23, 42));
                Font subFont = FontFactory.getFont(FontFactory.HELVETICA, 9.5f, new Color(71, 85, 105));
                Font headFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f, Color.WHITE);
                Font cellFont = FontFactory.getFont(FontFactory.HELVETICA, 8f, new Color(15, 23, 42));

                Paragraph pTitle = new Paragraph("FLOODGUARD – " + title, titleFont);
                pTitle.setSpacingAfter(4);
                doc.add(pTitle);

                Paragraph pMeta = new Paragraph(
                    subtitle + "  |  Generated: " + FMT.format(LocalDateTime.now())
                        + "\n" + RiskConfig.PRIORITY_DISCLAIMER, subFont);
                pMeta.setSpacingAfter(12);
                doc.add(pMeta);

                PdfPTable table = new PdfPTable(headers.size());
                table.setWidthPercentage(100);
                table.setHeaderRows(1);

                for (String h : headers) {
                    PdfPCell cell = new PdfPCell(new Phrase(h, headFont));
                    cell.setBackgroundColor(new Color(15, 23, 42));
                    cell.setPadding(5);
                    cell.setHorizontalAlignment(Element.ALIGN_LEFT);
                    table.addCell(cell);
                }

                boolean alt = false;
                for (List<String> row : rows) {
                    Color bg = alt ? new Color(248, 250, 252) : Color.WHITE;
                    for (String val : row) {
                        PdfPCell cell = new PdfPCell(new Phrase(val == null ? "" : val, cellFont));
                        cell.setBackgroundColor(bg);
                        cell.setPadding(4);
                        table.addCell(cell);
                    }
                    alt = !alt;
                }

                doc.add(table);
                doc.close();
            }
            return outputFile;
        } catch (IOException | DocumentException ex) {
            throw new FloodGuardException("Failed to generate PDF report: " + outputFile, ex);
        }
    }
}
