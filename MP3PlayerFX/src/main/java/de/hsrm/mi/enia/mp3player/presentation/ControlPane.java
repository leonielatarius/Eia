package de.hsrm.mi.enia.mp3player.presentation;

import de.hsrm.mi.enia.mp3player.business.MP3Player;
import javafx.css.PseudoClass;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/**
 * Bedienleiste: Shuffle | Zurueck, Play/Pause, Stop, Weiter | Repeat, Lautstaerke.
 * Wird in der PlayerView und in der PlaylistView wiederverwendet.
 * Die Icons kommen aus application.css (Id des Buttons + Pseudo-Klasse).
 *
 * Die Listener sind direkt in dieser komplexen UI-Komponente definiert:
 * zustandslose als Lambda, der zustandsbehaftete Play/Pause-Listener als
 * Member-Klasse {@link PlayPauseController}.
 */
public class ControlPane extends HBox {

    // eigene Pseudo-Klasse: im CSS zeigt #play-button:playing das Pause-Icon
    private static final PseudoClass PLAYING = PseudoClass.getPseudoClass("playing");

    private MP3Player player;
    private ToggleButton shuffleButton;
    private Button playButton;
    private ToggleButton repeatButton;
    private VolumePane volumePane;
    // ueber diese Variable koennen andere Listener (Stop) den Play-Button zuruecksetzen
    private PlayPauseController playPauseController;

    public ControlPane(MP3Player player) {
        super(4);
        this.player = player;
        setAlignment(Pos.CENTER);
        getStyleClass().add("control-pane");

        Button skipBackButton = iconButton(new Button(), "skip-back-button", "Zurueck");
        playButton = iconButton(new Button(), "play-button", "Play");
        Button stopButton = iconButton(new Button(), "stop-button", "Stop");
        Button skipButton = iconButton(new Button(), "skip-button", "Weiter");
        shuffleButton = iconButton(new ToggleButton(), "shuffle-button", "Shuffle");
        repeatButton = iconButton(new ToggleButton(), "repeat-button", "Repeat");

        // zustandslose Listener: rufen nur eine Businessmethode auf -> Lambda
        skipButton.setOnAction(e -> player.skip());
        skipBackButton.setOnAction(e -> player.skipBack());
        shuffleButton.setOnAction(e -> player.shuffle(shuffleButton.isSelected()));
        repeatButton.setOnAction(e -> player.repeat(repeatButton.isSelected()));

        // zustandsbehafteter Listener: wechselt zwischen Play- und Pause-Funktion
        playPauseController = new PlayPauseController();
        playButton.setOnAction(playPauseController);

        // Stop ist zustandslos, muss aber den Play-Button wieder auf "Play" setzen
        stopButton.setOnAction(e -> {
            player.stop();
            playPauseController.reset();
        });

        volumePane = new VolumePane(player);

        // die Abstaende links und rechts wachsen mit, die Knoepfe bleiben in der Mitte
        Region leftSpacer = new Region();
        Region rightSpacer = new Region();
        HBox.setHgrow(leftSpacer, Priority.ALWAYS);
        HBox.setHgrow(rightSpacer, Priority.ALWAYS);

        getChildren().addAll(shuffleButton, leftSpacer, skipBackButton, playButton, stopButton, skipButton,
                rightSpacer, repeatButton, volumePane);
    }

    /** Gemeinsame Einstellungen aller Icon-Buttons: Style-Klasse, Id und Tooltip. */
    private <T extends ButtonBase> T iconButton(T button, String id, String tooltip) {
        button.getStyleClass().add("icon-button");
        button.setId(id);
        button.setTooltip(new Tooltip(tooltip));
        button.setAccessibleText(tooltip);
        // die Groesse ergibt sich aus dem Icon, Buttons sollen nicht gestaucht werden
        button.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        return button;
    }

    /**
     * Gleicht die Anzeige mit dem Player ab (wird regelmaessig von der GUI aufgerufen).
     * Noetig, weil sich der Zustand auch ohne Klick aendern kann: Songende, letzter
     * Song der Playlist oder ein Klick in der zweiten ControlPane der anderen View.
     */
    public void update() {
        playPauseController.setPlaying(player.isPlaying());
        shuffleButton.setSelected(player.isShuffle());
        repeatButton.setSelected(player.isRepeat());
        volumePane.update();
    }

    /**
     * Zustandsbehafteter Listener des Play-Buttons (Member-Klasse).
     * Zustand: ob der Button gerade die Play- oder die Pause-Funktion hat.
     * Danach richtet sich, was ein Klick ausloest und welches Symbol er zeigt.
     */
    private class PlayPauseController implements EventHandler<ActionEvent> {

        // false: Button zeigt "Play" und startet; true: Button zeigt "Pause" und pausiert
        private boolean playing = false;

        @Override
        public void handle(ActionEvent event) {
            if (playing) {
                player.pause();
            } else {
                player.play();
            }
            // nicht einfach umschalten: play() kann scheitern (z.B. leere Playlist)
            setPlaying(player.isPlaying());
        }

        /** Zurueck auf die Play-Funktion, z.B. nach Stop. */
        public void reset() {
            setPlaying(false);
        }

        public void setPlaying(boolean playing) {
            if (this.playing == playing) {
                return;
            }
            this.playing = playing;
            // Symbol: die Pseudo-Klasse :playing tauscht im CSS das Icon aus
            playButton.pseudoClassStateChanged(PLAYING, playing);
            String function = playing ? "Pause" : "Play";
            playButton.getTooltip().setText(function);
            playButton.setAccessibleText(function);
        }
    }
}
