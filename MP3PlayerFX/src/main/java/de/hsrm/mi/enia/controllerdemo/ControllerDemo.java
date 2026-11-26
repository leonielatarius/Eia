package de.hsrm.mi.enia.controllerdemo;

import javafx.application.Application;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;

/**
 * Uebung 6, Teil 1: die drei ueblichen Formen, einen Controller umzusetzen,
 * an einer kleinen Applikation mit zwei Buttons ausprobiert.
 *
 * <ul>
 * <li>zustandslos: Lambda-Ausdruck, gibt nur aus, dass er aufgerufen wurde</li>
 * <li>zustandsbehaftet: anonyme Klasse, zaehlt die Klicks</li>
 * <li>zustandsbehaftet und ruecksetzbar: Member-Klasse {@link ClickCounter},
 * ueber eine Variable erreichbar, damit der Reset-Button sie zuruecksetzen kann</li>
 * </ul>
 *
 * Gestartet wird ueber {@link ControllerDemoStarter}.
 */
public class ControllerDemo extends Application {

    private Button countButton;
    private Button resetButton;
    // ueber diese Variable ist der Zaehl-Controller von aussen ansprechbar
    private ClickCounter clickCounter;

    @Override
    public void start(Stage primaryStage) {
        countButton = new Button("0 Klicks");
        resetButton = new Button("Reset");

        // 1. zustandsloser Controller als Lambda-Ausdruck:
        // kein eigener Zustand, nur eine Ausgabe -> eine Zeile reicht
        countButton.addEventHandler(ActionEvent.ACTION, e -> System.out.println("Lambda-Controller aufgerufen"));

        // 2. zustandsbehafteter Controller als anonyme Klasse:
        // das Attribut clicks ist der innere Zustand. Von aussen kommt man nicht an
        // dieses Objekt heran (keine Variable, kein Klassenname), daher kann es
        // auch niemand zuruecksetzen.
        countButton.addEventHandler(ActionEvent.ACTION, new EventHandler<ActionEvent>() {
            private int clicks = 0;

            @Override
            public void handle(ActionEvent event) {
                clicks++;
                System.out.println("Anonyme Klasse: " + clicks + " Klicks (wird nie zurueckgesetzt)");
            }
        });

        // 3. zustandsbehafteter Controller als Member-Klasse, ueber eine Variable erreichbar
        clickCounter = new ClickCounter();
        countButton.addEventHandler(ActionEvent.ACTION, clickCounter);

        // der zweite Button setzt nur den Zustand des Zaehl-Controllers zurueck
        resetButton.setOnAction(e -> clickCounter.reset());

        HBox root = new HBox(12, countButton, resetButton);
        root.setAlignment(Pos.CENTER);
        root.setPadding(new Insets(24));

        primaryStage.setTitle("Controller-Demo");
        primaryStage.setScene(new Scene(root, 320, 120));
        primaryStage.show();
    }

    /**
     * Member-Klasse (innere Klasse): hat einen Zustand (die Anzahl der Klicks),
     * kann auf die Attribute der aeusseren Klasse zugreifen (countButton) und
     * bietet mit reset() eine Methode, die von aussen aufgerufen werden kann.
     */
    private class ClickCounter implements EventHandler<ActionEvent> {

        private int clicks = 0;

        @Override
        public void handle(ActionEvent event) {
            clicks++;
            System.out.println("Member-Klasse: " + clicks + " Klicks");
            showClicks();
        }

        public void reset() {
            clicks = 0;
            System.out.println("Member-Klasse: zurueckgesetzt");
            showClicks();
        }

        private void showClicks() {
            countButton.setText(clicks + (clicks == 1 ? " Klick" : " Klicks"));
        }
    }
}
