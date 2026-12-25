package org.bc4hstem.lab.quest;

import java.io.IOException;
import java.nio.file.Path;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.ScrollEvent;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.Polygon;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.stage.Stage;

/**
 * The Garrett window: check your quest, ask for a hint, and talk it through with Garrett the Carrot. It sits beside
 * Android Studio and opens even when TeamCode doesn't compile (it's built in the quest source set, not with
 * TeamCode). Read-only: Garrett looks and explains; the student types every change. Open it with ./gradlew garrett
 * or the Garrett entry in Android Studio's run menu.
 */
public final class GarrettWindow extends Application {
    // Team colors (the mascot's): carrot, leaf, ink.
    static final String CARROT = "#F9A773";
    static final String LEAF = "#4DB583";
    static final String INK = "#373435";

    private Path repo;
    private String guide;
    private String model;
    private String prompt;
    private ChatSession chat;
    private boolean noCoach;

    private final VBox messages = new VBox(10);
    private final ScrollPane scroll = new ScrollPane(messages);
    private final Label status = new Label();
    private final TextField input = new TextField();
    private final Button send = new Button("Ask");
    private final Button check = new Button("Check my quest");
    private final Button hint = new Button("I'm stuck: give me a hint");

    @Override
    public void start(Stage stage) {
        var args = getParameters().getRaw();
        repo = Path.of(args.isEmpty() ? "." : args.get(0)).toAbsolutePath().normalize();
        guide = args.size() > 1 && !args.get(1).isBlank() ? args.get(1) : Guide.DEFAULT_NAME;
        model = args.size() > 2 ? args.get(2) : "";
        prompt = args.size() > 3 ? args.get(3) : "";

        Label name = new Label(guide);
        name.setFont(Font.font("System", FontWeight.BOLD, 18));
        name.setTextFill(Color.web(INK));
        Label role = new Label("your quest guide. I look and explain; you type every change.");
        role.setTextFill(Color.web(INK).deriveColor(0, 1, 1, 0.75));
        VBox titles = new VBox(2, name, role);
        Region grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);
        check.setOnAction(e -> runCheck());
        hint.setOnAction(e -> ask("I'm stuck. Give me a hint on my next step."));
        HBox header = new HBox(12, carrot(), titles, grow, check, hint);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(12, 16, 12, 16));
        header.setStyle("-fx-background-color: " + CARROT + "33; -fx-border-color: transparent transparent " + CARROT + " transparent;");

        messages.setPadding(new Insets(14));
        messages.setFillWidth(true);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: white; -fx-background: white;");
        messages.heightProperty().addListener((o, a, b) -> scroll.setVvalue(1.0));

        input.setPromptText("Ask " + firstName() + " about your quest, an error, or git...");
        HBox.setHgrow(input, Priority.ALWAYS);
        input.setOnAction(e -> ask(input.getText()));
        send.setOnAction(e -> ask(input.getText()));
        send.setDefaultButton(true);
        status.setTextFill(Color.web(INK).deriveColor(0, 1, 1, 0.7));
        HBox entry = new HBox(8, input, send);
        VBox bottom = new VBox(6, status, entry);
        bottom.setPadding(new Insets(10, 14, 14, 14));

        BorderPane root = new BorderPane(scroll, header, null, bottom, null);
        stage.setTitle(guide + ": your quest guide");
        for (String size : new String[] {"96", "192"}) {
            Image icon = mascot(size);
            if (icon != null) stage.getIcons().add(icon);
        }
        Scene scene = new Scene(root, 860, 680);
        var css = GarrettWindow.class.getResource("garrett.css");
        if (css != null) scene.getStylesheets().add(css.toExternalForm());
        stage.setScene(scene);
        stage.setOnCloseRequest(e -> {
            if (chat != null) chat.close();
        });
        stage.show();

        say(guide, "Hi! I'm " + firstName() + ". I'll check where you are on your quest, then you can ask me anything about it."
                + " I'll give you hints, not answers: you're the one who makes the robot do it.");
        runCheck();
    }

    // ---- check ----------------------------------------------------------------------------------------

    private void runCheck() {
        busy(true, "Building the robot code and the simulator, then checking your quest (a minute or two the first time)...");
        Thread t = new Thread(() -> {
            String out = QuestRunner.run(repo);
            Platform.runLater(() -> {
                addBubble(out, true, true);
                busy(false, "");
            });
        }, "garrett-check");
        t.setDaemon(true);
        t.start();
    }

    // ---- chat -----------------------------------------------------------------------------------------

    private void ask(String text) {
        String q = text == null ? "" : text.strip();
        if (q.isEmpty() || input.isDisabled()) return;
        input.clear();
        addBubble(q, false, false);
        if (noCoach) {
            say(guide, notSetUp());
            return;
        }
        try {
            if (chat == null) {
                chat = new ChatSession(repo, ChatSession.writeRules(repo.resolve("build").resolve("quest"), guide, prompt), model);
                chat.start();
            }
            busy(true, firstName() + " is thinking...");
            chat.send(q, new ChatSession.Listener() {
                @Override
                public void text(String t) {
                    Platform.runLater(() -> say(guide, t));
                }

                @Override
                public void activity(String what) {
                    Platform.runLater(() -> status.setText(firstName() + " is " + what + "..."));
                }

                @Override
                public void done(String error) {
                    Platform.runLater(() -> {
                        if (error != null) say(guide, error);
                        busy(false, "");
                        input.requestFocus();
                    });
                }
            });
        } catch (IOException e) {
            noCoach = true;
            chat = null;
            say(guide, notSetUp());
            busy(false, "");
        }
    }

    private String notSetUp() {
        return "I can't chat on this computer yet: Claude Code isn't installed or signed in. A mentor installs it and signs in"
                + " with the team account (docs/dev-computer-checklist.md). Check my quest still works.";
    }

    // ---- look ----------------------------------------------------------------------------------------

    private void busy(boolean on, String text) {
        status.setText(text);
        check.setDisable(on);
        hint.setDisable(on);
        send.setDisable(on);
        input.setDisable(on);
    }

    private void say(String who, String text) {
        addBubble(text, true, false);
    }

    /**
     * A chat bubble: Garrett's on the left in carrot, the student's on the right in leaf. Text is a read-only text area
     * dressed as a label (garrett.css), so it can be selected and copied. In Garrett's messages each piece of code (a
     * fenced block, or a command to type) also gets its own box with a copy button (see ChatText).
     */
    private void addBubble(String text, boolean fromGarrett, boolean monospace) {
        Font font = monospace ? Font.font(MONO, 12.5) : Font.font("System", 14);
        double max = (monospace ? 780 : 560) - 24;
        VBox content = new VBox(8);
        for (ChatText.Part part : fromGarrett ? ChatText.parts(text) : java.util.List.of(new ChatText.Part(text, false))) {
            content.getChildren().add(part.code() ? codeBox(part.text(), max) : textBox(part.text(), font, max, "garrett-bubble"));
        }

        StackPane bubble = new StackPane(content);
        bubble.setPadding(new Insets(10, 12, 10, 12));
        bubble.setMaxWidth(Region.USE_PREF_SIZE);
        String color = fromGarrett ? CARROT : LEAF;
        bubble.setStyle("-fx-background-color: " + color + "22; -fx-background-radius: 12; -fx-border-color: " + color
                + "; -fx-border-radius: 12; -fx-border-width: 1;");
        HBox row = new HBox(bubble);
        row.setAlignment(fromGarrett ? Pos.CENTER_LEFT : Pos.CENTER_RIGHT);
        messages.getChildren().add(row);
    }

    private static final String MONO = Env.WINDOWS ? "Consolas" : "Menlo";

    /** Selectable text sized to fit, as a label would be: as wide as its longest line (up to max), tall enough to wrap. */
    private TextArea textBox(String text, Font font, double max, String styleClass) {
        Text measure = new Text(text);
        measure.setFont(font);
        double width = Math.min(Math.ceil(measure.getLayoutBounds().getWidth()) + 8, max);
        measure.setWrappingWidth(width - 4);
        double height = Math.ceil(measure.getLayoutBounds().getHeight()) + 6;

        TextArea t = new TextArea(text);
        t.setEditable(false);
        t.setWrapText(true);
        t.setFont(font);
        t.getStyleClass().add(styleClass);
        t.setPrefSize(width, height);
        t.setMinSize(width, height);
        t.setMaxSize(width, height);
        fitHeightToText(t, width);
        // Let the mouse wheel scroll the conversation, not the (already fully shown) text.
        t.addEventFilter(ScrollEvent.SCROLL, e -> {
            scroll.fireEvent(e.copyFor(scroll, scroll));
            e.consume();
        });
        return t;
    }

    /**
     * The measured height above is only a first guess: the text area wraps a little differently from a bare Text
     * (its own insets, and on Windows other fonts), which left the last line just out of sight. Once the text area has
     * drawn its text, follow the real text's height instead, so every line always shows and nothing needs scrolling.
     */
    private static void fitHeightToText(TextArea t, double width) {
        t.skinProperty().addListener((o, was, skin) -> Platform.runLater(() -> {
            if (!(t.lookup(".text") instanceof Text shown)) return;
            Runnable fit = () -> {
                double h = Math.ceil(shown.getLayoutBounds().getHeight() + t.getInsets().getTop() + t.getInsets().getBottom()) + 4;
                if (Math.abs(h - t.getPrefHeight()) < 1) return;
                t.setPrefSize(width, h);
                t.setMinSize(width, h);
                t.setMaxSize(width, h);
                t.setScrollTop(0);
            };
            shown.layoutBoundsProperty().addListener((p, a, b) -> fit.run());
            fit.run();
        }));
    }

    /** Code in a box of its own, with a copy button in the corner that shows a tick once copied. */
    private Node codeBox(String code, double max) {
        TextArea t = textBox(code, Font.font(MONO, 12.5), max - 40, "garrett-code");
        Button copy = new Button();
        copy.getStyleClass().add("garrett-copy");
        copy.setGraphic(icon(COPY_ICON));
        copy.setTooltip(new javafx.scene.control.Tooltip("Copy"));
        copy.setAccessibleText("Copy");
        copy.setFocusTraversable(false);
        copy.setOnAction(e -> {
            javafx.scene.input.ClipboardContent c = new javafx.scene.input.ClipboardContent();
            c.putString(code);
            javafx.scene.input.Clipboard.getSystemClipboard().setContent(c);
            copy.setGraphic(icon(TICK_ICON));
            copy.setText("Copied");
            javafx.animation.PauseTransition back = new javafx.animation.PauseTransition(javafx.util.Duration.seconds(1.5));
            back.setOnFinished(x -> {
                copy.setGraphic(icon(COPY_ICON));
                copy.setText("");
            });
            back.play();
        });
        HBox box = new HBox(6, t, copy);
        box.setAlignment(Pos.TOP_LEFT);
        box.setPadding(new Insets(6, 6, 6, 10));
        box.setMaxWidth(Region.USE_PREF_SIZE);
        box.getStyleClass().add("garrett-code-box");
        return box;
    }

    /** Two overlapping pages, and a tick: drawn, so they look the same on every computer. */
    private static final String COPY_ICON = "M16 1H4c-1.1 0-2 .9-2 2v14h2V3h12V1zm3 4H8c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h11c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2zm0 16H8V7h11v14z";
    private static final String TICK_ICON = "M9 16.17L4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z";

    private static Node icon(String path) {
        javafx.scene.shape.SVGPath p = new javafx.scene.shape.SVGPath();
        p.setContent(path);
        p.setFill(Color.web(INK));
        p.setScaleX(0.7);
        p.setScaleY(0.7);
        return new Group(p);
    }

    private String firstName() {
        return guide.split(" ")[0];
    }

    /** Garrett, the team's mascot drawing; a drawn carrot if a fork took the picture out. */
    static Node carrot() {
        Image garrett = mascot("192");
        if (garrett == null) return drawnCarrot();
        ImageView view = new ImageView(garrett);
        view.setFitHeight(64);
        view.setPreserveRatio(true);
        view.setSmooth(true);
        return view;
    }

    /** garrett-SIZE.png next to this class (the mascot, cut from the team logo), or null if it isn't there. */
    static Image mascot(String size) {
        var url = GarrettWindow.class.getResource("garrett-" + size + ".png");
        return url == null ? null : new Image(url.toExternalForm());
    }

    /** A small carrot, drawn so the window needs no image files. */
    static Node drawnCarrot() {
        Polygon root = new Polygon(0, 0, 26, 0, 13, 34);
        root.setFill(Color.web(CARROT));
        root.setStroke(Color.web(INK));
        root.setStrokeWidth(1.2);
        Ellipse leafLeft = new Ellipse(8, -5, 4, 8);
        leafLeft.setRotate(-25);
        Ellipse leafMid = new Ellipse(13, -7, 4, 9);
        Ellipse leafRight = new Ellipse(18, -5, 4, 8);
        leafRight.setRotate(25);
        for (Ellipse e : new Ellipse[] {leafLeft, leafMid, leafRight}) {
            e.setFill(Color.web(LEAF));
            e.setStroke(Color.web(INK));
            e.setStrokeWidth(1);
        }
        return new Group(leafLeft, leafRight, leafMid, root);
    }
}
