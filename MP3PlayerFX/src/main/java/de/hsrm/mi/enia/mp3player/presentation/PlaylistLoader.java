package de.hsrm.mi.enia.mp3player.presentation;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import de.hsrm.mi.enia.mp3player.business.MP3Player;
import de.hsrm.mi.enia.mp3player.business.Playlist;
import de.hsrm.mi.enia.mp3player.business.PlaylistManager;
import de.hsrm.mi.enia.mp3player.business.Track;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.concurrent.Task;

/**
 * Uebung 7: laedt Playlisten nebenlaeufig, damit die GUI reaktionsfaehig
 * bleibt (viele Songs, langsames Netzlaufwerk).
 *
 * Das Laden selbst (mp3agic liest jede Datei) laeuft in einer
 * javafx.concurrent.Task in einem eigenen Thread.
 *
 * Erweiterung: die Playlist fuellt sich Schritt fuer Schritt. Die Task
 * veroeffentlicht alle STEP Songs die bis dahin geladenen Tracks ueber ihr
 * Value-Property (updateValue). Ein Listener auf diesem Property laeuft im
 * Application Thread und haengt die neuen Tracks an die Playlist des Players
 * an. So erscheinen die ersten Songs sofort und koennen schon abgespielt
 * werden, waehrend der Rest noch laedt.
 *
 * Darf erst ab start() benutzt werden, weil die Task den Application Thread
 * braucht (in init() gibt es ihn noch nicht).
 */
public class PlaylistLoader {

    // nach so vielen Songs wird der bisherige Stand veroeffentlicht
    private static final int STEP = 5;

    private MP3Player player;
    private PlaylistManager playlistManager;
    // zeigt Meldungen in der GUI an, wird im Application Thread aufgerufen
    private Consumer<String> messageHandler;
    // Fortschritt als Text, z.B. "Lade 12/34 ..."; leer, wenn nichts laedt
    private ReadOnlyStringWrapper status = new ReadOnlyStringWrapper("");
    // die gerade laufende Task, damit sie bei einer neuen Playlist abgebrochen wird
    private Task<List<Track>> currentTask;

    public PlaylistLoader(MP3Player player, PlaylistManager playlistManager, Consumer<String> messageHandler) {
        this.player = player;
        this.playlistManager = playlistManager;
        this.messageHandler = messageHandler;
    }

    public ReadOnlyStringProperty statusProperty() {
        return status.getReadOnlyProperty();
    }

    /**
     * Laedt die M3U-Datei Schritt fuer Schritt im Hintergrund. Der Player
     * bekommt sofort eine leere Playlist mit dem Namen der Datei, die sich
     * dann fuellt.
     */
    public void loadM3u(File m3uFile) {
        // laeuft noch ein Laden fuer eine andere Playlist: abbrechen
        if (currentTask != null) {
            currentTask.cancel();
        }
        Playlist target = new Playlist(m3uFile.getName());
        player.setPlaylist(target);

        Task<List<Track>> task = new Task<>() {
            @Override
            protected List<Track> call() {
                // laeuft im Hintergrund-Thread: hier keine GUI-Elemente aendern
                List<File> entries = playlistManager.readPlaylistEntries(m3uFile.getPath());
                List<Track> loaded = new ArrayList<>();
                int missing = 0;
                for (int i = 0; i < entries.size(); i++) {
                    if (isCancelled()) {
                        break;
                    }
                    Track track = playlistManager.loadTrack(entries.get(i));
                    if (track != null) {
                        loaded.add(track);
                    } else {
                        missing++;
                    }
                    updateMessage("Lade " + (i + 1) + "/" + entries.size() + " ...");
                    updateProgress(i + 1, entries.size());
                    // Zwischenstand veroeffentlichen (eine Kopie, damit die GUI
                    // nie eine Liste sieht, die gerade noch veraendert wird)
                    if ((i + 1) % STEP == 0) {
                        updateValue(List.copyOf(loaded));
                    }
                }
                if (missing > 0) {
                    updateMessage(missing + " Song(s) aus " + m3uFile.getName() + " nicht gefunden");
                }
                return List.copyOf(loaded);
            }
        };

        // jede Aenderung des Value-Property: neue Tracks anhaengen (Application Thread)
        task.valueProperty().addListener((obs, oldTracks, newTracks) -> {
            if (newTracks != null) {
                addNewTracks(target, newTracks);
            }
        });
        status.bind(task.messageProperty());

        task.setOnSucceeded(e -> {
            addNewTracks(target, task.getValue());
            String message = task.getMessage();
            finished(task);
            // z.B. "3 Song(s) aus default.m3u nicht gefunden"
            if (message != null && !message.startsWith("Lade")) {
                messageHandler.accept(message);
            }
        });
        task.setOnCancelled(e -> finished(task));
        task.setOnFailed(e -> {
            finished(task);
            messageHandler.accept("Playlist konnte nicht geladen werden: " + task.getException().getMessage());
        });

        currentTask = task;
        Thread thread = new Thread(task, "Playlist-Laden");
        // Daemon: haelt die Applikation beim Beenden nicht am Leben
        thread.setDaemon(true);
        thread.start();
    }

    /** Haengt die Tracks an, die target noch nicht hat (Application Thread). */
    private void addNewTracks(Playlist target, List<Track> tracks) {
        for (int i = target.size(); i < tracks.size(); i++) {
            player.addTrack(target, tracks.get(i));
        }
    }

    private void finished(Task<List<Track>> task) {
        // nur die aktuelle Task darf die Statusanzeige zuruecksetzen
        if (task == currentTask) {
            status.unbind();
            status.set("");
            currentTask = null;
        }
    }
}
