package de.hsrm.mi.enia.mp3player.presentation;

import javafx.geometry.Pos;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;

/**
 * Umschalter zwischen den Haupt-Views (Player / Playlist), wie Tabs.
 * Jede Haupt-View hat ihre eigene Instanz, in der ihr eigener Tab aktiv ist.
 * Aussehen: Style-Klassen "nav-bar" und "nav-tab" in application.css.
 */
public class NavigationBar extends HBox {

    public NavigationBar(boolean playerActive, Runnable showPlayer, Runnable showPlaylist) {
        setAlignment(Pos.CENTER);
        getStyleClass().add("nav-bar");
        getChildren().addAll(
                createTab("Player", playerActive, showPlayer),
                createTab("Playlist", !playerActive, showPlaylist));
    }

    private ToggleButton createTab(String text, boolean active, Runnable action) {
        ToggleButton button = new ToggleButton(text);
        button.getStyleClass().add("nav-tab");
        button.setSelected(active);
        button.setFocusTraversable(false);
        button.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(button, Priority.ALWAYS);
        button.setOnAction(e -> {
            // die Markierung zeigt immer die View, zu der diese Leiste gehoert
            button.setSelected(active);
            if (!active) {
                action.run();
            }
        });
        return button;
    }
}
