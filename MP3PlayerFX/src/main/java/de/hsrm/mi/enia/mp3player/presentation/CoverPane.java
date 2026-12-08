package de.hsrm.mi.enia.mp3player.presentation;

import java.io.ByteArrayInputStream;

import de.hsrm.mi.enia.mp3player.business.MP3Player;
import de.hsrm.mi.enia.mp3player.business.Track;
import eia.ui.ImageViewPane;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Coverbild mit Titel und Interpret des aktuellen Songs.
 * Das Bild waechst ueber die ImageViewPane mit der Fenstergroesse mit.
 *
 * Uebung 8 (Variante 1 "Daten setzen"): die CoverPane meldet sich am
 * currentTrackProperty des Players an. Bei jedem Songwechsel bekommt sie das
 * neue Track-Objekt und setzt Titel, Interpret und Cover ueber die Setter der
 * UI-Elemente. Das passt, weil sich die Daten eines Tracks nicht aendern.
 */
public class CoverPane extends BorderPane {

    // eingebettete Cover haben oft 3000 px und mehr; beim Laden verkleinern,
    // damit nicht jedes Bild viele MB Speicher belegt
    private static final double MAX_COVER_SIZE = 600;

    private ImageView coverView;
    private ImageViewPane coverViewPane;
    // wird angezeigt, wenn der Song kein Coverbild hat (Icon aus application.css)
    private Label placeholder;
    private Label titleLabel;
    private Label artistLabel;

    public CoverPane(MP3Player player) {
        getStyleClass().add("cover-pane");

        coverView = new ImageView();
        coverView.setPreserveRatio(true);
        coverView.setSmooth(true);
        // ImageView skaliert nicht von selbst mit, daher in die ImageViewPane einbetten
        coverViewPane = new ImageViewPane(coverView);

        placeholder = new Label();
        placeholder.setId("cover-placeholder");

        StackPane imageArea = new StackPane(placeholder, coverViewPane);
        imageArea.getStyleClass().add("cover-card");
        imageArea.setPadding(new Insets(16));
        imageArea.setMinSize(0, 0);

        titleLabel = new Label();
        titleLabel.getStyleClass().add("song-title");
        artistLabel = new Label();
        artistLabel.getStyleClass().add("song-artist");
        // lange Titel werden mit "..." gekuerzt, statt das Fenster breiter zu druecken
        titleLabel.setMinWidth(0);
        artistLabel.setMinWidth(0);

        VBox info = new VBox(4, titleLabel, artistLabel);
        info.setAlignment(Pos.CENTER);
        info.setPadding(new Insets(16, 0, 0, 0));

        setCenter(imageArea);
        setBottom(info);

        // Songwechsel: Listener am Track-Property, Ausfuehrung im Application Thread
        FxThread.observe(player.currentTrackProperty(), this::show);
    }

    private void show(Track track) {
        if (track == null) {
            titleLabel.setText("Kein Song ausgewaehlt");
            artistLabel.setText("");
            coverView.setImage(null);
            placeholder.setVisible(true);
            return;
        }
        titleLabel.setText(track.getTitle());
        artistLabel.setText(track.getArtist().isEmpty() ? "Unbekannter Interpret" : track.getArtist());

        Image cover = null;
        if (track.getCover() != null) {
            // verkleinert laden: Seitenverhaeltnis bleibt, glatte Skalierung
            cover = new Image(new ByteArrayInputStream(track.getCover()), MAX_COVER_SIZE, MAX_COVER_SIZE, true, true);
            // z.B. WebP kann JavaFX nicht lesen -> Platzhalter anzeigen
            if (cover.isError()) {
                cover = null;
            }
        }
        coverView.setImage(cover);
        placeholder.setVisible(cover == null);
    }
}
