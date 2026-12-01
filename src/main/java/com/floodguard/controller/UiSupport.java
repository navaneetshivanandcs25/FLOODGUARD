package com.floodguard.controller;

import com.floodguard.app.AppExecutor;
import com.floodguard.exception.BusinessRuleException;
import com.floodguard.exception.DatabaseException;
import com.floodguard.exception.EntityNotFoundException;
import com.floodguard.exception.ValidationException;
import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.DrainCondition;
import com.floodguard.model.enums.MaintenanceStatus;
import com.floodguard.model.enums.PriorityCategory;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.util.Callback;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Shared JavaFX helpers for alerts, managed background task execution, logging, and semantic badge table cells.
 */
public final class UiSupport {

    private static final Logger log = LoggerFactory.getLogger(UiSupport.class);
    private static volatile AppExecutor sharedExecutor = new AppExecutor();

    private UiSupport() {
    }

    public static void setSharedExecutor(AppExecutor executor) {
        if (executor != null) {
            sharedExecutor = executor;
        }
    }

    public static void showInfo(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    public static void showError(String title, Throwable error) {
        log.error("{}: {}", title, error == null ? "Unknown error" : error.getMessage(), error);
        String msg = error == null ? "Unexpected error" : error.getMessage();
        if (error instanceof DatabaseException || (error != null && error.getCause() instanceof DatabaseException)) {
            msg += "\n\nTip: Ensure MySQL Server is running on localhost:3306 and verify config/db.properties.";
        }
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(msg);
        alert.showAndWait();
    }

    public static void showValidationWarning(String message) {
        log.warn("Validation warning: {}", message);
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle("Validation Error");
        alert.setHeaderText("Please check input values");
        alert.setContentText(message);
        alert.showAndWait();
    }

    public static void showActionError(String title, Throwable error) {
        if (error instanceof ValidationException
                || error instanceof BusinessRuleException
                || error instanceof EntityNotFoundException) {
            showValidationWarning(error.getMessage());
        } else {
            showError(title, error);
        }
    }

    public static Label formLabel(String text) {
        Label label = new Label(text);
        label.setMinWidth(Region.USE_PREF_SIZE);
        return label;
    }

    public static double parseRequiredDouble(TextField field, String fieldName) {
        String raw = field.getText() == null ? "" : field.getText().trim();
        if (raw.isEmpty()) {
            throw new ValidationException(fieldName + " is required.");
        }
        try {
            return Double.parseDouble(raw);
        } catch (NumberFormatException ex) {
            throw new ValidationException(fieldName + " must be a valid decimal number.");
        }
    }

    public static Integer parseOptionalPositiveInt(TextField field, String fieldName) {
        String raw = field.getText() == null ? "" : field.getText().trim();
        if (raw.isEmpty()) {
            return null;
        }
        try {
            int val = Integer.parseInt(raw);
            if (val <= 0) {
                throw new ValidationException(fieldName + " must be positive.");
            }
            return val;
        } catch (NumberFormatException ex) {
            throw new ValidationException(fieldName + " must be a valid whole number.");
        }
    }

    public static boolean confirm(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        Optional<ButtonType> result = alert.showAndWait();
        return result.isPresent() && result.get() == ButtonType.OK;
    }

    public static void showExportSuccess(String label, Path outputFile) {
        ButtonType openBtn = new ButtonType("Open File", ButtonBar.ButtonData.YES);
        ButtonType folderBtn = new ButtonType("Open Folder", ButtonBar.ButtonData.OTHER);
        ButtonType closeBtn = new ButtonType("Close", ButtonBar.ButtonData.CANCEL_CLOSE);

        Alert alert = new Alert(Alert.AlertType.INFORMATION,
            "Saved " + label + " to:\n" + outputFile.toAbsolutePath(),
            openBtn, folderBtn, closeBtn);
        alert.setTitle("Export Complete");
        alert.setHeaderText(label + " Exported");
        Optional<ButtonType> chosen = alert.showAndWait();
        if (chosen.isPresent()) {
            if (chosen.get() == openBtn) {
                openInSystemViewer(outputFile);
            } else if (chosen.get() == folderBtn && outputFile.toAbsolutePath().getParent() != null) {
                openInSystemViewer(outputFile.toAbsolutePath().getParent());
            }
        }
    }

    public static void openInSystemViewer(Path path) {
        if (path == null) {
            return;
        }
        sharedExecutor.submit(() -> {
            try {
                Path abs = path.toAbsolutePath();
                if (!Files.exists(abs)) {
                    Files.createDirectories(abs);
                }
                if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                    throw new IOException("System default file launcher is not supported in this environment.");
                }
                Desktop.getDesktop().open(abs.toFile());
            } catch (Exception ex) {
                Platform.runLater(() -> showError("Unable to Open File", ex));
            }
        });
    }

    public static <T> void runAsync(Supplier<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError) {
        Task<T> task = new Task<>() {
            @Override
            protected T call() {
                return work.get();
            }
        };
        task.setOnSucceeded(e -> onSuccess.accept(task.getValue()));
        task.setOnFailed(e -> {
            Throwable ex = task.getException();
            log.error("Background task failed: {}", ex == null ? "unknown" : ex.getMessage(), ex);
            onError.accept(ex);
        });
        sharedExecutor.submit(task);
    }

    public static <S> Callback<TableColumn<S, PriorityCategory>, TableCell<S, PriorityCategory>> priorityBadgeCell() {
        return col -> badgeCell(val -> switch (val) {
            case CRITICAL -> "badge-critical";
            case HIGH -> "badge-high";
            case MODERATE -> "badge-moderate";
            case LOW -> "badge-low";
        });
    }

    public static <S> Callback<TableColumn<S, DrainCondition>, TableCell<S, DrainCondition>> conditionBadgeCell() {
        return col -> badgeCell(val -> switch (val) {
            case CRITICAL -> "badge-critical";
            case POOR -> "badge-high";
            case FAIR -> "badge-moderate";
            case GOOD -> "badge-low";
            case UNINSPECTED -> "badge-muted";
        });
    }

    public static <S> Callback<TableColumn<S, DataSourceType>, TableCell<S, DataSourceType>> provenanceBadgeCell() {
        return col -> badgeCell(val -> switch (val) {
            case PUBLIC_DATASET -> "badge-public";
            case MANUAL_ENTRY -> "badge-manual";
            case SYNTHETIC_DEMO -> "badge-demo";
        });
    }

    public static <S> Callback<TableColumn<S, MaintenanceStatus>, TableCell<S, MaintenanceStatus>> maintenanceBadgeCell() {
        return col -> badgeCell(val -> switch (val) {
            case COMPLETED -> "badge-low";
            case IN_PROGRESS -> "badge-moderate";
            case PENDING -> "badge-high";
            case CANCELLED -> "badge-muted";
        });
    }

    private static <S, T> TableCell<S, T> badgeCell(java.util.function.Function<T, String> styleFn) {
        return new TableCell<>() {
            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    Label lbl = new Label(item.toString());
                    lbl.getStyleClass().addAll("badge", styleFn.apply(item));
                    setGraphic(lbl);
                    setText(null);
                }
            }
        };
    }
}
