package de.hsrm.mi.enia.mp3player.business;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/**
 * Eine Playlist mit Namen und den Tracks in ihrer Reihenfolge.
 *
 * Uebung 8: die Tracks liegen in einer ObservableList (javafx.collections,
 * kein GUI-Code). Die ListView der PlaylistView synchronisiert sich per
 * Binding mit dieser Liste, so erscheint jeder neu geladene Track sofort.
 */
public class Playlist {

    private String name;
    private ObservableList<Track> tracks = FXCollections.observableArrayList();

    public Playlist(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    public void addTrack(Track track) {
        tracks.add(track);
    }

    public Track getTrack(int index) {
        return tracks.get(index);
    }

    /** Die Tracks als beobachtbare Liste, z.B. fuer ein Binding an eine ListView. */
    public ObservableList<Track> getTracks() {
        return tracks;
    }

    public int size() {
        return tracks.size();
    }

    public boolean isEmpty() {
        return tracks.isEmpty();
    }
}
