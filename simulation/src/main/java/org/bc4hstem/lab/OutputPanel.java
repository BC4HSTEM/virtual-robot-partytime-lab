package org.bc4hstem.lab;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.util.concurrent.ConcurrentLinkedQueue;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TitledPane;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;

/**
 * The app's own output (what it prints, errors included) in a panel at the bottom of its window, collapsed until
 * opened. Launched from Android Studio's Run menu the apps run on their own, so their output goes to a log file
 * instead of the Run window; this puts it back in front of the student. The output still goes where it went before
 * (the terminal or the log file).
 *
 * <p>Call {@link #capture()} first thing in main, so start-up messages are kept too.
 */
public final class OutputPanel {
    private static final int MAX_CHARS = 200_000;
    private static final ConcurrentLinkedQueue<String> pending = new ConcurrentLinkedQueue<>();
    private static final StringBuilder kept = new StringBuilder();   // everything so far, for a panel made later
    private static volatile boolean sawError;
    private static boolean captured;

    private OutputPanel() {}

    /** Copy System.out and System.err into the panel as well. Safe to call more than once. */
    public static synchronized void capture() {
        if (captured) return;
        captured = true;
        // Same character set as before, so the terminal and the log file read exactly as they did.
        PrintStream out = System.out, err = System.err;
        System.setOut(new PrintStream(new Tee(out, false), true, out.charset()));
        System.setErr(new PrintStream(new Tee(err, true), true, err.charset()));
    }

    /**
     * The panel. With {@code growWindow}, opening it makes the window taller instead of squeezing what's above it
     * (the simulator's field has a fixed size).
     */
    public static TitledPane create(Stage stage, boolean growWindow) {
        TextArea text = new TextArea();
        text.setEditable(false);
        text.setWrapText(true);
        text.setPrefRowCount(10);
        text.setStyle("-fx-font-family: 'Consolas', 'Menlo', monospace; -fx-font-size: 12px;");
        VBox.setVgrow(text, Priority.ALWAYS);
        synchronized (kept) {
            pending.clear();   // already in kept: showing both doubled the start-up lines
            text.setText(kept.toString());
        }

        Label hint = new Label("What the app prints, errors included. Select text to copy it.");
        hint.setStyle("-fx-opacity: 0.7;");
        Button copy = new Button("Copy all");
        copy.setOnAction(e -> {
            ClipboardContent c = new ClipboardContent();
            c.putString(text.getText());
            Clipboard.getSystemClipboard().setContent(c);
        });
        Button clear = new Button("Clear");
        clear.setOnAction(e -> {
            text.clear();
            synchronized (kept) {
                kept.setLength(0);
            }
        });
        Region grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);
        HBox bar = new HBox(8, hint, grow, copy, clear);
        bar.setAlignment(Pos.CENTER_LEFT);
        VBox body = new VBox(6, bar, text);
        body.setPadding(new Insets(6));

        TitledPane pane = new TitledPane("Output", body);
        pane.setExpanded(false);
        pane.setAnimated(false);
        if (growWindow) {
            double extra = 220;
            pane.expandedProperty().addListener((o, was, now) -> stage.setHeight(stage.getHeight() + (now ? extra : -extra)));
        }

        // Move new lines in a few times a second: printing from robot code can be fast and from any thread.
        Timeline flush = new Timeline(new KeyFrame(Duration.millis(250), e -> {
            StringBuilder add = new StringBuilder();
            for (String s; (s = pending.poll()) != null; ) add.append(s);
            if (!add.isEmpty()) {
                text.appendText(add.toString());
                if (text.getLength() > MAX_CHARS) text.deleteText(0, text.getLength() - MAX_CHARS);
            }
            if (sawError) {
                sawError = false;
                pane.setText("Output: an error was printed");
                if (!pane.isExpanded()) pane.setExpanded(true);
            }
        }));
        flush.setCycleCount(Timeline.INDEFINITE);
        flush.play();
        pane.expandedProperty().addListener((o, was, now) -> { if (!now) pane.setText("Output"); });
        // -Plab.outputOpen: start with it open (for pictures in the docs, or a student who always wants it).
        if (System.getProperty("lab.outputOpen") != null) javafx.application.Platform.runLater(() -> pane.setExpanded(true));
        return pane;
    }

    private static void add(String line, boolean err) {
        synchronized (kept) {
            pending.add(line);
            kept.append(line);
            if (kept.length() > MAX_CHARS) kept.delete(0, kept.length() - MAX_CHARS);
        }
        // JavaFX's own start-up warnings go to stderr too; only real trouble should open the panel.
        if (err && (line.contains("Exception") || line.contains("Error") || line.startsWith("\tat "))) sawError = true;
    }

    /** Passes bytes on unchanged and hands each finished line to the panel. */
    private static final class Tee extends OutputStream {
        private final PrintStream original;
        private final boolean err;
        private final ByteArrayOutputStream line = new ByteArrayOutputStream();

        Tee(PrintStream original, boolean err) {
            this.original = original;
            this.err = err;
        }

        @Override
        public synchronized void write(int b) {
            try {
                original.write(b);
            } catch (Exception ignored) {
                // the terminal or log went away; the panel still works
            }
            line.write(b);
            if (b == '\n') endLine();
        }

        @Override
        public synchronized void write(byte[] b, int off, int len) {
            try {
                original.write(b, off, len);
            } catch (Exception ignored) {
                // as above
            }
            for (int i = off; i < off + len; i++) {
                line.write(b[i]);
                if (b[i] == '\n') endLine();
            }
        }

        @Override
        public synchronized void flush() {
            try {
                original.flush();
            } catch (Exception ignored) {
                // as above
            }
        }

        private void endLine() {
            add(line.toString(original.charset()), err);
            line.reset();
        }
    }
}
