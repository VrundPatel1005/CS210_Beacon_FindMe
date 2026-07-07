package beacon;

import beacon.ui.App;
import javafx.application.Application;

// Plain entry point. Kept separate from the JavaFX App class so the jar has a normal main method
// that simply hands control to JavaFX.
public class Main {
    // Entry point. Launches the JavaFX application.
    public static void main(String[] args) {
        Application.launch(App.class, args);
    }
}
