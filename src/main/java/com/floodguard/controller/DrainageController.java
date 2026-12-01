package com.floodguard.controller;

import com.floodguard.app.AppServices;
import com.floodguard.model.domain.Drainage;
import com.floodguard.model.domain.PrimaryDrainage;
import com.floodguard.model.domain.SecondaryDrainage;
import com.floodguard.model.domain.TertiaryDrainage;
import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.DrainCondition;
import com.floodguard.model.enums.DrainType;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Locale;

/**
 * Module 2 – Drainage Infrastructure Registry supporting search, multi-criteria filtering,
 * validated CRUD, dependency-guarded deletion, and provenance badges.
 */
public class DrainageController implements ModuleView {

    private final AppServices services;
    private final VBox root = new VBox(12);
    private final TableView<Drainage> table = new TableView<>();
    private final Label countLabel = new Label("0 records");

    private final TextField searchField = new TextField();
    private final ComboBox<DrainType> filterType = new ComboBox<>();
    private final ComboBox<DrainCondition> filterCondition = new ComboBox<>();
    private final ComboBox<DataSourceType> filterSource = new ComboBox<>();

    // Add / Edit Form fields
    private final TextField codeField = new TextField();
    private final ComboBox<DrainType> typeBox = new ComboBox<>();
    private final TextField nameField = new TextField();
    private final TextField wardField = new TextField();
    private final TextField latField = new TextField();
    private final TextField lonField = new TextField();
    private final TextField lenField = new TextField();
    private final ComboBox<DrainCondition> condBox = new ComboBox<>();
    private final TextField descField = new TextField();

    private Drainage selectedDrain;

    public DrainageController(AppServices services) {
        this.services = services;
        buildUi();
    }

    private void buildUi() {
        // Filter bar
        searchField.setPromptText("Search by code, location, or description...");
        searchField.setPrefWidth(210);
        searchField.setOnAction(e -> applySearch());
        filterType.setPromptText("All Types");
        filterType.getItems().setAll(DrainType.values());
        filterCondition.setPromptText("All Conditions");
        filterCondition.getItems().setAll(DrainCondition.values());
        filterSource.setPromptText("All Provenance");
        filterSource.getItems().setAll(DataSourceType.values());

        Button searchBtn = new Button("Search / Filter");
        searchBtn.getStyleClass().add("btn-primary");
        searchBtn.setMinWidth(Region.USE_PREF_SIZE);
        searchBtn.setOnAction(e -> applySearch());

        Button resetBtn = new Button("Reset");
        resetBtn.getStyleClass().add("btn-secondary");
        resetBtn.setMinWidth(Region.USE_PREF_SIZE);
        resetBtn.setOnAction(e -> {
            searchField.clear();
            filterType.setValue(null);
            filterCondition.setValue(null);
            filterSource.setValue(null);
            refresh();
        });
        countLabel.setMinWidth(Region.USE_PREF_SIZE);

        FlowPane filterBar = new FlowPane(10, 8, searchField, filterType, filterCondition, filterSource,
            searchBtn, resetBtn, countLabel);
        filterBar.setAlignment(Pos.CENTER_LEFT);
        filterBar.getStyleClass().add("card");

        configureTable();
        VBox.setVgrow(table, Priority.ALWAYS);

        // Form Card
        Node formCard = buildFormCard();

        root.getChildren().addAll(filterBar, table, formCard);
    }

    @SuppressWarnings("unchecked")
    private void configureTable() {
        TableColumn<Drainage, String> codeCol = new TableColumn<>("Code");
        codeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getDrainCode()));
        TableColumn<Drainage, String> typeCol = new TableColumn<>("Type");
        typeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getDrainType().name()));
        TableColumn<Drainage, String> nameCol = new TableColumn<>("Location");
        nameCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getLocationName()));
        TableColumn<Drainage, String> wardCol = new TableColumn<>("Ward");
        wardCol.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getWardNum() == null ? "-" : String.valueOf(c.getValue().getWardNum())));
        TableColumn<Drainage, String> lenCol = new TableColumn<>("Length (m)");
        lenCol.setCellValueFactory(c -> new SimpleStringProperty(
            String.format(Locale.ROOT, "%.1f", c.getValue().getComputedLengthMeters())));
        TableColumn<Drainage, DrainCondition> condCol = new TableColumn<>("Condition");
        condCol.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().getCurrentCondition()));
        condCol.setCellFactory(UiSupport.conditionBadgeCell());
        TableColumn<Drainage, String> inspCol = new TableColumn<>("Last Inspected");
        inspCol.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getLastInspectionDate() == null ? "-" : c.getValue().getLastInspectionDate().toString()));
        TableColumn<Drainage, DataSourceType> srcCol = new TableColumn<>("Provenance");
        srcCol.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().getDataSource()));
        srcCol.setCellFactory(UiSupport.provenanceBadgeCell());

        table.getColumns().setAll(codeCol, typeCol, nameCol, wardCol, lenCol, condCol, inspCol, srcCol);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getSelectionModel().selectedItemProperty().addListener((obs, oldV, newV) -> populateForm(newV));
    }

    private Node buildFormCard() {
        typeBox.getItems().setAll(DrainType.values());
        typeBox.setValue(DrainType.TERTIARY);
        condBox.getItems().setAll(DrainCondition.values());
        condBox.setValue(DrainCondition.UNINSPECTED);

        codeField.setPromptText("e.g., SWD-MAN-0001");
        nameField.setPromptText("Street / junction / drain label");
        wardField.setPromptText("1..198 (optional)");
        latField.setPromptText("12.80..13.20");
        lonField.setPromptText("77.40..77.85");
        lenField.setPromptText("Meters (> 0)");
        descField.setPromptText("Engineering remarks");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.addRow(0, UiSupport.formLabel("Drain Code*"), codeField, UiSupport.formLabel("Type*"), typeBox,
            UiSupport.formLabel("Condition*"), condBox);
        grid.addRow(1, UiSupport.formLabel("Location*"), nameField, UiSupport.formLabel("Ward #"), wardField,
            UiSupport.formLabel("Length (m)*"), lenField);
        grid.addRow(2, UiSupport.formLabel("Latitude*"), latField, UiSupport.formLabel("Longitude*"), lonField,
            UiSupport.formLabel("Description"), descField);

        Button addBtn = new Button("Register New Drain");
        addBtn.getStyleClass().add("btn-primary");
        addBtn.setMinWidth(Region.USE_PREF_SIZE);
        addBtn.setOnAction(e -> handleCreate());

        Button updateBtn = new Button("Update Selected");
        updateBtn.getStyleClass().add("btn-secondary");
        updateBtn.setMinWidth(Region.USE_PREF_SIZE);
        updateBtn.setOnAction(e -> handleUpdate());

        Button deleteBtn = new Button("Delete Selected");
        deleteBtn.getStyleClass().add("btn-danger");
        deleteBtn.setMinWidth(Region.USE_PREF_SIZE);
        deleteBtn.setOnAction(e -> handleDelete());

        Button clearBtn = new Button("Clear Form");
        clearBtn.getStyleClass().add("btn-secondary");
        clearBtn.setMinWidth(Region.USE_PREF_SIZE);
        clearBtn.setOnAction(e -> clearForm());

        HBox actions = new HBox(10, addBtn, updateBtn, deleteBtn, clearBtn);
        actions.setPadding(new Insets(4, 0, 0, 0));

        Label heading = new Label("Add / Edit Drainage Record (Manual entries tagged MANUAL_ENTRY)");
        heading.getStyleClass().add("section-heading");

        VBox card = new VBox(10, heading, grid, actions);
        card.getStyleClass().add("card");
        return card;
    }

    private void populateForm(Drainage d) {
        selectedDrain = d;
        if (d == null) {
            return;
        }
        codeField.setText(d.getDrainCode());
        typeBox.setValue(d.getDrainType());
        nameField.setText(d.getLocationName());
        wardField.setText(d.getWardNum() == null ? "" : String.valueOf(d.getWardNum()));
        latField.setText(String.valueOf(d.getLatitude()));
        lonField.setText(String.valueOf(d.getLongitude()));
        lenField.setText(String.valueOf(d.getComputedLengthMeters()));
        condBox.setValue(d.getCurrentCondition());
        descField.setText(d.getDescription() == null ? "" : d.getDescription());
    }

    private void clearForm() {
        selectedDrain = null;
        table.getSelectionModel().clearSelection();
        codeField.clear();
        nameField.clear();
        wardField.clear();
        latField.clear();
        lonField.clear();
        lenField.clear();
        descField.clear();
        typeBox.setValue(DrainType.TERTIARY);
        condBox.setValue(DrainCondition.UNINSPECTED);
    }

    private void handleCreate() {
        try {
            Drainage drain = buildDrainFromForm(DataSourceType.MANUAL_ENTRY);
            services.getDrainageService().registerDrain(drain);
            UiSupport.showInfo("Drain Registered", "Saved drainage record " + drain.getDrainCode());
            clearForm();
            refresh();
        } catch (Exception ex) {
            UiSupport.showValidationWarning(ex.getMessage());
        }
    }

    private void handleUpdate() {
        if (selectedDrain == null) {
            UiSupport.showValidationWarning("Select a drain row from the table first.");
            return;
        }
        try {
            Drainage updated = buildDrainFromForm(selectedDrain.getDataSource());
            updated.setId(selectedDrain.getId());
            updated.setLastInspectionDate(selectedDrain.getLastInspectionDate());
            updated.setLastMaintenanceDate(selectedDrain.getLastMaintenanceDate());
            services.getDrainageService().updateDrain(updated);
            UiSupport.showInfo("Drain Updated", "Updated drainage record " + updated.getDrainCode());
            refresh();
        } catch (Exception ex) {
            UiSupport.showValidationWarning(ex.getMessage());
        }
    }

    private void handleDelete() {
        if (selectedDrain == null) {
            UiSupport.showValidationWarning("Select a drain row to delete.");
            return;
        }
        if (!UiSupport.confirm("Confirm Delete",
            "Delete drain " + selectedDrain.getDrainCode() + " (" + selectedDrain.getLocationName() + ")?")) {
            return;
        }
        try {
            services.getDrainageService().deleteDrain(selectedDrain.getId(), false);
            clearForm();
            refresh();
        } catch (Exception ex) {
            if (ex.getMessage() != null && ex.getMessage().contains("inspections or maintenance")) {
                if (UiSupport.confirm("Dependent History Exists",
                    ex.getMessage() + "\nDelete anyway (cascades inspections/maintenance)?")) {
                    services.getDrainageService().deleteDrain(selectedDrain.getId(), true);
                    clearForm();
                    refresh();
                }
            } else {
                UiSupport.showError("Delete Failed", ex);
            }
        }
    }

    private Drainage buildDrainFromForm(DataSourceType source) {
        double lat = UiSupport.parseRequiredDouble(latField, "Latitude");
        double lon = UiSupport.parseRequiredDouble(lonField, "Longitude");
        double len = UiSupport.parseRequiredDouble(lenField, "Length (m)");
        DrainType type = typeBox.getValue();
        String code = codeField.getText().trim();
        String loc = nameField.getText().trim();

        Drainage d = switch (type) {
            case PRIMARY -> new PrimaryDrainage(code, loc, lat, lon, len, source);
            case SECONDARY -> new SecondaryDrainage(code, loc, lat, lon, len, source);
            case TERTIARY -> new TertiaryDrainage(code, loc, lat, lon, len, source);
        };
        d.setWardNum(UiSupport.parseOptionalPositiveInt(wardField, "Ward #"));
        d.setCurrentCondition(condBox.getValue());
        d.setDescription(descField.getText().trim());
        return d;
    }

    private void applySearch() {
        String kw = searchField.getText();
        DrainType t = filterType.getValue();
        DrainCondition c = filterCondition.getValue();
        DataSourceType s = filterSource.getValue();
        UiSupport.runAsync(
            () -> services.getDrainageService().search(t, c, s, kw),
            this::setTableItems,
            err -> UiSupport.showError("Search Failed", err)
        );
    }

    private void setTableItems(List<Drainage> list) {
        table.setItems(FXCollections.observableArrayList(list));
        countLabel.setText(String.format(Locale.ROOT, "%,d records", list.size()));
    }

    @Override
    public Node getView() {
        return root;
    }

    @Override
    public String getTitle() {
        return "Drainage Infrastructure Registry";
    }

    @Override
    public String getSubtitle() {
        return "Manage Primary, Secondary, and Tertiary stormwater drains across Bengaluru";
    }

    @Override
    public void refresh() {
        UiSupport.runAsync(
            () -> services.getDrainageService().findAllAsDomain(),
            this::setTableItems,
            err -> UiSupport.showError("Load Drains Failed", err)
        );
    }
}
