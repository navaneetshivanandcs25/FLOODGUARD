package com.floodguard.controller;

import com.floodguard.app.AppServices;
import com.floodguard.model.InspectionRecord;
import com.floodguard.model.domain.Drainage;
import com.floodguard.model.enums.BlockageSeverity;
import com.floodguard.model.enums.DamageSeverity;
import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.DrainCondition;
import com.floodguard.model.enums.InspectionStatus;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.util.List;

/**
 * Module 4 – Inspection Management allowing field inspectors to schedule/record inspections,
 * automatically synchronize drain condition, and refresh DPS risk assessment.
 */
public class InspectionController implements ModuleView {

    private final AppServices services;
    private final Runnable onRiskChanged;
    private final VBox root = new VBox(12);

    private final ComboBox<Drainage> drainSelector = new ComboBox<>();
    private final TextField drainFilterField = new TextField();
    private final TextField inspectorField = new TextField();
    private final DatePicker datePicker = new DatePicker(LocalDate.now());
    private final ComboBox<BlockageSeverity> blockageBox = new ComboBox<>();
    private final ComboBox<DamageSeverity> damageBox = new ComboBox<>();
    private final ComboBox<DrainCondition> conditionBox = new ComboBox<>();
    private final ComboBox<InspectionStatus> statusBox = new ComboBox<>();
    private final TextField remarksField = new TextField();

    private final TableView<InspectionRecord> historyTable = new TableView<>();
    private List<Drainage> allDrains = List.of();

    public InspectionController(AppServices services, Runnable onRiskChanged) {
        this.services = services;
        this.onRiskChanged = onRiskChanged;
        buildUi();
    }

    private void buildUi() {
        VBox formCard = buildFormCard();
        configureHistoryTable();
        VBox tableCard = new VBox(8, heading("Inspection History (All / Selected Drain)"), historyTable);
        tableCard.getStyleClass().add("card");
        VBox.setVgrow(tableCard, Priority.ALWAYS);
        VBox.setVgrow(historyTable, Priority.ALWAYS);

        root.getChildren().addAll(formCard, tableCard);
    }

    private VBox buildFormCard() {
        drainFilterField.setPromptText("Filter drain list by code...");
        drainFilterField.textProperty().addListener((obs, o, n) -> filterDrains(n));

        drainSelector.setPrefWidth(260);
        drainSelector.setPromptText("Select Drain...");
        drainSelector.setOnAction(e -> loadHistoryForSelection());

        inspectorField.setPromptText("Inspector full name");
        blockageBox.getItems().setAll(BlockageSeverity.values());
        blockageBox.setValue(BlockageSeverity.MODERATE);
        damageBox.getItems().setAll(DamageSeverity.values());
        damageBox.setValue(DamageSeverity.MINOR);
        conditionBox.getItems().setAll(DrainCondition.GOOD, DrainCondition.FAIR, DrainCondition.POOR, DrainCondition.CRITICAL);
        conditionBox.setValue(DrainCondition.FAIR);
        statusBox.getItems().setAll(InspectionStatus.values());
        statusBox.setValue(InspectionStatus.COMPLETED);
        remarksField.setPromptText("Siltation, structural cracks, debris notes...");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.addRow(0, UiSupport.formLabel("Drain Filter"), drainFilterField, UiSupport.formLabel("Drain*"), drainSelector);
        grid.addRow(1, UiSupport.formLabel("Inspector*"), inspectorField, UiSupport.formLabel("Date*"), datePicker,
            UiSupport.formLabel("Status*"), statusBox);
        grid.addRow(2, UiSupport.formLabel("Blockage*"), blockageBox, UiSupport.formLabel("Damage*"), damageBox,
            UiSupport.formLabel("Condition*"), conditionBox);
        grid.addRow(3, UiSupport.formLabel("Remarks"), remarksField);

        Button saveBtn = new Button("Save Inspection & Update DPS");
        saveBtn.getStyleClass().add("btn-primary");
        saveBtn.setMinWidth(Region.USE_PREF_SIZE);
        saveBtn.setOnAction(e -> handleSave());

        Button showAllBtn = new Button("Show All Recent Inspections");
        showAllBtn.getStyleClass().add("btn-secondary");
        showAllBtn.setMinWidth(Region.USE_PREF_SIZE);
        showAllBtn.setOnAction(e -> loadAllRecent());

        HBox buttons = new HBox(10, saveBtn, showAllBtn);
        buttons.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(10, heading("Schedule / Record Field Inspection"), grid, buttons);
        card.getStyleClass().add("card");
        return card;
    }

    @SuppressWarnings("unchecked")
    private void configureHistoryTable() {
        TableColumn<InspectionRecord, String> idCol = new TableColumn<>("ID");
        idCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getInspectionId())));
        TableColumn<InspectionRecord, String> drainCol = new TableColumn<>("Drain ID");
        drainCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getDrainId())));
        TableColumn<InspectionRecord, String> inspCol = new TableColumn<>("Inspector");
        inspCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getInspectorName()));
        TableColumn<InspectionRecord, String> dateCol = new TableColumn<>("Date");
        dateCol.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getInspectionDate() == null ? "-" : c.getValue().getInspectionDate().toString()));
        TableColumn<InspectionRecord, String> blkCol = new TableColumn<>("Blockage");
        blkCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getBlockageSeverity().name()));
        TableColumn<InspectionRecord, String> dmgCol = new TableColumn<>("Damage");
        dmgCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getDamageSeverity().name()));
        TableColumn<InspectionRecord, DrainCondition> condCol = new TableColumn<>("Condition");
        condCol.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().getOverallCondition()));
        condCol.setCellFactory(UiSupport.conditionBadgeCell());
        TableColumn<InspectionRecord, String> statusCol = new TableColumn<>("Status");
        statusCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getStatus().name()));
        TableColumn<InspectionRecord, String> remCol = new TableColumn<>("Remarks");
        remCol.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getRemarks() == null ? "" : c.getValue().getRemarks()));

        historyTable.getColumns().setAll(idCol, drainCol, inspCol, dateCol, blkCol, dmgCol, condCol, statusCol, remCol);
        historyTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
    }

    private void handleSave() {
        Drainage drain = drainSelector.getValue();
        if (drain == null) {
            UiSupport.showValidationWarning("Please select a drain first.");
            return;
        }
        InspectionRecord rec = new InspectionRecord();
        rec.setDrainId(drain.getId());
        rec.setInspectorName(inspectorField.getText().trim());
        rec.setInspectionDate(datePicker.getValue());
        rec.setBlockageSeverity(blockageBox.getValue());
        rec.setDamageSeverity(damageBox.getValue());
        rec.setOverallCondition(conditionBox.getValue());
        rec.setStatus(statusBox.getValue());
        rec.setRemarks(remarksField.getText().trim());
        rec.setDataSource(DataSourceType.MANUAL_ENTRY);

        UiSupport.runAsync(
            () -> {
                services.getInspectionService().recordInspection(rec);
                if (rec.getStatus() == InspectionStatus.COMPLETED) {
                    services.getPriorityRankingService().assessAndSaveDrain(drain.getId(), LocalDate.now());
                }
                return rec;
            },
            saved -> {
                if (saved.getStatus() == InspectionStatus.COMPLETED && onRiskChanged != null) {
                    onRiskChanged.run();
                }
                UiSupport.showInfo("Inspection Saved",
                    "Recorded " + saved.getStatus() + " inspection for " + drain.getDrainCode() + ".");
                remarksField.clear();
                loadHistoryForSelection();
            },
            err -> UiSupport.showActionError("Save Inspection Failed", err)
        );
    }

    private void filterDrains(String query) {
        if (allDrains.isEmpty()) {
            return;
        }
        String q = query == null ? "" : query.trim().toLowerCase();
        List<Drainage> filtered = q.isEmpty()
            ? allDrains.stream().limit(200).toList()
            : allDrains.stream().filter(d -> d.getDrainCode().toLowerCase().contains(q)
                || d.getLocationName().toLowerCase().contains(q)).limit(200).toList();
        drainSelector.setItems(FXCollections.observableArrayList(filtered));
        if (!filtered.isEmpty()) {
            drainSelector.getSelectionModel().selectFirst();
        }
    }

    private void loadHistoryForSelection() {
        Drainage d = drainSelector.getValue();
        if (d == null) {
            return;
        }
        UiSupport.runAsync(
            () -> services.getInspectionService().getHistoryForDrain(d.getId()),
            list -> historyTable.setItems(FXCollections.observableArrayList(list)),
            err -> UiSupport.showError("Load Inspections Failed", err)
        );
    }

    private void loadAllRecent() {
        UiSupport.runAsync(
            () -> services.getInspectionService().getRecentInspections(100),
            list -> historyTable.setItems(FXCollections.observableArrayList(list)),
            err -> UiSupport.showError("Load Inspections Failed", err)
        );
    }

    private static Label heading(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("section-heading");
        return l;
    }

    @Override
    public Node getView() {
        return root;
    }

    @Override
    public String getTitle() {
        return "Inspection Management";
    }

    @Override
    public String getSubtitle() {
        return "Schedule and record field inspections; automatically updates drain condition and DPS";
    }

    @Override
    public void refresh() {
        UiSupport.runAsync(
            () -> services.getDrainageService().findAllAsDomain(),
            list -> {
                allDrains = list;
                filterDrains(drainFilterField.getText());
                loadAllRecent();
            },
            err -> UiSupport.showError("Load Drains Failed", err)
        );
    }
}
