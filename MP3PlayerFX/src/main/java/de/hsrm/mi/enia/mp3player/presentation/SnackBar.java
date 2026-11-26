package de.hsrm.mi.enia.mp3player.presentation;

import javafx.animation.PauseTransition;
import javafx.scene.control.Label;
import javafx.util.Duration;

/**
 * Fehlermeldungen als eingeblendete Ebene (Material-Design "Snackbar")
 * statt als Popup-Fenster. Verschwindet nach einigen Sekunden von selbst.
 * Aussehen: Style-Klasse "snackbar" in application.css.
 */
public class SnackBar extends Label {

    private PauseTransition hideTimer = new PauseTransition(Duration.seconds(4));

    public SnackBar() {
        getStyleClass().add("snackbar");
        setWrapText(true);
        setMaxWidth(360);
        // Klicks gehen durch die Meldung hindurch an die View darunter
        setMouseTransparent(true);
        setVisible(false);
        hideTimer.setOnFinished(e -> setVisible(false));
    }

    public void show(String message) {
        setText(message);
        setVisible(true);
        hideTimer.playFromStart();
    }
}
