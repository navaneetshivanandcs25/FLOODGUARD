package com.floodguard.app;

import com.floodguard.controller.MainLayoutController;
import com.floodguard.controller.UiSupport;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Primary JavaFX entry point launching the 7-module FLOODGUARD desktop application,
 * wiring managed concurrency, global exception logging, and graceful shutdown.
 */
public class MainApp extends Application {

    private static final Logger log = LoggerFactory.getLogger(MainApp.class);
    private AppServices services;

    @Override
    public void start(Stage primaryStage) {
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            log.error("Uncaught exception on thread {}", thread.getName(), throwable);
            Platform.runLater(() -> UiSupport.showError("Unexpected Application Error", throwable));
        });

        services = new AppServices();
        UiSupport.setSharedExecutor(services.getExecutor());
        MainLayoutController shell = new MainLayoutController(services);

        Scene scene = new Scene(shell.getRoot(), 1240, 720);
        var cssUrl = getClass().getResource("/styles/floodguard.css");
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
        }

        primaryStage.setTitle("FLOODGUARD – Urban Flood Risk & Drainage Maintenance Prioritisation");
        primaryStage.setMinWidth(1040);
        primaryStage.setMinHeight(640);
        primaryStage.setScene(scene);
        primaryStage.show();
        log.info("FLOODGUARD desktop application started.");
    }

    @Override
    public void stop() {
        if (services != null) {
            services.getExecutor().shutdown();
            log.info("FLOODGUARD worker pool shut down cleanly.");
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
