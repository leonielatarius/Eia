package de.hsrm.mi.enia.mp3player.business;

/**
 * Zustaende des MP3Players (Uebung 8). Die GUI meldet sich am
 * stateProperty() des Players an und reagiert auf jeden Wechsel.
 */
public enum PlayerState {
    /** ein Song laeuft */
    PLAYING,
    /** angehalten, play() setzt an derselben Stelle fort */
    PAUSED,
    /** gestoppt bzw. Playlist zu Ende: Zeit steht auf 0 */
    STOPPED
}
