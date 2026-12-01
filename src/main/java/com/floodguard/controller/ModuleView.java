package com.floodguard.controller;

import javafx.scene.Node;

/**
 * Contract for each navigable JavaFX module view inside the FLOODGUARD main shell.
 */
public interface ModuleView {

    Node getView();

    String getTitle();

    String getSubtitle();

    void refresh();
}
