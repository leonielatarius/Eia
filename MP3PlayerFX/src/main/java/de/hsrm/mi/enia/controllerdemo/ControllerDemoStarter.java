package de.hsrm.mi.enia.controllerdemo;

import javafx.application.Application;

/**
 * Starter fuer die Controller-Demo. Eine eigene Klasse ohne "extends Application",
 * damit JavaFX auch vom normalen Klassenpfad aus startet (wie bei StarterApp).
 */
public class ControllerDemoStarter {
    public static void main(String[] args) {
        Application.launch(ControllerDemo.class, args);
    }
}
