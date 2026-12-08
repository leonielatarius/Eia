package de.hsrm.mi.enia.mp3player.presentation;

import java.io.File;

import de.hsrm.mi.enia.mp3player.business.MP3Player;
import de.hsrm.mi.enia.mp3player.business.Playlist;
import de.hsrm.mi.enia.mp3player.business.Track;
import javafx.beans.binding.Bindings;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

/**
 * Haupt-View "Playlist": Liste aller Songs, der aktuelle ist hervorgehoben.
 * Ein Klick auf einen Song spielt ihn ab. Fehlermeldungen liegen als eigene
 * Ebene (StackPane) ueber dem Inhalt.
 *
 * Uebung 8: die Items der ListView sind per Bindings.bindContent mit der
 * ObservableList der Playlist synchronisiert. Neue Tracks (schrittweises
 * Laden) erscheinen dadurch von selbst. Songwechsel kommen ueber das
 * currentTrackProperty des Players.
 */
public class PlaylistView extends StackPane {

    // eigene Pseudo-Klasse fuer die Zeile des gerade gespielten Songs
    private static final PseudoClass CURRENT = PseudoClass.getPseudoClass("current");

    private MP3Player player;
    // laedt Playlisten nebenlaeufig (Uebung 7)
    private PlaylistLoader playlistLoader;
    private Label nameLabel;
    private ListView<Track> listView;
    private SnackBar snackBar;
    // die Playlist, an deren Tracks die ListView gerade gebunden ist
    private Playlist boundPlaylist;

    public PlaylistView(MP3Player player, PlaylistLoader playlistLoader, Runnable showPlayer,
            Runnable showPlaylist) {
        this.player = player;
        this.playlistLoader = playlistLoader;

        getStyleClass().add("playlist-view");

        nameLabel = new Label();
        nameLabel.getStyleClass().add("headline");
        nameLabel.setMinWidth(0);
        // Fortschritt beim Laden, z.B. "Lade 12/34 ...", per Binding an die Task
        Label statusLabel = new Label();
        statusLabel.getStyleClass().add("time-label");
        statusLabel.setMinWidth(Label.USE_PREF_SIZE);
        statusLabel.textProperty().bind(playlistLoader.statusProperty());
        Button openButton = new Button("Playlist oeffnen");
        openButton.getStyleClass().add("text-button");
        openButton.setId("open-playlist-button");
        openButton.setMinWidth(Button.USE_PREF_SIZE);
        openButton.setOnAction(e -> openPlaylist());
        HBox spacer = new HBox();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(8, nameLabel, statusLabel, spacer, openButton);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(0, 0, 12, 0));

        listView = new ListView<>();
        listView.setCellFactory(list -> new TrackCell());
        listView.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                playTrack(listView.getSelectionModel().getSelectedIndex());
            }
        });

        ControlPane controlPane = new ControlPane(player);
        controlPane.setPadding(new Insets(12, 0, 0, 0));

        // Ebene 1: der eigentliche Inhalt
        BorderPane content = new BorderPane();
        NavigationBar navigationBar = new NavigationBar(false, showPlayer, showPlaylist);
        VBox.setMargin(navigationBar, new Insets(0, -16, 16, -16));
        content.setTop(new VBox(navigationBar, header));
        content.setCenter(listView);
        content.setBottom(controlPane);
        content.setPadding(new Insets(0, 16, 16, 16));

        // Ebene 2: Fehlermeldungen
        snackBar = new SnackBar();
        StackPane.setAlignment(snackBar, Pos.BOTTOM_CENTER);
        StackPane.setMargin(snackBar, new Insets(0, 16, 64, 16));

        getChildren().addAll(content, snackBar);

        // ---- Uebung 8: Listener an den Properties des Players ----
        FxThread.observe(player.playlistProperty(), this::showPlaylist);
        // anderer Song -> Zeilen neu zeichnen, damit die Hervorhebung :current mitwandert
        FxThread.observe(player.currentTrackProperty(), track -> listView.refresh());
    }

    public void showMessage(String message) {
        snackBar.show(message);
    }

    /**
     * Bindet die ListView an die Tracks der neuen Playlist (Binding statt
     * Kopieren): jede Aenderung der Playlist erscheint sofort in der Liste.
     */
    private void showPlaylist(Playlist playlist) {
        if (boundPlaylist != null) {
            Bindings.unbindContent(listView.getItems(), boundPlaylist.getTracks());
        }
        boundPlaylist = playlist;
        if (playlist == null) {
            listView.getItems().clear();
            nameLabel.setText("Keine Playlist");
            return;
        }
        Bindings.bindContent(listView.getItems(), playlist.getTracks());
        nameLabel.setText(playlist.getName());
    }

    private void playTrack(int index) {
        if (index >= 0) {
            player.playTrack(index);
        }
    }

    private void openPlaylist() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Playlist oeffnen");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("M3U-Playlist", "*.m3u"));
        File file = chooser.showOpenDialog(getScene().getWindow());
        if (file != null) {
            // nicht im Application Thread laden, sonst friert das Fenster bei grossen Playlisten ein
            playlistLoader.loadM3u(file);
        }
    }

    /**
     * Eine Zeile der Liste: Titel, Interpret und Laenge. Der aktuelle Song bekommt
     * die Pseudo-Klasse :current, das Hervorheben uebernimmt application.css.
     * Die Labels werden einmal pro Zelle angelegt; updateItem setzt nur die Texte
     * (Zellen werden von der ListView wiederverwendet, VL 09).
     */
    private class TrackCell extends ListCell<Track> {

        private Label title = new Label();
        private Label artist = new Label();
        private Label length = new Label();
        private HBox row;

        TrackCell() {
            getStyleClass().add("track-cell");
            // verhindert horizontales Scrollen bei langen Titeln, sie werden stattdessen gekuerzt
            setPrefWidth(0);
            setContentDisplay(ContentDisplay.GRAPHIC_ONLY);

            title.getStyleClass().add("track-title");
            artist.getStyleClass().add("track-artist");
            length.getStyleClass().add("track-length");
            length.setMinWidth(Label.USE_PREF_SIZE);
            VBox texts = new VBox(2, title, artist);
            texts.setMinWidth(0);
            HBox.setHgrow(texts, Priority.ALWAYS);
            row = new HBox(8, texts, length);
            row.setAlignment(Pos.CENTER_LEFT);

            // nur ein Klick auf einen Song spielt ihn ab (nicht auf Scrollbar oder leere Flaeche)
            setOnMouseClicked(e -> {
                if (!isEmpty() && e.getButton() == MouseButton.PRIMARY) {
                    playTrack(getIndex());
                }
            });
        }

        @Override
        protected void updateItem(Track track, boolean empty) {
            super.updateItem(track, empty);
            if (empty || track == null) {
                pseudoClassStateChanged(CURRENT, false);
                setGraphic(null);
                return;
            }
            pseudoClassStateChanged(CURRENT, track == player.currentTrackProperty().get());
            title.setText(track.getTitle());
            artist.setText(track.getArtist().isEmpty() ? "Unbekannter Interpret" : track.getArtist());
            length.setText(Track.formatTime(track.getLength()));
            setGraphic(row);
        }
    }
}
