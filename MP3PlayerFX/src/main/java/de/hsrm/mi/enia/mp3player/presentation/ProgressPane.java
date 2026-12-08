package de.hsrm.mi.enia.mp3player.presentation;

import de.hsrm.mi.enia.mp3player.business.MP3Player;
import de.hsrm.mi.enia.mp3player.business.Track;
import javafx.beans.binding.Bindings;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;

/**
 * Aktuelle Position und Laenge des Songs mit einem Slider zum Spulen.
 *
 * Uebung 8: die Anzeige reagiert auf die Properties des Players
 * (positionProperty, lengthProperty) statt sie regelmaessig abzufragen.
 * Das Zeit-Label ist per Binding an den Slider gekoppelt.
 */
public class ProgressPane extends HBox {

    private MP3Player player;
    private Label positionLabel;
    private Label lengthLabel;
    private Slider slider;

    public ProgressPane(MP3Player player) {
        super(8);
        this.player = player;
        setAlignment(Pos.CENTER);
        getStyleClass().add("progress-pane");

        positionLabel = new Label("0:00");
        lengthLabel = new Label("0:00");
        positionLabel.getStyleClass().add("time-label");
        lengthLabel.getStyleClass().add("time-label");
        // feste Mindestbreite, damit der Slider nicht springt, wenn die Zeit laenger wird
        positionLabel.setMinWidth(36);
        lengthLabel.setMinWidth(36);
        positionLabel.setAlignment(Pos.CENTER_RIGHT);

        slider = new Slider(0, 1, 0);
        slider.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(slider, Priority.ALWAYS);

        // Binding: das Label zeigt immer den Wert des Sliders als m:ss,
        // auch waehrend der Benutzer zieht
        positionLabel.textProperty().bind(Bindings.createStringBinding(
                () -> Track.formatTime((long) slider.getValue() / 1000), slider.valueProperty()));

        // erst beim Loslassen spulen, nicht bei jedem Zwischenwert
        slider.setOnMouseReleased(e -> seekToSlider());
        // auch mit der Tastatur (Pfeiltasten auf dem fokussierten Slider)
        slider.setOnKeyReleased(e -> {
            if (e.getCode().isArrowKey() || e.getCode() == KeyCode.HOME || e.getCode() == KeyCode.END) {
                seekToSlider();
            }
        });

        // Laenge: neuer Song -> Skala und Label anpassen
        FxThread.observe(player.lengthProperty(), length -> {
            slider.setMax(Math.max(length.intValue(), 1));
            lengthLabel.setText(Track.formatTime(length.intValue() / 1000));
        });
        // Abspielzeit: kommt alle 250 ms vom Player (Variante 1 des Blatts)
        FxThread.observe(player.positionProperty(), position -> {
            // waehrend der Benutzer zieht, nicht vom Player ueberschreiben lassen
            if (!slider.isPressed() && !slider.isValueChanging()) {
                slider.setValue(position.intValue());
            }
        });

        getChildren().addAll(positionLabel, slider, lengthLabel);
    }

    private void seekToSlider() {
        player.seek((int) slider.getValue());
    }
}
