package de.hsrm.mi.enia.mp3player.presentation;

import java.util.function.Consumer;

import javafx.application.Platform;
import javafx.beans.value.ObservableValue;

/**
 * Uebung 8: Hilfsmethode, um Properties der Businesslogik zu beobachten.
 *
 * Der Player aendert seine Properties auch aus seinen eigenen Threads
 * (Abspiel-Thread, Positions-Thread). Ein ChangeListener laeuft immer in dem
 * Thread, der die Aenderung macht. Die View darf aber nur im JavaFX
 * Application Thread geaendert werden. Deshalb reiht observe() jede
 * Aktualisierung mit Platform.runLater in den Application Thread ein.
 */
public final class FxThread {

    private FxThread() {
    }

    /**
     * Meldet einen ChangeListener an property an. Bei jeder Aenderung wird
     * action im Application Thread mit dem dann aktuellen Wert ausgefuehrt.
     * Zusaetzlich wird action sofort einmal mit dem jetzigen Wert aufgerufen,
     * damit die Anzeige von Anfang an stimmt.
     *
     * Es wird bewusst der Wert zum Ausfuehrungszeitpunkt genommen (nicht
     * newValue): kommen mehrere Aenderungen schnell nacheinander aus
     * verschiedenen Threads, zeigt die View so nie einen veralteten Wert.
     */
    public static <T> void observe(ObservableValue<T> property, Consumer<T> action) {
        property.addListener((observable, oldValue, newValue) -> run(() -> action.accept(property.getValue())));
        run(() -> action.accept(property.getValue()));
    }

    /** Fuehrt action im Application Thread aus (sofort, wenn man schon darin ist). */
    public static void run(Runnable action) {
        if (Platform.isFxApplicationThread()) {
            action.run();
        } else {
            Platform.runLater(action);
        }
    }
}
