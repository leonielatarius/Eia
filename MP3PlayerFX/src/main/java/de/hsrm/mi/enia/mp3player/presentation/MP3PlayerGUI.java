package de.hsrm.mi.enia.mp3player.presentation;

import java.io.File;
import java.util.function.Consumer;

import de.hsrm.mi.enia.mp3player.business.MP3Player;
import de.hsrm.mi.enia.mp3player.business.PlaylistManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.stage.Stage;

/**
 * JavaFX-Applikation. Erzeugt die Businessklassen und die beiden Haupt-Views
 * (Player, Playlist), verwaltet sie zentral und wechselt zwischen ihnen,
 * indem die jeweilige View als Root der Szene gesetzt wird.
 *
 * Seit Uebung 8 gibt es keine Timeline mehr, die den Player regelmaessig
 * abfragt: die Views melden sich an den Properties des Players an und werden
 * bei jeder Aenderung informiert.
 */
public class MP3PlayerGUI extends Application {

    // hier wird default.m3u gesucht. Das Arbeitsverzeichnis haengt davon ab, wie
    // gestartet wird: Gradle startet in MP3PlayerFX/, VS Code im Workspace-Ordner.
    private static final String[] PLAYLIST_DIRS = { ".", "../Player", "Player" };

    private MP3Player player;
    private PlaylistManager playlistManager;
    private PlaylistLoader playlistLoader;
    private PlayerView playerView;
    private PlaylistView playlistView;
    private Scene scene;

    @Override
    public void init() {
        // Initialisierung der Businessklassen. Die Playlist wird hier noch NICHT
        // geladen: das passiert nebenlaeufig in start() (Uebung 7), weil eine
        // FX-Task den Application Thread braucht, den es in init() noch nicht gibt.
        playlistManager = new PlaylistManager();
        player = new MP3Player();
    }

    @Override
    public void start(Stage primaryStage) throws Exception {
        // Meldungen der Businessklassen koennen aus anderen Threads kommen
        // (Abspiel-Thread, Playlist-Laden). Die View darf aber nur im
        // Application Thread geaendert werden -> mit Platform.runLater einreihen.
        Consumer<String> threadSafeMessage = message -> Platform.runLater(() -> showMessage(message));
        playlistManager.setErrorHandler(threadSafeMessage);
        player.setErrorHandler(threadSafeMessage);
        playlistLoader = new PlaylistLoader(player, playlistManager, this::showMessage);

        // die Haupt-Views werden hier zentral erzeugt und verwaltet
        playerView = new PlayerView(player, this::showPlayerView, this::showPlaylistView);
        playlistView = new PlaylistView(player, playlistLoader, this::showPlayerView, this::showPlaylistView);

        // eine der Haupt-Views ist die Root der Szene
        scene = new Scene(playerView, 420, 640);
        // Erscheinungsbild (Farben, Schrift, Icons) kommt aus dem Stylesheet
        scene.getStylesheets().add(getClass().getResource("/application.css").toExternalForm());

        primaryStage.setTitle("MP3 Player");
        // so breit, dass die Bedienleiste mit allen Icons immer ganz hineinpasst
        primaryStage.setMinWidth(380);
        primaryStage.setMinHeight(480);
        primaryStage.setScene(scene);
        primaryStage.show();

        // Standard-Playlist nebenlaeufig und schrittweise laden: das Fenster ist
        // sofort da, die Songs erscheinen nach und nach
        File defaultPlaylist = playlistManager.findDefaultPlaylist(PLAYLIST_DIRS);
        if (defaultPlaylist != null) {
            playlistLoader.loadM3u(defaultPlaylist);
        } else {
            showMessage("Keine default.m3u gefunden");
        }
    }

    private void showPlayerView() {
        scene.setRoot(playerView);
    }

    private void showPlaylistView() {
        scene.setRoot(playlistView);
    }

    /** Fehlermeldung in der gerade sichtbaren View als Ebene einblenden. */
    private void showMessage(String message) {
        if (scene.getRoot() == playlistView) {
            playlistView.showMessage(message);
        } else {
            playerView.showMessage(message);
        }
    }

    @Override
    public void stop() {
        // Beenden moeglicher Prozesse - z.B. das Abspielen von Songs
        player.close();
    }
}
