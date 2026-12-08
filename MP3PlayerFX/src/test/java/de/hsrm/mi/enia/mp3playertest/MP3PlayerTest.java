package de.hsrm.mi.enia.mp3playertest;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import de.hsrm.mi.enia.mp3player.business.MP3Player;
import de.hsrm.mi.enia.mp3player.business.PlayerState;
import de.hsrm.mi.enia.mp3player.business.Playlist;
import de.hsrm.mi.enia.mp3player.business.PlaylistManager;
import de.hsrm.mi.enia.mp3player.business.Track;
import javafx.collections.ListChangeListener;

/**
 * Tests fuer die Businessklassen, die ohne Audioausgabe auskommen.
 */
class MP3PlayerTest {

    @TempDir
    Path tempDir;

    @Test
    void formatTimeZeigtMinutenUndSekunden() {
        assertEquals("3:08", Track.formatTime(188));
        assertEquals("0:05", Track.formatTime(5));
        assertEquals("10:00", Track.formatTime(600));
    }

    @Test
    void playlistSammeltTracks() {
        Playlist playlist = new Playlist("Test");
        assertTrue(playlist.isEmpty());
        Track track = new Track("a.mp3", "Titel", "Artist", "Album", 100, null);
        playlist.addTrack(track);
        assertEquals(1, playlist.size());
        assertEquals(track, playlist.getTrack(0));
    }

    @Test
    void m3uMitFehlendenDateienLiefertLeerePlaylistUndFehlermeldung() throws IOException {
        Path m3u = tempDir.resolve("test.m3u");
        Files.writeString(m3u, "#EXTM3U\n#EXTINF:221,Meret Becker - Grau\nmusic/grau.mp3\n", StandardCharsets.UTF_8);

        PlaylistManager manager = new PlaylistManager();
        List<String> errors = new ArrayList<>();
        manager.setErrorHandler(errors::add);

        Playlist playlist = manager.getPlaylist(m3u.toString());
        assertEquals("test.m3u", playlist.getName());
        assertTrue(playlist.isEmpty());
        assertEquals(1, errors.size());
    }

    @Test
    void m3uIgnoriertKommentareUndLeerzeilen() throws IOException {
        // eine "MP3" ohne gueltige Tags: der Dateiname wird zum Titel
        Files.createDirectories(tempDir.resolve("music"));
        Files.write(tempDir.resolve("music/song.mp3"), new byte[] { 0, 1, 2 });
        Path m3u = tempDir.resolve("liste.m3u");
        Files.writeString(m3u, "#EXTM3U\n\n#EXTINF:1,x\nmusic/song.mp3\n", StandardCharsets.UTF_8);

        Playlist playlist = new PlaylistManager().getPlaylist(m3u.toString());
        assertEquals(1, playlist.size());
        assertEquals("song", playlist.getTrack(0).getTitle());
    }

    @Test
    void ohneCoverIstCoverNull() throws IOException {
        Files.createDirectories(tempDir.resolve("music"));
        Files.write(tempDir.resolve("music/song.mp3"), new byte[] { 0, 1, 2 });
        Path m3u = tempDir.resolve("liste.m3u");
        Files.writeString(m3u, "music/song.mp3\n", StandardCharsets.UTF_8);

        Playlist playlist = new PlaylistManager().getPlaylist(m3u.toString());
        assertNull(playlist.getTrack(0).getCover());
    }

    @Test
    void coverJpgImOrdnerWirdAlsErsatzCoverGenommen() throws IOException {
        Files.createDirectories(tempDir.resolve("music"));
        Files.write(tempDir.resolve("music/song.mp3"), new byte[] { 0, 1, 2 });
        byte[] coverBytes = { 9, 8, 7, 6 };
        Files.write(tempDir.resolve("music/cover.jpg"), coverBytes);
        Path m3u = tempDir.resolve("liste.m3u");
        Files.writeString(m3u, "music/song.mp3\n", StandardCharsets.UTF_8);

        Playlist playlist = new PlaylistManager().getPlaylist(m3u.toString());
        assertArrayEquals(coverBytes, playlist.getTrack(0).getCover());
    }

    @Test
    void readPlaylistEntriesLiefertAlleEintraegeOhneDateienZuOeffnen() throws IOException {
        Path m3u = tempDir.resolve("liste.m3u");
        Files.writeString(m3u, "#EXTM3U\n\n#EXTINF:1,x\nmusic/a.mp3\nmusic/b.mp3\n", StandardCharsets.UTF_8);

        List<File> entries = new PlaylistManager().readPlaylistEntries(m3u.toString());
        assertEquals(2, entries.size());
        // relative Pfade werden relativ zur M3U-Datei aufgeloest
        assertEquals(tempDir.resolve("music/a.mp3").toFile().getAbsolutePath(), entries.get(0).getAbsolutePath());
    }

    @Test
    void findDefaultPlaylistSuchtInMehrerenOrdnern() throws IOException {
        Path dir = Files.createDirectories(tempDir.resolve("zwei"));
        Files.writeString(dir.resolve("default.m3u"), "", StandardCharsets.UTF_8);
        PlaylistManager manager = new PlaylistManager();
        File found = manager.findDefaultPlaylist(tempDir.resolve("eins").toString(), dir.toString());
        assertEquals(dir.resolve("default.m3u").toFile(), found);
        assertNull(manager.findDefaultPlaylist(tempDir.resolve("eins").toString()));
    }

    // ---------- Uebung 8: Properties des Players ----------

    @Test
    void playerMeldetTrackZustandUndLaengeUeberProperties() {
        MP3Player player = new MP3Player();
        try {
            List<Track> gemeldet = new ArrayList<>();
            player.currentTrackProperty().addListener((obs, alt, neu) -> gemeldet.add(neu));
            assertEquals(PlayerState.STOPPED, player.stateProperty().get());
            assertFalse(player.hasTracksProperty().get());

            Track a = new Track("a.mp3", "A", "", "", 100, null);
            Track b = new Track("b.mp3", "B", "", "", 200, null);
            Playlist playlist = new Playlist("p");
            playlist.addTrack(a);
            playlist.addTrack(b);
            player.setPlaylist(playlist);

            assertEquals(a, player.currentTrackProperty().get());
            assertEquals(List.of(a), gemeldet);
            // Laenge in ms, solange noch nichts geladen ist aus den ID3-Daten
            assertEquals(100_000, player.lengthProperty().get());
            assertTrue(player.hasTracksProperty().get());
            assertEquals(playlist, player.playlistProperty().get());

            player.shuffle(true);
            player.repeat(true);
            assertTrue(player.shuffleProperty().get());
            assertTrue(player.repeatProperty().get());
            player.volume(0.5f);
            assertEquals(0.5, player.volumeProperty().get(), 0.0001);
        } finally {
            player.close();
        }
    }

    @Test
    void schrittweiseAngehaengterTrackWirdGemeldet() {
        MP3Player player = new MP3Player();
        try {
            Playlist target = new Playlist("laedt");
            player.setPlaylist(target);
            assertEquals(null, player.currentTrackProperty().get());

            Track a = new Track("a.mp3", "A", "", "", 100, null);
            player.addTrack(target, a);
            assertEquals(a, player.currentTrackProperty().get());
            assertTrue(player.hasTracksProperty().get());

            // Track fuer eine Playlist, die nicht mehr aktuell ist, wird verworfen
            player.addTrack(new Playlist("alt"), new Track("b.mp3", "B", "", "", 1, null));
            assertEquals(1, target.size());
        } finally {
            player.close();
        }
    }

    @Test
    void playlistMeldetNeueTracksUeberObservableList() {
        Playlist playlist = new Playlist("p");
        int[] changes = { 0 };
        playlist.getTracks().addListener((ListChangeListener<Track>) change -> changes[0]++);
        playlist.addTrack(new Track("a.mp3", "A", "", "", 1, null));
        playlist.addTrack(new Track("b.mp3", "B", "", "", 1, null));
        assertEquals(2, changes[0]);
    }

    @Test
    void fehlendeDefaultPlaylistLiefertLeerePlaylist() {
        PlaylistManager manager = new PlaylistManager();
        List<String> errors = new ArrayList<>();
        manager.setErrorHandler(errors::add);
        Playlist playlist = manager.getDefaultPlaylist(tempDir.toString());
        assertTrue(playlist.isEmpty());
        assertEquals(1, errors.size());
    }
}
