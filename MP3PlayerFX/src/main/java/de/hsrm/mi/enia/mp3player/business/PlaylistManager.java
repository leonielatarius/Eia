package de.hsrm.mi.enia.mp3player.business;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import com.mpatric.mp3agic.ID3v1;
import com.mpatric.mp3agic.ID3v2;
import com.mpatric.mp3agic.Mp3File;

/**
 * Laedt Playlisten: aus einer M3U-Datei oder durch Scannen eines
 * Verzeichnisses. Die Metadaten der Tracks kommen per mp3agic aus den ID3-Tags.
 */
public class PlaylistManager {

    // Ersatz-Cover im Ordner des Songs, falls die MP3 selbst keins enthaelt
    // (entspricht dem Attribut coverFile der Playlist aus VL 02)
    private static final String[] FOLDER_COVER_NAMES = { "cover.jpg", "cover.png", "folder.jpg", "folder.png" };

    // Fehlermeldungen gehen an die GUI, ohne dass diese Klasse JavaFX kennt
    private Consumer<String> errorHandler = System.out::println;

    public void setErrorHandler(Consumer<String> errorHandler) {
        this.errorHandler = errorHandler;
    }

    /**
     * Laedt eine M3U-Datei. Relative Pfade in der Datei werden relativ zum
     * Verzeichnis der M3U-Datei aufgeloest.
     */
    public Playlist getPlaylist(String m3uFileName) {
        File m3uFile = new File(m3uFileName);
        Playlist playlist = new Playlist(m3uFile.getName());
        int missing = 0;
        for (File mp3 : readPlaylistEntries(m3uFileName)) {
            Track track = loadTrack(mp3);
            if (track != null) {
                playlist.addTrack(track);
            } else {
                missing++;
            }
        }
        if (missing > 0) {
            errorHandler.accept(missing + " Song(s) aus " + m3uFile.getName() + " nicht gefunden");
        }
        return playlist;
    }

    /**
     * Liest nur die Eintraege einer M3U-Datei (schnell, ohne die MP3s zu
     * oeffnen). Relative Pfade werden relativ zum Verzeichnis der M3U-Datei
     * aufgeloest. Grundlage fuer das schrittweise Laden (Uebung 7): danach wird
     * jeder Eintrag einzeln mit loadTrack geladen.
     */
    public List<File> readPlaylistEntries(String m3uFileName) {
        File m3uFile = new File(m3uFileName);
        List<File> entries = new ArrayList<>();
        List<String> lines;
        try {
            lines = Files.readAllLines(m3uFile.toPath(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            errorHandler.accept("Playlist konnte nicht gelesen werden: " + m3uFileName);
            return entries;
        }
        File baseDir = m3uFile.getAbsoluteFile().getParentFile();
        for (String line : lines) {
            line = line.trim();
            // #EXTM3U, #EXTINF usw. sind Kommentare, die Infos lesen wir aus den ID3-Tags
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            File mp3 = new File(line);
            if (!mp3.isAbsolute()) {
                mp3 = new File(baseDir, line);
            }
            entries.add(mp3);
        }
        return entries;
    }

    /**
     * Durchsucht rootDir rekursiv nach MP3-Dateien und liefert sie als Playlist.
     */
    public Playlist getAllTracks(String rootDir) {
        Playlist playlist = new Playlist("Alle Tracks");
        collectTracks(new File(rootDir), playlist);
        return playlist;
    }

    /**
     * Sucht default.m3u in den angegebenen Verzeichnissen und laedt die erste
     * gefundene. Liefert eine leere Playlist, wenn keine existiert.
     */
    public Playlist getDefaultPlaylist(String... searchDirs) {
        File m3u = findDefaultPlaylist(searchDirs);
        if (m3u != null) {
            return getPlaylist(m3u.getPath());
        }
        errorHandler.accept("Keine default.m3u gefunden");
        return new Playlist("Leer");
    }

    /** Erste default.m3u in den angegebenen Verzeichnissen, sonst null. */
    public File findDefaultPlaylist(String... searchDirs) {
        for (String dir : searchDirs) {
            File m3u = new File(dir, "default.m3u");
            if (m3u.isFile()) {
                return m3u;
            }
        }
        return null;
    }

    private void collectTracks(File dir, Playlist playlist) {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        Arrays.sort(files);
        for (File file : files) {
            if (file.isDirectory()) {
                collectTracks(file, playlist);
            } else if (file.getName().toLowerCase().endsWith(".mp3")) {
                Track track = loadTrack(file);
                if (track != null) {
                    playlist.addTrack(track);
                }
            }
        }
    }

    /**
     * Erzeugt einen Track aus einer MP3-Datei (Metadaten und Cover aus den
     * ID3-Tags). Liefert null, wenn die Datei nicht existiert.
     */
    public Track loadTrack(File file) {
        if (!file.isFile()) {
            System.out.println("Datei nicht gefunden, wird uebersprungen: " + file.getPath());
            return null;
        }
        String title = file.getName().replaceFirst("(?i)\\.mp3$", "");
        String artist = "";
        String album = "";
        long length = 0;
        byte[] cover = null;
        try {
            Mp3File mp3 = new Mp3File(file.getPath());
            length = mp3.getLengthInSeconds();
            // ID3v2 bevorzugen; ist ein Feld dort leer, den Wert aus ID3v1 nehmen
            ID3v2 v2 = mp3.hasId3v2Tag() ? mp3.getId3v2Tag() : null;
            ID3v1 v1 = mp3.hasId3v1Tag() ? mp3.getId3v1Tag() : null;
            title = firstNonEmpty(v2 != null ? v2.getTitle() : null, v1 != null ? v1.getTitle() : null, title);
            artist = firstNonEmpty(v2 != null ? v2.getArtist() : null, v1 != null ? v1.getArtist() : null);
            album = firstNonEmpty(v2 != null ? v2.getAlbum() : null, v1 != null ? v1.getAlbum() : null);
            // das Cover steht im APIC-Frame, den gibt es nur in ID3v2
            if (v2 != null) {
                cover = v2.getAlbumImage();
            }
        } catch (Exception e) {
            // keine lesbaren Tags: Dateiname als Titel verwenden
        }
        if (cover == null || cover.length == 0) {
            cover = readFolderCover(file.getParentFile());
        }
        return new Track(file.getPath(), title, artist, album, length, cover);
    }

    /** Liefert den ersten nicht leeren Wert (getrimmt), sonst "". */
    private static String firstNonEmpty(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return "";
    }

    /** Sucht cover.jpg o.ae. im Ordner des Songs; null, wenn keins da ist. */
    private byte[] readFolderCover(File dir) {
        if (dir == null) {
            return null;
        }
        for (String name : FOLDER_COVER_NAMES) {
            File coverFile = new File(dir, name);
            if (coverFile.isFile()) {
                try {
                    return Files.readAllBytes(coverFile.toPath());
                } catch (IOException e) {
                    // nicht lesbar: naechsten Namen versuchen
                }
            }
        }
        return null;
    }
}
