package org.bc4hstem.lab.game;

import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import org.bc4hstem.lab.balls.FieldSetup;
import virtual_robot.controller.VirtualField;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws the HIVES from above and the score. Each HIVE is two CELLS on a pivot line: the upward CELL is filled
 * in its alliance color with how many pieces it holds, the downward CELL is dark. A TIP flashes the HIVE
 * yellow. The banner at the top shows the clock and both scores. JavaFX thread only.
 */
public final class HiveView {

    private static final Color FLASH = Color.web("#ffd23f");

    private final HiveGame game;
    private final List<Rectangle[]> cells = new ArrayList<>();
    private final List<Text> counts = new ArrayList<>();
    private Rectangle bannerBack;
    private Text banner, detail;
    private boolean built;

    public HiveView(HiveGame game) { this.game = game; }

    public void draw(Pane fieldPane) {
        HiveGame.Snapshot s = game.snapshot();
        if (!game.active() || s == null) return;
        if (!built) build(fieldPane);
        List<Hive> hives = game.hives();
        for (int i = 0; i < hives.size(); i++) {
            Hive h = hives.get(i);
            int[] st = s.hives()[i];
            Color team = Color.web(h.alliance().color());
            boolean flash = st[3] == 1;
            for (int k = 0; k < 2; k++) {
                int side = k == 0 ? -1 : 1;
                Rectangle r = cells.get(i)[k];
                boolean up = st[0] == side;
                r.setFill(up ? team.deriveColor(0, 1, 1, 0.6) : team.deriveColor(0, 0.6, 0.35, 0.55));
                r.setStroke(flash ? FLASH : up ? Color.WHITE : team.darker());
                r.setStrokeWidth(flash ? 3 : up ? 2 : 1);
                if (up) {
                    Text t = counts.get(i);
                    t.setText(st[1] + st[2] + "/" + h.config().tipAtPieces);
                    t.setX(r.getX() + r.getWidth() / 2 - t.getLayoutBounds().getWidth() / 2);
                    t.setY(r.getY() + r.getHeight() / 2 + 4);
                }
            }
        }
        banner.setText(s.banner());
        detail.setText(s.detail());
        double w = Math.max(banner.getLayoutBounds().getWidth(), detail.getLayoutBounds().getWidth()) + 16;
        bannerBack.setWidth(w);
        bannerBack.setX(VirtualField.HALF_FIELD_WIDTH - w / 2);
        banner.setX(VirtualField.HALF_FIELD_WIDTH - banner.getLayoutBounds().getWidth() / 2);
        detail.setX(VirtualField.HALF_FIELD_WIDTH - detail.getLayoutBounds().getWidth() / 2);
        bannerBack.toFront();
        banner.toFront();
        detail.toFront();
    }

    private void build(Pane pane) {
        built = true;
        List<Node> nodes = new ArrayList<>();
        List<Hive> hives = game.hives();
        FieldSetup.Hives cfg = hives.get(0).config();
        boolean alongX = hives.get(0).cellsAlongX();

        // the frame: wide across the two HIVES, deep along their CELLS
        double cx = 0, cy = 0;
        for (Hive h : hives) { cx += h.x() / hives.size(); cy += h.y() / hives.size(); }
        double wIn = alongX ? cfg.frameDepthIn : cfg.frameWidthIn, hIn = alongX ? cfg.frameWidthIn : cfg.frameDepthIn;
        Rectangle frame = rect(cx, cy, wIn, hIn);
        frame.setFill(Color.rgb(20, 24, 32, 0.25));
        frame.setStroke(Color.rgb(230, 230, 230, 0.8));
        frame.getStrokeDashArray().setAll(6.0, 4.0);
        nodes.add(frame);

        for (Hive h : hives) {
            double[] a = h.cellCenter(-1), b = h.cellCenter(1);
            Line pivot = new Line(px(a[0]), py(a[1]), px(b[0]), py(b[1]));
            pivot.setStroke(Color.rgb(230, 230, 230, 0.9));
            pivot.setStrokeWidth(3);
            nodes.add(pivot);
            Rectangle[] pair = new Rectangle[2];
            for (int k = 0; k < 2; k++) {
                double[] c = k == 0 ? a : b;
                pair[k] = h.cellsAlongX() ? rect(c[0], c[1], cfg.openingLengthIn, cfg.openingWidthIn)
                        : rect(c[0], c[1], cfg.openingWidthIn, cfg.openingLengthIn);
                pair[k].setArcWidth(4);
                pair[k].setArcHeight(4);
                nodes.add(pair[k]);
            }
            cells.add(pair);
            Text t = new Text();
            t.setFont(Font.font("System", FontWeight.BOLD, 13));
            t.setFill(Color.WHITE);
            t.setStroke(Color.BLACK);
            t.setStrokeWidth(0.5);
            counts.add(t);
            nodes.add(t);
        }
        // above the field picture, under balls and robots
        pane.getChildren().addAll(Math.min(1, pane.getChildren().size()), nodes);

        bannerBack = new Rectangle(0, 4, 10, 40);
        bannerBack.setArcWidth(10);
        bannerBack.setArcHeight(10);
        bannerBack.setFill(Color.rgb(15, 20, 30, 0.75));
        banner = new Text();
        banner.setFont(Font.font("System", FontWeight.BOLD, 15));
        banner.setFill(Color.WHITE);
        banner.setY(22);
        detail = new Text();
        detail.setFont(Font.font("System", 11));
        detail.setFill(Color.rgb(220, 225, 235));
        detail.setY(38);
        pane.getChildren().addAll(bannerBack, banner, detail);
    }

    private static Rectangle rect(double cxIn, double cyIn, double wIn, double hIn) {
        double w = wIn * VirtualField.PIXELS_PER_INCH, h = hIn * VirtualField.PIXELS_PER_INCH;
        return new Rectangle(px(cxIn) - w / 2, py(cyIn) - h / 2, w, h);
    }

    private static double px(double xIn) { return VirtualField.HALF_FIELD_WIDTH + (xIn - 72) * VirtualField.PIXELS_PER_INCH; }

    private static double py(double yIn) { return VirtualField.HALF_FIELD_WIDTH - (yIn - 72) * VirtualField.PIXELS_PER_INCH; }
}
