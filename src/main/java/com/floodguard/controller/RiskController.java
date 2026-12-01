package com.floodguard.controller;

import com.floodguard.app.AppServices;
import com.floodguard.app.RiskConfig;
import com.floodguard.model.enums.DrainType;
import com.floodguard.model.enums.PriorityCategory;
import com.floodguard.model.risk.RankedDrainSummary;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/**
 * Module 5 – Risk Assessment Engine view displaying ranked DPS scores, filters,
 * background batch recalculation, and an Explainability Inspector Panel.
 */
public class RiskController implements ModuleView {

    private final AppServices services;
    private final VBox root = new VBox(12);
    private final TableView<RankedDrainSummary> table = new TableView<>();
    private final Label countLabel = new Label("0 assessed");

    private final TextField searchField = new TextField();
    private final ComboBox<PriorityCategory> priorityFilter = new ComboBox<>();
    private final ComboBox<DrainType> typeFilter = new ComboBox<>();
    private final Button recalcBtn = new Button("Recalculate All DPS");
    private final ProgressIndicator busySpinner = new ProgressIndicator();

    // Explainability inspector controls
    private final Label detailHeader = new Label("Select a drain to inspect DPS score breakdown");
    private final ProgressBar barF = new ProgressBar(0);
    private final ProgressBar barC = new ProgressBar(0);
    private final ProgressBar barI = new ProgressBar(0);
    private final ProgressBar barM = new ProgressBar(0);
    private final ProgressBar barP = new ProgressBar(0);
    private final Label valF = new Label("-");
    private final Label valC = new Label("-");
    private final Label valI = new Label("-");
    private final Label valM = new Label("-");
    private final Label valP = new Label("-");
    private final TextArea explanationArea = new TextArea();

    private List<RankedDrainSummary> allSummaries = List.of();

    public RiskController(AppServices services) {
        this.services = services;
        buildUi();
    }

    private void buildUi() {
        searchField.setPromptText("Search drain code or location...");
        searchField.setPrefWidth(230);
        searchField.textProperty().addListener((o, oldV, newV) -> applyClientFilter());

        priorityFilter.setPromptText("All Priorities");
        priorityFilter.getItems().setAll(PriorityCategory.values());
        priorityFilter.setOnAction(e -> applyClientFilter());

        typeFilter.setPromptText("All Drain Types");
        typeFilter.getItems().setAll(DrainType.values());
        typeFilter.setOnAction(e -> applyClientFilter());

        Button resetBtn = new Button("Reset");
        resetBtn.getStyleClass().add("btn-secondary");
        resetBtn.setMinWidth(Region.USE_PREF_SIZE);
        resetBtn.setOnAction(e -> {
            searchField.clear();
            priorityFilter.setValue(null);
            typeFilter.setValue(null);
            applyClientFilter();
        });

        busySpinner.setPrefSize(20, 20);
        busySpinner.setVisible(false);
        countLabel.setMinWidth(Region.USE_PREF_SIZE);

        recalcBtn.getStyleClass().add("btn-primary");
        recalcBtn.setMinWidth(Region.USE_PREF_SIZE);
        recalcBtn.setOnAction(e -> handleBatchRecalc());

        FlowPane toolbar = new FlowPane(10, 8, searchField, priorityFilter, typeFilter, resetBtn, countLabel, recalcBtn, busySpinner);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.getStyleClass().add("card");

        configureTable();
        table.setMinHeight(190);

        Node inspectorCard = buildInspectorCard();
        SplitPane splitPane = new SplitPane(table, inspectorCard);
        splitPane.setOrientation(Orientation.VERTICAL);
        splitPane.setDividerPositions(0.55);
        VBox.setVgrow(splitPane, Priority.ALWAYS);

        Label disclaimer = new Label(RiskConfig.PRIORITY_DISCLAIMER);
        disclaimer.getStyleClass().add("disclaimer-banner");
        disclaimer.setMaxWidth(Double.MAX_VALUE);
        disclaimer.setMinHeight(Region.USE_PREF_SIZE);

        root.getChildren().addAll(toolbar, splitPane, disclaimer);
    }

    @SuppressWarnings("unchecked")
    private void configureTable() {
        TableColumn<RankedDrainSummary, String> codeCol = new TableColumn<>("Drain Code");
        codeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().drainCode()));
        TableColumn<RankedDrainSummary, String> typeCol = new TableColumn<>("Type");
        typeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().drainType().name()));
        TableColumn<RankedDrainSummary, String> locCol = new TableColumn<>("Location");
        locCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().locationName()));
        TableColumn<RankedDrainSummary, String> fCol = new TableColumn<>("F (0.30)");
        fCol.setCellValueFactory(c -> new SimpleStringProperty(fmt(c.getValue().floodScoreF())));
        TableColumn<RankedDrainSummary, String> cCol = new TableColumn<>("C (0.25)");
        cCol.setCellValueFactory(c -> new SimpleStringProperty(fmt(c.getValue().conditionScoreC())));
        TableColumn<RankedDrainSummary, String> iCol = new TableColumn<>("I (0.20)");
        iCol.setCellValueFactory(c -> new SimpleStringProperty(fmt(c.getValue().impactScoreI())));
        TableColumn<RankedDrainSummary, String> mCol = new TableColumn<>("M (0.15)");
        mCol.setCellValueFactory(c -> new SimpleStringProperty(fmt(c.getValue().maintenanceDelayM())));
        TableColumn<RankedDrainSummary, String> pCol = new TableColumn<>("P (0.10)");
        pCol.setCellValueFactory(c -> new SimpleStringProperty(fmt(c.getValue().populationScoreP())));
        TableColumn<RankedDrainSummary, String> dpsCol = new TableColumn<>("Total DPS");
        dpsCol.setCellValueFactory(c -> new SimpleStringProperty(fmt(c.getValue().totalDps())));
        TableColumn<RankedDrainSummary, PriorityCategory> priCol = new TableColumn<>("Priority");
        priCol.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().priorityCategory()));
        priCol.setCellFactory(UiSupport.priorityBadgeCell());

        table.getColumns().setAll(codeCol, typeCol, locCol, fCol, cCol, iCol, mCol, pCol, dpsCol, priCol);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getSelectionModel().selectedItemProperty().addListener((o, oldV, newV) -> showBreakdown(newV));
    }

    private Node buildInspectorCard() {
        Label inspectorBadge = new Label("Explainability Inspector — DPS Component Breakdown & Rationale");
        inspectorBadge.getStyleClass().add("kpi-label");
        detailHeader.getStyleClass().add("section-heading");

        GridPane bars = new GridPane();
        bars.setHgap(12);
        bars.setVgap(5);
        addBarRow(bars, 0, "Flood Vulnerability (F, 30%)", barF, valF);
        addBarRow(bars, 1, "Drain Condition (C, 25%)", barC, valC);
        addBarRow(bars, 2, "Infrastructure Impact (I, 20%)", barI, valI);
        addBarRow(bars, 3, "Maintenance Delay (M, 15%)", barM, valM);
        addBarRow(bars, 4, "Population Exposure (P, 10%)", barP, valP);

        explanationArea.setEditable(false);
        explanationArea.setWrapText(true);
        explanationArea.setPrefRowCount(4);
        explanationArea.setMinHeight(95);
        explanationArea.setStyle("-fx-control-inner-background: #F8FAFC; -fx-font-size: 12.5px;");
        HBox.setHgrow(explanationArea, Priority.ALWAYS);

        HBox body = new HBox(18, bars, explanationArea);
        body.setAlignment(Pos.CENTER_LEFT);
        VBox.setVgrow(body, Priority.ALWAYS);

        VBox card = new VBox(6, inspectorBadge, detailHeader, body);
        card.getStyleClass().add("card");
        card.setMinHeight(190);
        return card;
    }

    private static void addBarRow(GridPane grid, int row, String label, ProgressBar bar, Label valLabel) {
        bar.setPrefWidth(160);
        grid.addRow(row, new Label(label), bar, valLabel);
    }

    private void showBreakdown(RankedDrainSummary s) {
        if (s == null) {
            return;
        }
        detailHeader.setText(String.format(Locale.ROOT,
            "%s (%s) — Total DPS: %.2f [%s]%s",
            s.drainCode(), s.drainType(), s.totalDps(), s.priorityCategory(),
            s.uninspected() ? "  •  UNINSPECTED" : ""));
        barF.setProgress(s.floodScoreF() / 100.0);
        barC.setProgress(s.conditionScoreC() / 100.0);
        barI.setProgress(s.impactScoreI() / 100.0);
        barM.setProgress(s.maintenanceDelayM() / 100.0);
        barP.setProgress(s.populationScoreP() / 100.0);
        valF.setText(fmt(s.floodScoreF()) + " (+" + fmt(0.30 * s.floodScoreF()) + ")");
        valC.setText(fmt(s.conditionScoreC()) + " (+" + fmt(0.25 * s.conditionScoreC()) + ")");
        valI.setText(fmt(s.impactScoreI()) + " (+" + fmt(0.20 * s.impactScoreI()) + ")");
        valM.setText(fmt(s.maintenanceDelayM()) + " (+" + fmt(0.15 * s.maintenanceDelayM()) + ")");
        valP.setText(fmt(s.populationScoreP()) + " (+" + fmt(0.10 * s.populationScoreP()) + ")");
        explanationArea.setText(s.explanationSummary());
    }

    private void handleBatchRecalc() {
        recalcBtn.setDisable(true);
        busySpinner.setVisible(true);
        UiSupport.runAsync(
            () -> services.getPriorityRankingService().assessAndSaveAll(LocalDate.now()).size(),
            count -> {
                recalcBtn.setDisable(false);
                busySpinner.setVisible(false);
                UiSupport.showInfo("Risk Recalculation Complete",
                    "Evaluated and persisted DPS for " + count + " drainage locations.");
                refresh();
            },
            err -> {
                recalcBtn.setDisable(false);
                busySpinner.setVisible(false);
                UiSupport.showError("Risk Recalculation Failed", err);
            }
        );
    }

    private void applyClientFilter() {
        String kw = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        PriorityCategory pri = priorityFilter.getValue();
        DrainType type = typeFilter.getValue();

        List<RankedDrainSummary> filtered = allSummaries.stream()
            .filter(r -> pri == null || r.priorityCategory() == pri)
            .filter(r -> type == null || r.drainType() == type)
            .filter(r -> kw.isEmpty() || r.drainCode().toLowerCase(Locale.ROOT).contains(kw)
                || r.locationName().toLowerCase(Locale.ROOT).contains(kw))
            .toList();

        table.setItems(FXCollections.observableArrayList(filtered));
        countLabel.setText(String.format(Locale.ROOT, "%,d drains", filtered.size()));
        if (!filtered.isEmpty()) {
            table.getSelectionModel().selectFirst();
            showBreakdown(table.getSelectionModel().getSelectedItem());
        }
    }

    private static String fmt(double val) {
        return String.format(Locale.ROOT, "%.2f", val);
    }

    @Override
    public Node getView() {
        return root;
    }

    @Override
    public String getTitle() {
        return "Risk Assessment & Priority Ranking";
    }

    @Override
    public String getSubtitle() {
        return "Explainable DPS = 0.30F + 0.25C + 0.20I + 0.15M + 0.10P prioritisation engine";
    }

    @Override
    public void refresh() {
        UiSupport.runAsync(
            () -> services.getPriorityRankingService().getLatestRankedSummaries(),
            list -> {
                allSummaries = list;
                applyClientFilter();
                if (!list.isEmpty() && table.getSelectionModel().getSelectedItem() == null) {
                    table.getSelectionModel().selectFirst();
                }
            },
            err -> UiSupport.showError("Load Risk Assessments Failed", err)
        );
    }
}
