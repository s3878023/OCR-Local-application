package comictranslator.app;

import comictranslator.page.PageText;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyDoubleWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;

/** The original page with numbered markers, optional English on top, zooming and box drawing. */
final class PageView extends ScrollPane {
    enum Fit { WIDTH, PAGE, NONE }

    /** English prepared for drawing over a bubble, in page pixels. */
    private record Overlay(Rectangle2D area, double fontSize, Color paper, Color ink, String text) {}

    private static final double MIN_ZOOM = 0.05, MAX_ZOOM = 6, MARGIN = 16;
    private static final String OVERLAY_FONT = Font.getDefault().getFamily();

    private final ImageView picture = new ImageView();
    private final Pane marks = new Pane(), canvas = new Pane(picture, marks);
    private final StackPane holder = new StackPane(canvas);
    private final Rectangle drawing = new Rectangle();
    private final ReadOnlyDoubleWrapper zoom = new ReadOnlyDoubleWrapper(1);
    private final BooleanProperty overlayShown = new SimpleBooleanProperty(false);
    private final IntegerProperty selected = new SimpleIntegerProperty(-1), hovered = new SimpleIntegerProperty(-1);

    private double pageWidth, pageHeight, startX, startY;
    private PageText text = new PageText(List.of());
    private List<Overlay> overlays = List.of();
    private List<Rectangle> boxes = List.of();
    private Fit fit = Fit.WIDTH;
    private Consumer<Rectangle2D> onDrawn;

    PageView() {
        getStyleClass().add("page-view");
        holder.getStyleClass().add("page-holder");
        drawing.getStyleClass().add("drawing-box");
        setContent(holder);
        setPannable(true);
        setFocusTraversable(false);
        picture.setSmooth(true);
        holder.setAlignment(Pos.TOP_CENTER);
        viewportBoundsProperty().addListener((o, a, b) -> {
            holder.setMinSize(b.getWidth(), b.getHeight());
            applyFit();
        });
        overlayShown.addListener((o, a, b) -> redraw());
        selected.addListener((o, a, b) -> highlight());
        hovered.addListener((o, a, b) -> highlight());
        addEventFilter(ScrollEvent.SCROLL, e -> {
            if (!e.isShortcutDown()) return;
            zoomBy(Math.exp(e.getDeltaY() / 300));
            e.consume();
        });
        canvas.addEventFilter(MouseEvent.ANY, this::draw);
    }

    ReadOnlyDoubleProperty zoomProperty() {
        return zoom.getReadOnlyProperty();
    }

    BooleanProperty overlayShownProperty() {
        return overlayShown;
    }

    IntegerProperty selectedProperty() {
        return selected;
    }

    IntegerProperty hoveredProperty() {
        return hovered;
    }

    void setPage(javafx.scene.image.Image image) {
        stopDrawing();
        picture.setImage(image);
        pageWidth = image == null ? 0 : image.getWidth();
        pageHeight = image == null ? 0 : image.getHeight();
        text = new PageText(List.of());
        overlays = List.of();
        applyFit();
        redraw();
        setVvalue(0);
        setHvalue(0.5);
    }

    /** The original image is needed to match the overlay to each bubble's colour. */
    void setText(PageText newText, BufferedImage original) {
        text = newText;
        overlays = newText.items().stream().map(i -> overlay(i, original)).toList();
        redraw();
    }

    // ---- Zoom ----

    void setFit(Fit newFit) {
        fit = newFit;
        applyFit();
    }

    void zoomBy(double factor) {
        fit = Fit.NONE;
        setZoom(zoom.get() * factor);
    }

    private void applyFit() {
        double w = getViewportBounds().getWidth() - 2 * MARGIN, h = getViewportBounds().getHeight() - 2 * MARGIN;
        if (pageWidth == 0 || w <= 0 || h <= 0) return;
        if (fit == Fit.WIDTH) setZoom(w / pageWidth);
        else if (fit == Fit.PAGE) setZoom(Math.min(w / pageWidth, h / pageHeight));
        else setZoom(zoom.get());
    }

    private void setZoom(double value) {
        double z = Math.clamp(value, MIN_ZOOM, MAX_ZOOM), v = getVvalue(), h = getHvalue();
        boolean changed = Math.abs(z - zoom.get()) > 1e-6;
        zoom.set(z);
        picture.setFitWidth(pageWidth * z);
        picture.setFitHeight(pageHeight * z);
        canvas.setMinSize(pageWidth * z, pageHeight * z);
        canvas.setMaxSize(pageWidth * z, pageHeight * z);
        marks.setMinSize(pageWidth * z, pageHeight * z);
        if (changed) redraw();
        layout();
        setVvalue(v);
        setHvalue(h);
    }

    /** Moves the page by a share of the visible height. Returns false at the end of the page. */
    boolean scrollBy(double screens) {
        double hidden = holder.getHeight() - getViewportBounds().getHeight();
        if (hidden <= 1) return false;
        double before = getVvalue();
        setVvalue(Math.clamp(before + screens * getViewportBounds().getHeight() / hidden, 0, 1));
        return Math.abs(getVvalue() - before) > 1e-6;
    }

    void scrollTo(int index) {
        if (index < 0 || index >= text.items().size()) return;
        var a = text.items().get(index).area();
        Bounds view = getViewportBounds();
        double z = zoom.get(), offsetX = canvas.getBoundsInParent().getMinX(), offsetY = canvas.getBoundsInParent().getMinY();
        double hiddenX = holder.getWidth() - view.getWidth(), hiddenY = holder.getHeight() - view.getHeight();
        double top = getVvalue() * Math.max(0, hiddenY), y = offsetY + a.getMinY() * z;
        if (hiddenY > 1 && (y < top + 20 || y + a.getHeight() * z > top + view.getHeight() - 20))
            setVvalue(Math.clamp((offsetY + a.getCenterY() * z - view.getHeight() / 2) / hiddenY, 0, 1));
        if (hiddenX > 1) setHvalue(Math.clamp((offsetX + a.getCenterX() * z - view.getWidth() / 2) / hiddenX, 0, 1));
    }

    // ---- Markers and English overlay ----

    private void redraw() {
        marks.getChildren().clear();
        var newBoxes = new ArrayList<Rectangle>();
        double z = zoom.get();
        for (int i = 0; i < text.items().size(); i++) {
            int index = i;
            var a = text.items().get(i).area();
            if (overlayShown.get() && !overlays.get(i).text.isBlank()) marks.getChildren().add(label(overlays.get(i), z));
            var box = new Rectangle((a.getX() - 4) * z, (a.getY() - 4) * z, (a.getWidth() + 8) * z, (a.getHeight() + 8) * z);
            box.setArcWidth(8);
            box.setArcHeight(8);
            box.getStyleClass().add("text-box");
            var marker = new Label(String.valueOf(i + 1));
            marker.getStyleClass().add("marker");
            marker.setMinSize(22, 22);
            marker.setLayoutX(Math.max(0, box.getX() - 14));
            marker.setLayoutY(Math.max(0, box.getY() - 14));
            for (var node : List.of(box, marker)) {
                node.setOnMouseClicked(e -> {
                    if (e.isStillSincePress()) selected.set(index);
                });
                node.setOnMouseEntered(e -> hovered.set(index));
                node.setOnMouseExited(e -> hovered.set(-1));
                node.setCursor(Cursor.HAND);
            }
            newBoxes.add(box);
            marks.getChildren().addAll(box, marker);
        }
        boxes = newBoxes;
        if (onDrawn != null) marks.getChildren().add(drawing);
        highlight();
    }

    private void highlight() {
        for (int i = 0; i < boxes.size(); i++) {
            var style = boxes.get(i).getStyleClass();
            style.setAll("text-box");
            if (i == selected.get()) style.add("selected");
            else if (i == hovered.get()) style.add("hovered");
        }
    }

    private static Label label(Overlay o, double z) {
        var label = new Label(o.text);
        label.setWrapText(true);
        label.setTextAlignment(TextAlignment.CENTER);
        label.setAlignment(Pos.CENTER);
        label.setFont(Font.font(OVERLAY_FONT, FontWeight.MEDIUM, o.fontSize * z));
        // Set as a style, because the window's own text colour would win over setTextFill.
        label.setStyle("-fx-text-fill: " + (o.ink.equals(Color.WHITE) ? "white" : "black") + ";");
        label.setMinSize(o.area.getWidth() * z, o.area.getHeight() * z);
        label.setMaxSize(o.area.getWidth() * z, o.area.getHeight() * z);
        label.setPrefSize(o.area.getWidth() * z, o.area.getHeight() * z);
        label.relocate(o.area.getX() * z, o.area.getY() * z);
        label.setBackground(new javafx.scene.layout.Background(new javafx.scene.layout.BackgroundFill(o.paper, new javafx.scene.layout.CornerRadii(8 * z), null)));
        label.setMouseTransparent(true);
        return label;
    }

    /** Picks the largest lettering that fits. Areas too small for readable English grow around their centre. */
    private Overlay overlay(PageText.Item item, BufferedImage original) {
        var a = item.area();
        double smallest = Math.max(9, pageWidth / 75), largest = pageWidth / 28;
        double w = a.getWidth() * 1.08 + 8, h = a.getHeight() * 1.05 + 8;
        w = Math.max(w, Math.min(h, pageWidth * 0.12)); // columns of Chinese are too narrow for English words
        double size = largest;
        while (!fits(item.english(), size, w, h)) {
            if (size > smallest) size = Math.max(smallest, size * 0.93);
            else if (w < h * 1.3) w *= 1.06;
            else h *= 1.06;
            if (w > pageWidth) break;
        }
        double x = Math.clamp(a.getCenterX() - w / 2, 0, Math.max(0, pageWidth - w)), y = Math.clamp(a.getCenterY() - h / 2, 0, Math.max(0, pageHeight - h));
        var area = new Rectangle2D.Double(x, y, w, h);
        Color paper = paper(original, a);
        return new Overlay(area, size * 0.97, paper, paper.grayscale().getRed() > 0.5 ? Color.BLACK : Color.WHITE, item.english());
    }

    private static boolean fits(String words, double size, double w, double h) {
        var text = new Text(words);
        text.setFont(Font.font(OVERLAY_FONT, FontWeight.MEDIUM, size));
        for (String word : words.split("\\s+")) {
            var one = new Text(word);
            one.setFont(text.getFont());
            if (one.getLayoutBounds().getWidth() > w * 0.96) return false;
        }
        text.setWrappingWidth(w * 0.96);
        return text.getLayoutBounds().getHeight() <= h * 0.98;
    }

    /** The colour just outside the lettering, taken as the middle value so stray lines don't matter. */
    private static Color paper(BufferedImage image, Rectangle2D a) {
        int x0 = (int) Math.clamp(a.getMinX() - 3, 0, image.getWidth() - 1), x1 = (int) Math.clamp(a.getMaxX() + 3, 0, image.getWidth() - 1);
        int y0 = (int) Math.clamp(a.getMinY() - 3, 0, image.getHeight() - 1), y1 = (int) Math.clamp(a.getMaxY() + 3, 0, image.getHeight() - 1);
        int[] edge = IntStream.concat(
                IntStream.rangeClosed(x0, x1).flatMap(x -> IntStream.of(image.getRGB(x, y0), image.getRGB(x, y1))),
                IntStream.rangeClosed(y0, y1).flatMap(y -> IntStream.of(image.getRGB(x0, y), image.getRGB(x1, y)))).toArray();
        double[] rgb = new double[3];
        for (int c = 0; c < 3; c++) {
            int shift = 16 - 8 * c;
            rgb[c] = IntStream.of(edge).map(p -> (p >> shift) & 255).sorted().skip(edge.length / 2).findFirst().orElse(255) / 255.0;
        }
        return Color.color(rgb[0], rgb[1], rgb[2]);
    }

    // ---- Drawing a box ----

    boolean isDrawing() {
        return onDrawn != null;
    }

    /** The next box dragged on the page is handed over, in page pixels. */
    void startDrawing(Consumer<Rectangle2D> whenDrawn) {
        onDrawn = whenDrawn;
        setPannable(false);
        canvas.setCursor(Cursor.CROSSHAIR);
        drawing.setWidth(0);
        drawing.setHeight(0);
        redraw();
    }

    void stopDrawing() {
        onDrawn = null;
        setPannable(true);
        canvas.setCursor(null);
        marks.getChildren().remove(drawing);
    }

    private void draw(MouseEvent e) {
        if (onDrawn == null) return;
        double x = Math.clamp(e.getX(), 0, pageWidth * zoom.get()), y = Math.clamp(e.getY(), 0, pageHeight * zoom.get());
        if (e.getEventType() == MouseEvent.MOUSE_PRESSED) {
            startX = x;
            startY = y;
        }
        if (e.getEventType() == MouseEvent.MOUSE_PRESSED || e.getEventType() == MouseEvent.MOUSE_DRAGGED) {
            drawing.setX(Math.min(x, startX));
            drawing.setY(Math.min(y, startY));
            drawing.setWidth(Math.abs(x - startX));
            drawing.setHeight(Math.abs(y - startY));
            e.consume();
        }
        if (e.getEventType() == MouseEvent.MOUSE_RELEASED) {
            double z = zoom.get();
            var area = new Rectangle2D.Double(drawing.getX() / z, drawing.getY() / z, drawing.getWidth() / z, drawing.getHeight() / z);
            e.consume();
            if (area.width < 8 || area.height < 8) return; // a click, not a box
            var done = onDrawn;
            stopDrawing();
            done.accept(area);
        }
    }
}
