package de.hsrm.mi.enia.mp3player.business;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

import de.hsrm.mi.eibo.simpleplayer.SimpleAudioPlayer;
import de.hsrm.mi.eibo.simpleplayer.SimpleMinim;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyDoubleWrapper;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;

/**
 * Businesslogik des Players: verwaltet die aktuelle Playlist und spielt sie ab.
 *
 * Uebung 7: Minim laeuft blockierend. Jeder Song wird in einem eigenen
 * Abspiel-Thread gestartet; dessen play()-Aufruf kehrt erst zurueck, wenn der
 * Song zu Ende ist oder pausiert wurde. Danach entscheidet der Thread, ob
 * automatisch weitergeschaltet wird.
 *
 * Uebung 8: der Player ist eine JavaFX-Bean. Alles, was die GUI anzeigt, gibt
 * es als beobachtbares Property (aktueller Track, Zustand, Abspielzeit, Laenge,
 * Shuffle, Repeat, Lautstaerke, Playlist). Nach aussen werden nur ReadOnly-
 * Properties herausgegeben (Wrapper-Muster aus VL 08): aendern kann man den
 * Player weiterhin nur ueber seine Methoden.
 *
 * Wichtig: die Properties werden auch aus dem Abspiel- und dem Positions-
 * Thread geaendert. Listener werden in dem Thread aufgerufen, der die
 * Aenderung macht. Die GUI muss ihre Aktualisierung daher mit
 * Platform.runLater in den Application Thread einreihen. Der Player selbst
 * benutzt nur javafx.beans / javafx.collections, keine GUI-Klassen.
 *
 * Die oeffentlichen Methoden sind synchronized, weil sie aus mehreren Threads
 * aufgerufen werden.
 */
public class MP3Player {

    // untere Grenze fuer die Verstaerkung, entspricht praktisch "stumm"
    private static final float MIN_GAIN_DB = -80f;
    // skipBack startet den Song neu, wenn er schon laenger als 3 s laeuft
    private static final int RESTART_THRESHOLD_MS = 3000;
    // so oft meldet der Player die aktuelle Abspielzeit (Variante 1 des Blatts)
    private static final int POSITION_INTERVAL_MS = 250;

    private SimpleMinim minim;
    private SimpleAudioPlayer audioPlayer;

    // Zustand fuer die Playlist
    // Abspielreihenfolge als Indizes in die Playlist (bei shuffle gemischt)
    private List<Integer> order = new ArrayList<>();
    // Position in order, nicht direkt in der Playlist
    private int orderPosition = 0;
    // true, solange der aktuelle Track geladen ist und fortgesetzt werden kann
    private boolean trackLoaded = false;

    // Jeder Start eines Abspiel-Threads bekommt eine neue Nummer. Pause, Stop,
    // Skip usw. erhoehen sie ebenfalls. Endet ein Thread und seine Nummer ist
    // nicht mehr die aktuelle, wurde er abgebrochen -> nicht weiterschalten.
    private int playbackId = 0;

    // meldet regelmaessig die Abspielzeit, laeuft bis close()
    private Thread positionThread;

    private Consumer<String> errorHandler = System.out::println;
    private Random random = new Random();

    // ---------------- Properties (Uebung 8) ----------------
    private ReadOnlyObjectWrapper<Playlist> playlist = new ReadOnlyObjectWrapper<>(this, "playlist");
    private ReadOnlyObjectWrapper<Track> currentTrack = new ReadOnlyObjectWrapper<>(this, "currentTrack");
    private ReadOnlyObjectWrapper<PlayerState> state = new ReadOnlyObjectWrapper<>(this, "state", PlayerState.STOPPED);
    // Abspielzeit und Laenge in Millisekunden
    private ReadOnlyIntegerWrapper position = new ReadOnlyIntegerWrapper(this, "position", 0);
    private ReadOnlyIntegerWrapper length = new ReadOnlyIntegerWrapper(this, "length", 0);
    private ReadOnlyBooleanWrapper shuffle = new ReadOnlyBooleanWrapper(this, "shuffle", false);
    private ReadOnlyBooleanWrapper repeat = new ReadOnlyBooleanWrapper(this, "repeat", false);
    // Lautstaerke im Bereich [0, 1]
    private ReadOnlyDoubleWrapper volume = new ReadOnlyDoubleWrapper(this, "volume", 0.7);
    // true, sobald die aktuelle Playlist mindestens einen Track hat
    private ReadOnlyBooleanWrapper hasTracks = new ReadOnlyBooleanWrapper(this, "hasTracks", false);

    public MP3Player() {
        // ohne true: play() blockiert, das Threading machen wir selbst (Uebung 7)
        minim = new SimpleMinim();
        startPositionThread();
    }

    public ReadOnlyObjectProperty<Playlist> playlistProperty() {
        return playlist.getReadOnlyProperty();
    }

    /** Der aktuelle Track; meldet jeden Songwechsel mit dem neuen Track-Objekt. */
    public ReadOnlyObjectProperty<Track> currentTrackProperty() {
        return currentTrack.getReadOnlyProperty();
    }

    public ReadOnlyObjectProperty<PlayerState> stateProperty() {
        return state.getReadOnlyProperty();
    }

    /** Aktuelle Abspielzeit in Millisekunden, alle 250 ms aktualisiert. */
    public ReadOnlyIntegerProperty positionProperty() {
        return position.getReadOnlyProperty();
    }

    /** Laenge des aktuellen Songs in Millisekunden. */
    public ReadOnlyIntegerProperty lengthProperty() {
        return length.getReadOnlyProperty();
    }

    public ReadOnlyBooleanProperty shuffleProperty() {
        return shuffle.getReadOnlyProperty();
    }

    public ReadOnlyBooleanProperty repeatProperty() {
        return repeat.getReadOnlyProperty();
    }

    public ReadOnlyDoubleProperty volumeProperty() {
        return volume.getReadOnlyProperty();
    }

    public ReadOnlyBooleanProperty hasTracksProperty() {
        return hasTracks.getReadOnlyProperty();
    }

    /**
     * Fehlermeldungen gehen an diesen Handler. Achtung: er kann auch aus dem
     * Abspiel-Thread aufgerufen werden (z.B. Datei fehlt beim Weiterschalten).
     */
    public synchronized void setErrorHandler(Consumer<String> errorHandler) {
        this.errorHandler = errorHandler;
    }

    public synchronized void setPlaylist(Playlist actPlaylist) {
        stop();
        playlist.set(actPlaylist);
        orderPosition = 0;
        trackLoaded = false;
        buildOrder();
        updateCurrentTrack();
    }

    /**
     * Haengt einen Track an die aktuelle Playlist an, waehrend sie noch
     * schrittweise geladen wird (Uebung 7, Erweiterung). target ist die
     * Playlist, fuer die geladen wird: wurde inzwischen eine andere gesetzt,
     * wird der Track verworfen. Bei Shuffle kommt der neue Track an eine
     * zufaellige Stelle hinter dem aktuellen Song.
     * Im Application Thread aufrufen, weil die ListView an die Tracks gebunden ist.
     */
    public synchronized void addTrack(Playlist target, Track track) {
        if (target != playlist.get()) {
            return;
        }
        target.addTrack(track);
        int newIndex = target.size() - 1;
        if (shuffle.get() && order.size() > orderPosition + 1) {
            int newPosition = orderPosition + 1 + random.nextInt(order.size() - orderPosition);
            order.add(newPosition, newIndex);
        } else {
            order.add(newIndex);
        }
        // der erste Track einer leeren Playlist wird zum aktuellen
        updateCurrentTrack();
    }

    public synchronized Playlist getPlaylist() {
        return playlist.get();
    }

    public synchronized boolean hasPlaylist() {
        return playlist.get() != null && !playlist.get().isEmpty();
    }

    /** Setzt den aktuellen Track fort bzw. startet ihn. */
    public synchronized void play() {
        if (state.get() == PlayerState.PLAYING) {
            return;
        }
        if (trackLoaded && audioPlayer != null) {
            startPlaybackThread();
            return;
        }
        if (!hasTracks()) {
            return;
        }
        playCurrent();
    }

    /** Spielt den Track mit dem angegebenen Index (ab 0) der Playlist ab. */
    public synchronized void playTrack(int playlistIndex) {
        if (!hasTracks()) {
            return;
        }
        if (playlistIndex < 0 || playlistIndex >= playlist.get().size()) {
            errorHandler.accept("Ungueltiger Track: " + playlistIndex);
            return;
        }
        orderPosition = order.indexOf(playlistIndex);
        playCurrent();
    }

    public synchronized void pause() {
        boolean wasPlaying = state.get() == PlayerState.PLAYING;
        haltPlayback();
        if (wasPlaying) {
            state.set(PlayerState.PAUSED);
        }
    }

    /** Anhalten und zurueck an den Songanfang. */
    public synchronized void stop() {
        haltPlayback();
        if (audioPlayer != null && trackLoaded) {
            audioPlayer.cue(0);
        }
        position.set(0);
        state.set(PlayerState.STOPPED);
    }

    public synchronized void skip() {
        if (!hasTracks()) {
            return;
        }
        if (!moveToNext()) {
            errorHandler.accept("Ende der Playlist erreicht");
            return;
        }
        playCurrent();
    }

    public synchronized void skipBack() {
        if (!hasTracks()) {
            return;
        }
        // wie bei ueblichen Playern: erst an den Anfang des aktuellen Songs
        if (trackLoaded && getPosition() > RESTART_THRESHOLD_MS) {
            seek(0);
            return;
        }
        if (orderPosition > 0) {
            orderPosition--;
        } else if (repeat.get()) {
            orderPosition = order.size() - 1;
        } else {
            seek(0);
            return;
        }
        playCurrent();
    }

    public synchronized void shuffle(boolean on) {
        shuffle.set(on);
        if (!hasPlaylist()) {
            // leere Playlist: keine Reihenfolge, nur den Modus merken
            return;
        }
        // der aktuelle Track bleibt der aktuelle, nur die Reihenfolge danach aendert sich
        int currentIndex = order.get(orderPosition);
        buildOrder();
        if (on) {
            order.remove(Integer.valueOf(currentIndex));
            order.add(0, currentIndex);
            orderPosition = 0;
        } else {
            orderPosition = currentIndex;
        }
    }

    public synchronized void repeat(boolean on) {
        repeat.set(on);
    }

    public synchronized boolean isShuffle() {
        return shuffle.get();
    }

    public synchronized boolean isRepeat() {
        return repeat.get();
    }

    public synchronized boolean isPlaying() {
        return state.get() == PlayerState.PLAYING;
    }

    public synchronized PlayerState getState() {
        return state.get();
    }

    public synchronized Track getCurrentTrack() {
        if (!hasPlaylist()) {
            return null;
        }
        return playlist.get().getTrack(order.get(orderPosition));
    }

    /** Index des aktuellen Tracks in der Playlist, -1 wenn keiner. */
    public synchronized int getCurrentIndex() {
        if (!hasPlaylist()) {
            return -1;
        }
        return order.get(orderPosition);
    }

    /** Aktuelle Abspielposition in Millisekunden (direkt vom Audio-Player). */
    public synchronized int getPosition() {
        return trackLoaded ? audioPlayer.position() : 0;
    }

    /** Laenge des aktuellen Songs in Millisekunden. */
    public synchronized int getLength() {
        return length.get();
    }

    /** Springt an eine Position im Song (Millisekunden). */
    public synchronized void seek(int milliseconds) {
        if (trackLoaded) {
            audioPlayer.cue(milliseconds);
            position.set(milliseconds);
        }
    }

    /**
     * Setzt die Lautstaerke im Bereich [0, 1].
     * Da setVolume nicht unterstuetzt wird, wird der Wert in dB umgerechnet
     * und ueber setGain gesetzt: gain = 20 * log10(value).
     */
    public synchronized void volume(float value) {
        if (value < 0f || value > 1f) {
            errorHandler.accept("Lautstaerke muss zwischen 0 und 1 liegen");
            return;
        }
        volume.set(value);
        if (audioPlayer != null) {
            applyVolume();
        }
    }

    public synchronized float getVolume() {
        return (float) volume.get();
    }

    /** Beendet das Abspielen endgueltig, z.B. beim Schliessen des Fensters. */
    public synchronized void close() {
        haltPlayback();
        state.set(PlayerState.STOPPED);
        // eigener Thread mit sleep: hier funktioniert interrupt() wie in VL 07
        positionThread.interrupt();
        minim.stop();
    }

    // ------------------------------------------------------------------
    // Threads
    // ------------------------------------------------------------------

    /**
     * Startet einen neuen Abspiel-Thread fuer den geladenen Track, ab dessen
     * aktueller Position. Der Thread blockiert in audioPlayer.play(), bis der
     * Song zu Ende ist oder pause() aufgerufen wird.
     */
    private void startPlaybackThread() {
        final int myId = ++playbackId;
        final SimpleAudioPlayer threadPlayer = audioPlayer;
        state.set(PlayerState.PLAYING);

        Thread thread = new Thread(() -> {
            synchronized (this) {
                // schon vor dem Start abgebrochen (z.B. sofort wieder pausiert)
                if (myId != playbackId) {
                    return;
                }
            }
            threadPlayer.play();
            playbackEnded(myId);
        }, "MP3Player-Wiedergabe-" + myId);
        // Daemon: haelt die Applikation beim Beenden nicht am Leben
        thread.setDaemon(true);
        thread.start();
    }

    /**
     * Variante 1 des Blatts: der Player meldet selbst alle 250 ms die aktuelle
     * Abspielzeit ueber positionProperty(). Ein einziger Thread fuer die ganze
     * Laufzeit, beendet mit interrupt() in close().
     */
    private void startPositionThread() {
        positionThread = new Thread(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                try {
                    Thread.sleep(POSITION_INTERVAL_MS);
                } catch (InterruptedException e) {
                    // close() wurde aufgerufen: Thread beenden
                    return;
                }
                updatePosition();
            }
        }, "MP3Player-Position");
        positionThread.setDaemon(true);
        positionThread.start();
    }

    private synchronized void updatePosition() {
        if (state.get() == PlayerState.PLAYING && trackLoaded) {
            // aendert sich der Wert, werden alle Listener informiert
            position.set(audioPlayer.position());
        }
    }

    /**
     * Haelt die Wiedergabe an, ohne dass automatisch weitergeschaltet wird:
     * die neue Nummer markiert den laufenden Thread als abgebrochen, pause()
     * laesst sein blockierendes play() zurueckkehren. Den neuen Zustand setzt
     * die aufrufende Methode.
     */
    private void haltPlayback() {
        playbackId++;
        if (audioPlayer != null && trackLoaded) {
            audioPlayer.pause();
        }
    }

    /**
     * Wird vom Abspiel-Thread aufgerufen, wenn sein play() zurueckkehrt.
     * Nur wenn der Thread noch der aktuelle ist, war es ein natuerliches
     * Songende; bei Pause, Stop, Skip, neuem Song oder neuer Playlist wurde
     * die Nummer inzwischen erhoeht.
     */
    private synchronized void playbackEnded(int id) {
        if (id != playbackId) {
            return;
        }
        if (moveToNext()) {
            playCurrent();
        } else {
            // letzter Song zu Ende (ohne Repeat): anhalten, Zeit auf 0,
            // Zustand STOPPED -> die GUI zeigt wieder das Play-Icon
            stop();
        }
    }

    /**
     * Geht in der Abspielreihenfolge einen Schritt weiter. Am Ende der
     * Playlist nur mit Repeat wieder an den Anfang; mit Shuffle wird fuer die
     * neue Runde neu gemischt. Liefert false, wenn es nicht weitergeht.
     */
    private boolean moveToNext() {
        if (orderPosition + 1 < order.size()) {
            orderPosition++;
            return true;
        }
        if (!repeat.get()) {
            return false;
        }
        if (shuffle.get()) {
            buildOrder();
        }
        orderPosition = 0;
        return true;
    }

    private void playCurrent() {
        haltPlayback();
        trackLoaded = false;
        // der neue Track wird sofort gemeldet, auch wenn das Laden scheitert
        updateCurrentTrack();
        position.set(0);
        Track track = getCurrentTrack();
        if (!new File(track.getFileName()).isFile()) {
            state.set(PlayerState.STOPPED);
            errorHandler.accept("Datei nicht gefunden: " + track.getFileName());
            return;
        }
        if (!load(track.getFileName())) {
            state.set(PlayerState.STOPPED);
            return;
        }
        // genaue Laenge vom Audio-Player statt aus den ID3-Daten
        length.set(audioPlayer.length());
        startPlaybackThread();
    }

    /**
     * Laedt die Datei in einen neuen SimpleAudioPlayer. Kann Minim die Datei
     * nicht oeffnen (defekte MP3, kein Audioausgang), steckt im
     * SimpleAudioPlayer kein Player: dann Fehlermeldung statt Absturz.
     */
    private boolean load(String fileName) {
        trackLoaded = false;
        try {
            audioPlayer = minim.loadMP3File(fileName);
            // loest bei fehlgeschlagenem Laden eine NullPointerException aus
            applyVolume();
        } catch (RuntimeException e) {
            audioPlayer = null;
            errorHandler.accept("Datei kann nicht abgespielt werden: " + fileName);
            return false;
        }
        trackLoaded = true;
        return true;
    }

    /** Meldet den aktuellen Track und seine Laenge ueber die Properties. */
    private void updateCurrentTrack() {
        Track track = getCurrentTrack();
        hasTracks.set(track != null);
        // ObjectProperty informiert nur, wenn es wirklich ein anderer Track ist
        currentTrack.set(track);
        if (!trackLoaded) {
            length.set(track == null ? 0 : (int) track.getLength() * 1000);
        }
    }

    private void applyVolume() {
        double value = volume.get();
        float gain = value == 0 ? MIN_GAIN_DB : (float) (20 * Math.log10(value));
        audioPlayer.setGain(Math.max(gain, MIN_GAIN_DB));
    }

    private void buildOrder() {
        order.clear();
        if (playlist.get() == null) {
            return;
        }
        for (int i = 0; i < playlist.get().size(); i++) {
            order.add(i);
        }
        if (shuffle.get()) {
            Collections.shuffle(order);
        }
    }

    private boolean hasTracks() {
        if (!hasPlaylist()) {
            errorHandler.accept("Keine Playlist geladen oder Playlist ist leer");
            return false;
        }
        return true;
    }
}
