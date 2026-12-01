package com.floodguard.controller;

import com.floodguard.app.AppServices;
import com.floodguard.app.RiskConfig;
import com.floodguard.model.InspectionRecord;
import com.floodguard.model.enums.DrainCondition;
import com.floodguard.model.enums.MaintenanceStatus;
import com.floodguard.model.enums.PriorityCategory;
import com.floodguard.model.risk.RankedDrainSummary;
import com.floodguard.service.DashboardService;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Module 1 – Dashboard view displaying live KPI cards, Risk & Condition charts,
 * Maintenance summary, Top-10 Priority Drains, and Recent Inspections.
 */
public class DashboardController implements ModuleView {

    private final AppServices services;
    private final ScrollPane scrollPane = new ScrollPane();

    private final Label kpiDrains = new Label("-");
    private final Label kpiFloods = new Label("-");
    private final Label kpiNeedingInsp = new Label("-");
    private final Label kpiHighCrit = new Label("-");
    private final Label maintSummaryLabel = new Label("Maintenance: loading...");

    private final PieChart priorityPieChart = new PieChart();
    private final BarChart<String, Number> conditionBarChart;
    private final TableView<RankedDrainSummary> topDrainsTable = new TableView<>();
    private final TableView<InspectionRecord> recentInspTable = new TableView<>();

    public DashboardController(AppServices services) {
        this.services = services;
        CategoryAxis xAxis = new CategoryAxis();
        xAxis.setLabel("Drain Condition");
        NumberAxis yAxis = new NumberAxis();
        yAxis.setLabel("Drain Count");
        conditionBarChart = new BarChart<>(xAxis, yAxis);
        buildUi();
    }

    private void buildUi() {
        VBox root = new VBox(16);
        root.setPadding(new Insets(4));

        // KPI Row
        HBox kpiRow = new HBox(14,
            kpiCard("Total Registered Drains", kpiDrains, "kpi-value"),
            kpiCard("Flood-Prone Locations", kpiFloods, "kpi-value-accent"),
            kpiCard("Needing / Overdue Inspection", kpiNeedingInsp, "kpi-value-warn"),
            kpiCard("High / Critical Priority", kpiHighCrit, "kpi-value-warn")
        );

        // Charts Row
        priorityPieChart.setTitle("Risk Priority Distribution");
        priorityPieChart.setLegendVisible(true);
        priorityPieChart.setAnimated(false);
        priorityPieChart.setPrefHeight(260);
        priorityPieChart.setMinHeight(240);

        conditionBarChart.setTitle("Drain Condition Breakdown");
        conditionBarChart.setLegendVisible(false);
        conditionBarChart.setAnimated(false);
        conditionBarChart.setPrefHeight(260);
        conditionBarChart.setMinHeight(240);

        VBox pieCard = new VBox(8, priorityPieChart);
        pieCard.getStyleClass().add("card");
        pieCard.setPrefWidth(0);
        HBox.setHgrow(pieCard, Priority.ALWAYS);

        VBox barCard = new VBox(8, conditionBarChart, maintSummaryLabel);
        barCard.getStyleClass().add("card");
        barCard.setPrefWidth(0);
        HBox.setHgrow(barCard, Priority.ALWAYS);
        maintSummaryLabel.setStyle("-fx-text-fill: #475569; -fx-font-size: 12px; -fx-font-weight: 600;");

        HBox chartsRow = new HBox(14, pieCard, barCard);

        // Tables Row
        configureTopDrainsTable();
        configureRecentInspTable();

        VBox topCard = new VBox(8, heading("Top 10 Priority Drains (Latest DPS)"), topDrainsTable);
        topCard.getStyleClass().add("card");
        HBox.setHgrow(topCard, Priority.ALWAYS);

        VBox inspCard = new VBox(8, heading("Recent Field Inspections"), recentInspTable);
        inspCard.getStyleClass().add("card");
        HBox.setHgrow(inspCard, Priority.ALWAYS);

        HBox tablesRow = new HBox(14, topCard, inspCard);

        Label disclaimer = new Label(RiskConfig.PRIORITY_DISCLAIMER);
        disclaimer.getStyleClass().add("disclaimer-banner");
        disclaimer.setMaxWidth(Double.MAX_VALUE);

        root.getChildren().addAll(kpiRow, chartsRow, tablesRow, disclaimer);

        scrollPane.setContent(root);
        scrollPane.setFitToWidth(true);
        scrollPane.setStyle("-fx-background-color: #F1F5F9; -fx-background: #F1F5F9;");
    }

    private VBox kpiCard(String title, Label valueLabel, String styleClass) {
        Label lbl = new Label(title);
        lbl.getStyleClass().add("kpi-label");
        valueLabel.getStyleClass().add(styleClass);
        VBox box = new VBox(6, lbl, valueLabel);
        box.getStyleClass().add("card");
        HBox.setHgrow(box, Priority.ALWAYS);
        return box;
    }

    private static Label heading(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("section-heading");
        return l;
    }

    @SuppressWarnings("unchecked")
    private void configureTopDrainsTable() {
        TableColumn<RankedDrainSummary, String> codeCol = new TableColumn<>("Drain Code");
        codeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().drainCode()));
        TableColumn<RankedDrainSummary, String> typeCol = new TableColumn<>("Type");
        typeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().drainType().name()));
        TableColumn<RankedDrainSummary, String> dpsCol = new TableColumn<>("DPS");
        dpsCol.setCellValueFactory(c -> new SimpleStringProperty(
            String.format(Locale.ROOT, "%.2f", c.getValue().totalDps())));
        TableColumn<RankedDrainSummary, PriorityCategory> priCol = new TableColumn<>("Priority");
        priCol.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().priorityCategory()));
        priCol.setCellFactory(UiSupport.priorityBadgeCell());

        topDrainsTable.getColumns().setAll(codeCol, typeCol, dpsCol, priCol);
        topDrainsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        topDrainsTable.setPrefHeight(240);
    }

    @SuppressWarnings("unchecked")
    private void configureRecentInspTable() {
        TableColumn<InspectionRecord, String> drainCol = new TableColumn<>("Drain ID");
        drainCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getDrainId())));
        TableColumn<InspectionRecord, String> inspCol = new TableColumn<>("Inspector");
        inspCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getInspectorName()));
        TableColumn<InspectionRecord, String> dateCol = new TableColumn<>("Date");
        dateCol.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getInspectionDate() == null ? "-" : c.getValue().getInspectionDate().toString()));
        TableColumn<InspectionRecord, DrainCondition> condCol = new TableColumn<>("Condition");
        condCol.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().getOverallCondition()));
        condCol.setCellFactory(UiSupport.conditionBadgeCell());

        recentInspTable.getColumns().setAll(drainCol, inspCol, dateCol, condCol);
        recentInspTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        recentInspTable.setPrefHeight(240);
        recentInspTable.setPlaceholder(new Label("No field inspections recorded yet (public datasets lack inspection logs)."));
    }

    @Override
    public Node getView() {
        return scrollPane;
    }

    @Override
    public String getTitle() {
        return "Operations Dashboard";
    }

    @Override
    public String getSubtitle() {
        return "Overview of registered drainage assets, flood hotspots, inspections, and priority scores";
    }

    @Override
    public void refresh() {
        UiSupport.runAsync(
            () -> services.getDashboardService().loadSnapshot(),
            this::applySnapshot,
            err -> UiSupport.showError("Dashboard Refresh Failed", err)
        );
    }

    private void applySnapshot(DashboardService.DashboardSnapshot snap) {
        kpiDrains.setText(String.format(Locale.ROOT, "%,d", snap.totalDrains()));
        kpiFloods.setText(String.format(Locale.ROOT, "%,d", snap.totalFloods()));
        kpiNeedingInsp.setText(String.format(Locale.ROOT, "%,d", snap.drainsNeedingInspection()));
        kpiHighCrit.setText(String.format(Locale.ROOT, "%,d", snap.highOrCriticalDrains()));

        var pieData = FXCollections.<PieChart.Data>observableArrayList();
        for (PriorityCategory cat : PriorityCategory.values()) {
            long cnt = snap.priorityDistribution().getOrDefault(cat, 0L);
            if (cnt > 0) {
                pieData.add(new PieChart.Data(cat.name() + " (" + cnt + ")", cnt));
            }
        }
        priorityPieChart.setData(pieData);

        XYChart.Series<String, Number> condSeries = new XYChart.Series<>();
        for (DrainCondition cond : DrainCondition.values()) {
            long count = snap.conditionDistribution().getOrDefault(cond, 0L);
            condSeries.getData().add(new XYChart.Data<>(cond.name(), count));
        }
        conditionBarChart.getData().setAll(List.of(condSeries));

        long pending = snap.maintenanceDistribution().getOrDefault(MaintenanceStatus.PENDING, 0L);
        long inProg = snap.maintenanceDistribution().getOrDefault(MaintenanceStatus.IN_PROGRESS, 0L);
        long completed = snap.maintenanceDistribution().getOrDefault(MaintenanceStatus.COMPLETED, 0L);
        maintSummaryLabel.setText(String.format(Locale.ROOT,
            "Maintenance Orders — Pending: %d | In Progress: %d | Completed: %d",
            pending, inProg, completed));

        topDrainsTable.setItems(FXCollections.observableArrayList(snap.topPriorityDrains()));
        recentInspTable.setItems(FXCollections.observableArrayList(snap.recentInspections()));
    }
}
