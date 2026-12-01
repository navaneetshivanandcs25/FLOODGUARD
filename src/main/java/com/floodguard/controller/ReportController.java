package com.floodguard.controller;

import com.floodguard.app.AppServices;
import com.floodguard.importer.DataImportPipeline;
import com.floodguard.model.ImportLogRecord;
import com.floodguard.model.risk.RankedDrainSummary;
import com.floodguard.service.ReportService;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Module 7 – Analytics, Reports & Data Integration view supporting Ward/Flood analytics,
 * CSV & PDF engineering report exports, background dataset import, and import audit history.
 */
public class ReportController implements ModuleView {

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    private final AppServices services;
    private final VBox root = new VBox(12);
    private final TableView<ReportService.WardSummaryRow> wardTable = new TableView<>();
    private final TableView<ImportLogRecord> importLogTable = new TableView<>();
    private final BarChart<String, Number> wardFloodChart;
    private final Label exportStatusLabel = new Label("Reports are saved into reports/ as CSV or PDF.");
    private final Button importBtn = new Button("Sync Raw Datasets (data/raw)");
    private final ProgressIndicator busySpinner = new ProgressIndicator();

    private List<ReportService.WardSummaryRow> currentWardRows = List.of();
    private List<RankedDrainSummary> currentHighDrains = List.of();

    public ReportController(AppServices services) {
        this.services = services;
        CategoryAxis x = new CategoryAxis();
        x.setTickLabelRotation(-25);
        NumberAxis y = new NumberAxis();
        y.setLabel("Flood Incidents");
        wardFloodChart = new BarChart<>(x, y);
        buildUi();
    }

    private void buildUi() {
        Button expHighPdfBtn = new Button("High-Priority PDF");
        expHighPdfBtn.getStyleClass().add("btn-pdf");
        expHighPdfBtn.setMinWidth(Region.USE_PREF_SIZE);
        expHighPdfBtn.setOnAction(e -> exportAsync(
            () -> services.getReportService().exportToPdf(
                Path.of("reports", "high_priority_drains_" + TS_FMT.format(LocalDateTime.now()) + ".pdf"),
                "High-Priority Drainage Maintenance List",
                currentHighDrains),
            "High-Priority PDF"));

        Button expWardPdfBtn = new Button("Ward Summary PDF");
        expWardPdfBtn.getStyleClass().add("btn-pdf");
        expWardPdfBtn.setMinWidth(Region.USE_PREF_SIZE);
        expWardPdfBtn.setOnAction(e -> exportAsync(
            () -> services.getReportService().exportWardSummaryPdf(
                Path.of("reports", "ward_summaries_" + TS_FMT.format(LocalDateTime.now()) + ".pdf"),
                currentWardRows),
            "Ward Summary PDF"));

        Button expHighCsvBtn = new Button("High-Priority CSV");
        expHighCsvBtn.getStyleClass().add("btn-primary");
        expHighCsvBtn.setMinWidth(Region.USE_PREF_SIZE);
        expHighCsvBtn.setOnAction(e -> exportAsync(
            () -> services.getReportService().exportHighPriorityCsv(
                Path.of("reports", "high_priority_drains_" + TS_FMT.format(LocalDateTime.now()) + ".csv"),
                currentHighDrains),
            "High-Priority CSV"));

        Button expWardCsvBtn = new Button("Ward Summary CSV");
        expWardCsvBtn.getStyleClass().add("btn-secondary");
        expWardCsvBtn.setMinWidth(Region.USE_PREF_SIZE);
        expWardCsvBtn.setOnAction(e -> exportAsync(
            () -> services.getReportService().exportWardSummaryCsv(
                Path.of("reports", "ward_summaries_" + TS_FMT.format(LocalDateTime.now()) + ".csv"),
                currentWardRows),
            "Ward Summary CSV"));

        Button expInspBtn = new Button("Inspections CSV");
        expInspBtn.getStyleClass().add("btn-secondary");
        expInspBtn.setMinWidth(Region.USE_PREF_SIZE);
        expInspBtn.setOnAction(e -> exportAsync(
            () -> services.getReportService().exportInspectionsCsv(
                Path.of("reports", "inspections_" + TS_FMT.format(LocalDateTime.now()) + ".csv")),
            "Inspections CSV"));

        Button expMaintBtn = new Button("Maintenance CSV");
        expMaintBtn.getStyleClass().add("btn-secondary");
        expMaintBtn.setMinWidth(Region.USE_PREF_SIZE);
        expMaintBtn.setOnAction(e -> exportAsync(
            () -> services.getReportService().exportMaintenanceCsv(
                Path.of("reports", "maintenance_" + TS_FMT.format(LocalDateTime.now()) + ".csv")),
            "Maintenance CSV"));

        Button openFolderBtn = new Button("Open Reports Folder");
        openFolderBtn.getStyleClass().add("btn-secondary");
        openFolderBtn.setMinWidth(Region.USE_PREF_SIZE);
        openFolderBtn.setOnAction(e -> UiSupport.openInSystemViewer(Path.of("reports")));

        busySpinner.setPrefSize(20, 20);
        busySpinner.setVisible(false);
        importBtn.getStyleClass().add("btn-secondary");
        importBtn.setMinWidth(Region.USE_PREF_SIZE);
        importBtn.setOnAction(e -> runInAppImport());

        FlowPane pdfCsvBar = new FlowPane(10, 8, expHighPdfBtn, expWardPdfBtn, expHighCsvBtn, expWardCsvBtn);
        pdfCsvBar.setAlignment(Pos.CENTER_LEFT);

        FlowPane opsSyncBar = new FlowPane(10, 8, expInspBtn, expMaintBtn, openFolderBtn, importBtn, busySpinner);
        opsSyncBar.setAlignment(Pos.CENTER_LEFT);

        VBox exportCard = new VBox(8, pdfCsvBar, opsSyncBar, exportStatusLabel);
        exportCard.getStyleClass().add("card");
        exportStatusLabel.setStyle("-fx-text-fill: #475569; -fx-font-size: 12px;");

        wardFloodChart.setTitle("Top 10 Wards by Historical Flood Incident Count");
        wardFloodChart.setLegendVisible(false);
        wardFloodChart.setAnimated(false);
        wardFloodChart.setMinHeight(215);
        wardFloodChart.setPrefHeight(240);
        VBox chartCard = new VBox(wardFloodChart);
        chartCard.getStyleClass().add("card");
        chartCard.setMinHeight(235);
        VBox.setVgrow(wardFloodChart, Priority.ALWAYS);

        configureWardTable();
        configureImportLogTable();

        Tab wardTab = new Tab("Ward Summaries (198 Wards)", wardTable);
        wardTab.setClosable(false);
        Tab auditTab = new Tab("Dataset Import Audit Logs", importLogTable);
        auditTab.setClosable(false);

        TabPane tabs = new TabPane(wardTab, auditTab);
        VBox.setVgrow(tabs, Priority.ALWAYS);

        VBox tableCard = new VBox(8, tabs);
        tableCard.getStyleClass().add("card");
        tableCard.setMinHeight(170);

        SplitPane split = new SplitPane(chartCard, tableCard);
        split.setOrientation(Orientation.VERTICAL);
        split.setDividerPositions(0.52);
        VBox.setVgrow(split, Priority.ALWAYS);

        root.getChildren().addAll(exportCard, split);
    }

    @SuppressWarnings("unchecked")
    private void configureWardTable() {
        TableColumn<ReportService.WardSummaryRow, String> numCol = new TableColumn<>("Ward #");
        numCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().wardNum())));
        TableColumn<ReportService.WardSummaryRow, String> nameCol = new TableColumn<>("Ward Name");
        nameCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().wardName()));
        TableColumn<ReportService.WardSummaryRow, String> zoneCol = new TableColumn<>("Zone");
        zoneCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().zoneName()));
        TableColumn<ReportService.WardSummaryRow, String> popCol = new TableColumn<>("Population (2011)");
        popCol.setCellValueFactory(c -> new SimpleStringProperty(
            String.format(Locale.ROOT, "%,d", c.getValue().population())));
        TableColumn<ReportService.WardSummaryRow, String> floodCol = new TableColumn<>("Flood Points");
        floodCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().floodIncidentCount())));
        TableColumn<ReportService.WardSummaryRow, String> drainCol = new TableColumn<>("Mapped Drains");
        drainCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().mappedDrainCount())));
        TableColumn<ReportService.WardSummaryRow, String> highCol = new TableColumn<>("High/Critical");
        highCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().highOrCriticalDrainCount())));

        wardTable.getColumns().setAll(numCol, nameCol, zoneCol, popCol, floodCol, drainCol, highCol);
        wardTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
    }

    @SuppressWarnings("unchecked")
    private void configureImportLogTable() {
        TableColumn<ImportLogRecord, String> idCol = new TableColumn<>("ID");
        idCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getImportId())));
        TableColumn<ImportLogRecord, String> fileCol = new TableColumn<>("Source File");
        fileCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getSourceFile()));
        TableColumn<ImportLogRecord, String> typeCol = new TableColumn<>("Type");
        typeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getDatasetType()));
        TableColumn<ImportLogRecord, String> readCol = new TableColumn<>("Read");
        readCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getTotalRead())));
        TableColumn<ImportLogRecord, String> impCol = new TableColumn<>("Imported");
        impCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getImportedCount())));
        TableColumn<ImportLogRecord, String> dupCol = new TableColumn<>("Duplicates");
        dupCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getDuplicateCount())));
        TableColumn<ImportLogRecord, String> invCol = new TableColumn<>("Invalid");
        invCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getInvalidCount())));
        TableColumn<ImportLogRecord, String> statusCol = new TableColumn<>("Status");
        statusCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getStatus().name()));
        TableColumn<ImportLogRecord, String> notesCol = new TableColumn<>("Summary");
        notesCol.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getSummaryNotes() == null ? "" : c.getValue().getSummaryNotes()));

        importLogTable.getColumns().setAll(idCol, fileCol, typeCol, readCol, impCol, dupCol, invCol, statusCol, notesCol);
        importLogTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
    }

    private void exportAsync(java.util.function.Supplier<Path> exportTask, String label) {
        busySpinner.setVisible(true);
        UiSupport.runAsync(
            exportTask,
            out -> {
                busySpinner.setVisible(false);
                exportStatusLabel.setText("Exported " + label + " to " + out);
                UiSupport.showExportSuccess(label, out);
            },
            err -> {
                busySpinner.setVisible(false);
                UiSupport.showError("Export Failed (" + label + ")", err);
            }
        );
    }

    private void runInAppImport() {
        if (!UiSupport.confirm("Sync Public Datasets",
            "Run idempotent import from data/raw/ -> data/processed/ -> MySQL?\nExisting drain and flood records will be skipped safely.")) {
            return;
        }
        importBtn.setDisable(true);
        busySpinner.setVisible(true);
        exportStatusLabel.setText("Running background KML/CSV dataset import...");
        UiSupport.runAsync(
            () -> services.getDataImportPipeline().runAll(Path.of("data/raw"), Path.of("data/processed")),
            (DataImportPipeline.PipelineSummary summary) -> {
                importBtn.setDisable(false);
                busySpinner.setVisible(false);
                exportStatusLabel.setText(String.format(Locale.ROOT,
                    "Import complete: %d new drains, %d new floods (%d duplicates skipped, %d quarantined).",
                    summary.drainsImported(), summary.floodsImported(),
                    summary.floodsDuplicatesSkipped(), summary.floodsQuarantined()));
                refresh();
                UiSupport.showInfo("Dataset Import Complete", exportStatusLabel.getText());
            },
            err -> {
                importBtn.setDisable(false);
                busySpinner.setVisible(false);
                exportStatusLabel.setText("Dataset import failed.");
                UiSupport.showError("Dataset Import Failed", err);
            }
        );
    }

    @Override
    public Node getView() {
        return root;
    }

    @Override
    public String getTitle() {
        return "Analytics, Reports & Import Logs";
    }

    @Override
    public String getSubtitle() {
        return "Ward-wise summaries, CSV/PDF engineering exports, and dataset import audit history";
    }

    @Override
    public void refresh() {
        UiSupport.runAsync(
            () -> services.getReportService().getWardSummaries(),
            rows -> {
                currentWardRows = rows;
                wardTable.setItems(FXCollections.observableArrayList(rows));
                XYChart.Series<String, Number> series = new XYChart.Series<>();
                rows.stream()
                    .sorted(Comparator.comparingLong(ReportService.WardSummaryRow::floodIncidentCount).reversed())
                    .limit(10)
                    .forEach(w -> series.getData().add(
                        new XYChart.Data<>(w.wardName(), w.floodIncidentCount())));
                wardFloodChart.getData().setAll(List.of(series));
            },
            err -> UiSupport.showError("Load Ward Summaries Failed", err)
        );
        UiSupport.runAsync(
            () -> services.getReportService().getHighPriorityDrains(55.0),
            list -> currentHighDrains = list,
            err -> UiSupport.showError("Load High-Priority Report Failed", err)
        );
        UiSupport.runAsync(
            () -> services.getReportService().getImportLogs(),
            logs -> importLogTable.setItems(FXCollections.observableArrayList(logs)),
            err -> UiSupport.showError("Load Import Logs Failed", err)
        );
    }
}
