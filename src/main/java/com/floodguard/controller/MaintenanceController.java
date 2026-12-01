package com.floodguard.controller;

import com.floodguard.app.AppServices;
import com.floodguard.model.MaintenanceRecordEntity;
import com.floodguard.model.domain.Drainage;
import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.DrainCondition;
import com.floodguard.model.enums.MaintenanceStatus;
import com.floodguard.model.enums.MaintenanceWorkType;
import com.floodguard.service.MaintenanceService;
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
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/**
 * Module 6 – Maintenance Management tracking scheduled, pending, and completed work orders
 * alongside pre/post-maintenance condition comparison.
 */
public class MaintenanceController implements ModuleView {

    private final AppServices services;
    private final VBox root = new VBox(12);
    private final TableView<MaintenanceRecordEntity> table = new TableView<>();

    private final TextField drainFilterField = new TextField();
    private final ComboBox<Drainage> drainSelector = new ComboBox<>();
    private final ComboBox<MaintenanceWorkType> workTypeBox = new ComboBox<>();
    private final DatePicker scheduledPicker = new DatePicker(LocalDate.now());
    private final TextField teamField = new TextField();
    private final TextField costField = new TextField();
    private final TextField remarksField = new TextField();

    // Completion / Status controls
    private final DatePicker completedPicker = new DatePicker(LocalDate.now());
    private final ComboBox<DrainCondition> postCondBox = new ComboBox<>();
    private final Label comparisonLabel = new Label("Select a maintenance record to compare pre/post conditions.");

    private List<Drainage> allDrains = List.of();

    public MaintenanceController(AppServices services) {
        this.services = services;
        buildUi();
    }

    private void buildUi() {
        VBox createCard = buildCreateCard();
        configureTable();
        VBox.setVgrow(table, Priority.ALWAYS);

        Node completeBar = buildCompletionCard();
        root.getChildren().addAll(createCard, table, completeBar);
    }

    private VBox buildCreateCard() {
        drainFilterField.setPromptText("Filter drain code...");
        drainFilterField.textProperty().addListener((o, oldV, n) -> filterDrains(n));
        drainSelector.setPrefWidth(240);
        workTypeBox.getItems().setAll(MaintenanceWorkType.values());
        workTypeBox.setValue(MaintenanceWorkType.DESILTING);
        teamField.setPromptText("Assigned engineering crew");
        costField.setPromptText("Estimated cost (INR)");
        remarksField.setPromptText("Scope of work");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.addRow(0, UiSupport.formLabel("Drain Filter"), drainFilterField,
            UiSupport.formLabel("Drain*"), drainSelector, UiSupport.formLabel("Work Type*"), workTypeBox);
        grid.addRow(1, UiSupport.formLabel("Scheduled*"), scheduledPicker,
            UiSupport.formLabel("Assigned Team"), teamField, UiSupport.formLabel("Est. Cost"), costField);
        grid.addRow(2, UiSupport.formLabel("Remarks"), remarksField);

        Button createBtn = new Button("Create Work Order");
        createBtn.getStyleClass().add("btn-primary");
        createBtn.setMinWidth(Region.USE_PREF_SIZE);
        createBtn.setOnAction(e -> handleCreateOrder());

        VBox card = new VBox(10, heading("Create Maintenance Work Order"), grid, createBtn);
        card.getStyleClass().add("card");
        return card;
    }

    @SuppressWarnings("unchecked")
    private void configureTable() {
        TableColumn<MaintenanceRecordEntity, String> idCol = new TableColumn<>("ID");
        idCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getMaintenanceId())));
        TableColumn<MaintenanceRecordEntity, String> drainCol = new TableColumn<>("Drain ID");
        drainCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getDrainId())));
        TableColumn<MaintenanceRecordEntity, String> workCol = new TableColumn<>("Work Type");
        workCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getWorkType().name()));
        TableColumn<MaintenanceRecordEntity, MaintenanceStatus> statusCol = new TableColumn<>("Status");
        statusCol.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().getStatus()));
        statusCol.setCellFactory(UiSupport.maintenanceBadgeCell());
        TableColumn<MaintenanceRecordEntity, String> schedCol = new TableColumn<>("Scheduled");
        schedCol.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getScheduledDate() == null ? "-" : c.getValue().getScheduledDate().toString()));
        TableColumn<MaintenanceRecordEntity, String> compCol = new TableColumn<>("Completed");
        compCol.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getCompletedDate() == null ? "-" : c.getValue().getCompletedDate().toString()));
        TableColumn<MaintenanceRecordEntity, String> preCol = new TableColumn<>("Pre-Cond");
        preCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getPreCondition().name()));
        TableColumn<MaintenanceRecordEntity, String> postCol = new TableColumn<>("Post-Cond");
        postCol.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getPostCondition() == null ? "-" : c.getValue().getPostCondition().name()));

        table.getColumns().setAll(idCol, drainCol, workCol, statusCol, schedCol, compCol, preCol, postCol);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("No maintenance orders logged yet."));
        table.getSelectionModel().selectedItemProperty().addListener((o, oldV, newV) -> updateComparison(newV));
    }

    private Node buildCompletionCard() {
        postCondBox.getItems().setAll(DrainCondition.GOOD, DrainCondition.FAIR, DrainCondition.POOR, DrainCondition.CRITICAL);
        postCondBox.setValue(DrainCondition.GOOD);

        Button inProgBtn = new Button("Mark In Progress");
        inProgBtn.getStyleClass().add("btn-secondary");
        inProgBtn.setMinWidth(Region.USE_PREF_SIZE);
        inProgBtn.setOnAction(e -> handleStatusChange(MaintenanceStatus.IN_PROGRESS));

        Button completeBtn = new Button("Complete Selected Order");
        completeBtn.getStyleClass().add("btn-primary");
        completeBtn.setMinWidth(Region.USE_PREF_SIZE);
        completeBtn.setOnAction(e -> handleCompleteOrder());

        FlowPane actions = new FlowPane(10, 8,
            UiSupport.formLabel("Completed Date:"), completedPicker,
            UiSupport.formLabel("Post-Condition:"), postCondBox,
            inProgBtn, completeBtn);
        actions.setAlignment(Pos.CENTER_LEFT);

        comparisonLabel.setStyle("-fx-text-fill: #0F172A; -fx-font-weight: 600;");

        VBox card = new VBox(8, heading("Update Status & Pre/Post Condition Comparison"), actions, comparisonLabel);
        card.getStyleClass().add("card");
        return card;
    }

    private void handleCreateOrder() {
        Drainage d = drainSelector.getValue();
        if (d == null) {
            UiSupport.showValidationWarning("Select a drain first.");
            return;
        }
        try {
            MaintenanceRecordEntity rec = new MaintenanceRecordEntity();
            rec.setDrainId(d.getId());
            rec.setWorkType(workTypeBox.getValue());
            rec.setStatus(MaintenanceStatus.PENDING);
            rec.setScheduledDate(scheduledPicker.getValue());
            rec.setPreCondition(d.getCurrentCondition());
            rec.setAssignedTeam(teamField.getText().trim());
            rec.setRemarks(remarksField.getText().trim());
            rec.setDataSource(DataSourceType.MANUAL_ENTRY);
            if (!costField.getText().isBlank()) {
                try {
                    rec.setCostEstimate(new BigDecimal(costField.getText().trim()));
                } catch (NumberFormatException nfe) {
                    throw new com.floodguard.exception.ValidationException("Estimated cost must be a valid decimal amount.");
                }
            }
            services.getMaintenanceService().createWorkOrder(rec);
            UiSupport.showInfo("Work Order Created", "Created maintenance order #" + rec.getMaintenanceId());
            teamField.clear();
            costField.clear();
            remarksField.clear();
            refresh();
        } catch (Exception ex) {
            UiSupport.showValidationWarning(ex.getMessage());
        }
    }

    private void handleStatusChange(MaintenanceStatus status) {
        MaintenanceRecordEntity sel = table.getSelectionModel().getSelectedItem();
        if (sel == null) {
            UiSupport.showValidationWarning("Select a maintenance record first.");
            return;
        }
        try {
            services.getMaintenanceService().updateStatus(sel.getMaintenanceId(), status);
            refresh();
        } catch (Exception ex) {
            UiSupport.showValidationWarning(ex.getMessage());
        }
    }

    private void handleCompleteOrder() {
        MaintenanceRecordEntity sel = table.getSelectionModel().getSelectedItem();
        if (sel == null) {
            UiSupport.showValidationWarning("Select a maintenance record first.");
            return;
        }
        LocalDate doneDate = completedPicker.getValue();
        DrainCondition postCond = postCondBox.getValue();
        UiSupport.runAsync(
            () -> {
                services.getMaintenanceService().completeWorkOrder(
                    sel.getMaintenanceId(), doneDate, postCond, "Completed via GUI");
                services.getPriorityRankingService().assessAndSaveDrain(sel.getDrainId(), LocalDate.now());
                return null;
            },
            ignored -> {
                UiSupport.showInfo("Maintenance Completed", "Updated maintenance outcome and recalculated drain DPS.");
                refresh();
            },
            err -> UiSupport.showActionError("Complete Maintenance Failed", err)
        );
    }

    private void updateComparison(MaintenanceRecordEntity sel) {
        if (sel == null) {
            comparisonLabel.setText("Select a maintenance record to compare pre/post conditions.");
            return;
        }
        services.getMaintenanceService().comparePrePostCondition(sel.getMaintenanceId()).ifPresent(cmp ->
            comparisonLabel.setText(String.format(Locale.ROOT,
                "Order #%d (Drain #%d): Pre=%s  ->  Post=%s  |  Subsequent Inspection=%s  |  Condition Improved: %s",
                cmp.maintenanceId(), cmp.drainId(), cmp.preCondition(),
                cmp.postCondition() == null ? "Pending" : cmp.postCondition(),
                cmp.latestPostInspectionCondition() == null ? "None yet" : cmp.latestPostInspectionCondition(),
                cmp.improved() ? "YES" : "NO / PENDING"))
        );
    }

    private void filterDrains(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<Drainage> filtered = q.isEmpty()
            ? allDrains.stream().limit(200).toList()
            : allDrains.stream().filter(d -> d.getDrainCode().toLowerCase(Locale.ROOT).contains(q)).limit(200).toList();
        drainSelector.setItems(FXCollections.observableArrayList(filtered));
        if (!filtered.isEmpty()) {
            drainSelector.getSelectionModel().selectFirst();
        }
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
        return "Maintenance Management";
    }

    @Override
    public String getSubtitle() {
        return "Create work orders, track completion, and compare pre/post-maintenance conditions";
    }

    @Override
    public void refresh() {
        UiSupport.runAsync(
            () -> services.getDrainageService().findAllAsDomain(),
            list -> {
                allDrains = list;
                filterDrains(drainFilterField.getText());
            },
            err -> UiSupport.showError("Load Drains Failed", err)
        );
        UiSupport.runAsync(
            () -> services.getMaintenanceService().getAllWorkOrders(),
            list -> table.setItems(FXCollections.observableArrayList(list)),
            err -> UiSupport.showError("Load Maintenance Failed", err)
        );
    }
}
