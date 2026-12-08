package de.hsrm.mi.enia.mp3player.presentation;

import de.hsrm.mi.enia.mp3player.business.MP3Player;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.layout.HBox;

/**
 * Lautstaerkeregler (0-100 %). Das Lautsprecher-Icon kommt aus application.css.
 *
 * Uebung 8: Slider -> Player ueber einen ChangeListener am valueProperty des
 * Sliders; Player -> Slider ueber das volumeProperty des Players. So bleiben
 * die beiden VolumePanes (Player- und Playlist-View) gleich.
 */
public class VolumePane extends HBox {

    private Slider slider;

    public VolumePane(MP3Player player) {
        super(4);
        setAlignment(Pos.CENTER);
        getStyleClass().add("volume-pane");

        Label icon = new Label();
        icon.setId("volume-icon");
        slider = new Slider(0, 100, player.getVolume() * 100);
        slider.setPrefWidth(100);
        // bei schmalem Fenster darf der Regler schrumpfen
        slider.setMinWidth(40);
        slider.valueProperty().addListener((obs, oldValue, newValue) -> player.volume(newValue.floatValue() / 100f));

        // Aenderungen der Lautstaerke (z.B. aus der anderen View) uebernehmen
        FxThread.observe(player.volumeProperty(), volume -> {
            if (!slider.isPressed() && !slider.isValueChanging()) {
                slider.setValue(volume.doubleValue() * 100);
            }
        });

        getChildren().addAll(icon, slider);
    }
}
