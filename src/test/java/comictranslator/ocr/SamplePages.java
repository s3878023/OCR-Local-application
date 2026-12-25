package comictranslator.ocr;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.font.TextLayout;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;

/** Draws comic-like pages whose text is known, so reading accuracy can be measured. All dialogue is original. */
final class SamplePages {
    /** One bubble: its area and lines. Vertical lines run right to left. */
    record Bubble(Rectangle area, boolean vertical, List<String> lines) {}

    record Page(String name, BufferedImage image, List<Bubble> bubbles) {}

    private static final Set<String> FAMILIES =
            Set.of(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames(java.util.Locale.ENGLISH));

    private final String name;
    private final BufferedImage image;
    private final Graphics2D g;
    private final List<Bubble> bubbles = new ArrayList<>();
    private final Random random;

    private SamplePages(String name, int w, int h) {
        this.name = name;
        random = new Random(name.hashCode());
        image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, w, h);
    }

    static List<Page> all() throws Exception {
        var pages = new ArrayList<Page>();

        var p = new SamplePages("1-simplified-horizontal", 1100, 1600);
        p.panel(30, 30, 1040, 480, false).panel(30, 540, 500, 1030, false).panel(560, 540, 510, 1030, false);
        p.bubble(70, 60, "PingFang SC", 34, false, "你终于来了！", "我等你很久了。");
        p.bubble(690, 250, "PingFang SC", 34, false, "对不起，", "路上遇到了", "一点麻烦。");
        p.bubble(70, 600, "PingFang SC", 30, false, "师父说过，", "这座山里藏着", "一把古老的剑。");
        p.bubble(600, 640, "PingFang SC", 30, false, "真的吗？", "那我们快走吧！");
        p.bubble(620, 1250, "PingFang SC", 26, false, "小心脚下，", "这里到处都是陷阱。");
        pages.add(p.done());

        p = new SamplePages("2-traditional-vertical", 1100, 1600);
        p.panel(30, 30, 1040, 600, true).panel(30, 660, 1040, 910, true);
        p.bubble(800, 60, "Songti TC", 36, true, "妳終於來了！", "我等妳", "很久了。");
        p.bubble(90, 220, "Songti TC", 36, true, "對不起，", "路上遇到了", "一點麻煩。");
        p.bubble(780, 720, "Songti TC", 32, true, "師父說過，", "這座山裡藏著", "一把古老的劍。");
        p.bubble(120, 1050, "Songti TC", 32, true, "真的嗎？", "那我們快走吧！");
        pages.add(p.done());

        p = new SamplePages("3-simplified-handwritten", 1100, 1600);
        p.panel(30, 30, 1040, 740, false).panel(30, 800, 1040, 770, false);
        p.bubble(80, 80, "HanziPen SC", 38, false, "今天的天气真好，", "我们去海边玩吧！");
        p.bubble(620, 430, "Hannotate SC", 36, false, "可是作业", "还没有写完呢。");
        p.bubble(80, 860, "Kaiti SC", 36, false, "别担心，", "晚上我帮你一起写。");
        p.bubble(600, 1200, "Yuppy SC", 34, false, "你每次都这么说，", "结果都睡着了！");
        pages.add(p.done());

        p = new SamplePages("4-traditional-small-vertical", 1100, 1600);
        p.panel(30, 30, 505, 760, true).panel(565, 30, 505, 760, true).panel(30, 820, 1040, 750, true);
        p.bubble(780, 70, "Kaiti TC", 22, true, "三百年前，這個國家", "曾經被一條黑龍統治，", "人們過著痛苦的生活。");
        p.bubble(100, 90, "Kaiti TC", 22, true, "直到有一天，", "一位年輕的勇士", "從東方來到這裡。");
        p.bubble(800, 900, "PingFang TC", 20, true, "他沒有告訴任何人", "自己的名字。");
        p.bubble(130, 1230, "PingFang TC", 20, true, "後來大家都叫他", "「無名劍客」。");
        pages.add(p.done());

        p = new SamplePages("5-sound-effects-and-dark", 1100, 1600);
        p.panel(30, 30, 1040, 740, false).panel(30, 800, 1040, 770, true);
        p.effect(120, 240, "PingFang SC", 130, -12, "轰隆", Color.WHITE, Color.BLACK);
        p.effect(700, 620, "Yuppy SC", 120, 10, "砰！", Color.BLACK, Color.WHITE);
        p.dark(80, 1000, "PingFang SC", 34, false, "谁在那里？", "快出来！");
        p.dark(760, 860, "Songti TC", 34, true, "黑暗之中，", "有人在看著你。");
        p.effect(520, 1480, "HanziPen SC", 90, -8, "沙沙沙", Color.BLACK, Color.WHITE);
        pages.add(p.done());

        p = new SamplePages("6-long-scroll-strip", 800, 4800);
        for (int i = 0; i < 5; i++) p.panel(0, 30 + i * 950, 800, 880, i % 2 == 1);
        p.bubble(60, 130, "PingFang SC", 32, false, "叮咚，", "您有一条新消息。");
        p.bubble(380, 1010, "PingFang SC", 32, false, "这么晚了，", "会是谁发来的？");
        p.bubble(60, 2060, "PingFang SC", 32, false, "不要打开那扇门。");
        p.bubble(330, 2930, "PingFang SC", 32, false, "什么意思？", "这个号码是……", "我自己的？");
        p.bubble(80, 4150, "PingFang SC", 32, false, "咚、咚、咚。", "有人在敲门。");
        pages.add(p.done());

        // The same kinds of page as a small, heavily compressed download.
        pages.add(degrade(pages.get(0), "7-low-quality-simplified"));
        pages.add(degrade(pages.get(1), "8-low-quality-traditional"));
        return pages;
    }

    private static Page degrade(Page page, String name) throws Exception {
        int w = page.image.getWidth() / 2, h = page.image.getHeight() / 2;
        var small = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = small.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(page.image, 0, 0, w, h, null);
        g.dispose();
        var writer = ImageIO.getImageWritersByFormatName("jpg").next();
        var param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(0.35f);
        var bytes = new ByteArrayOutputStream();
        try (var out = ImageIO.createImageOutputStream(bytes)) {
            writer.setOutput(out);
            writer.write(null, new IIOImage(small, null, null), param);
        }
        writer.dispose();
        var bubbles = page.bubbles.stream().map(b -> new Bubble(
                new Rectangle(b.area.x / 2, b.area.y / 2, b.area.width / 2, b.area.height / 2), b.vertical, b.lines)).toList();
        return new Page(name, ImageIO.read(new ByteArrayInputStream(bytes.toByteArray())), bubbles);
    }

    /** A panel with shapes, speed lines and dot shading, so the finder has something to be confused by. */
    private SamplePages panel(int x, int y, int w, int h, boolean dots) {
        var clip = g.getClip();
        g.setClip(x, y, w, h);
        g.setColor(new Color(Color.HSBtoRGB(random.nextFloat(), 0.12f, 0.9f)));
        g.fillRect(x, y, w, h);
        g.setColor(new Color(90, 90, 90));
        if (dots) for (int dy = 0; dy < h; dy += 9) for (int dx = (dy / 9 % 2) * 4; dx < w; dx += 9) g.fillOval(x + dx, y + dy, 3, 3);
        g.setStroke(new BasicStroke(2));
        for (int i = 0; i < 40; i++) {
            double a = random.nextDouble() * Math.PI * 2;
            g.drawLine(x + w / 2 + (int) (Math.cos(a) * w * .3), y + h / 2 + (int) (Math.sin(a) * h * .3),
                    x + w / 2 + (int) (Math.cos(a) * w), y + h / 2 + (int) (Math.sin(a) * h));
        }
        int s = Math.min(w, h) / 3, cx = x + w / 2, cy = y + h / 2;
        g.setColor(new Color(245, 215, 190));
        g.fillOval(cx - s / 2, cy - s / 2, s, s);
        g.setColor(Color.BLACK);
        g.setStroke(new BasicStroke(4));
        g.drawOval(cx - s / 2, cy - s / 2, s, s);
        g.fillOval(cx - s / 5, cy - s / 10, s / 10, s / 7);
        g.fillOval(cx + s / 8, cy - s / 10, s / 10, s / 7);
        g.drawArc(cx - s / 6, cy + s / 10, s / 3, s / 6, 200, 140);
        g.setClip(clip);
        g.drawRect(x, y, w, h);
        return this;
    }

    private void bubble(int x, int y, String font, int size, boolean vertical, String... lines) {
        text(x, y, font, size, vertical, Color.WHITE, Color.BLACK, lines);
    }

    private void dark(int x, int y, String font, int size, boolean vertical, String... lines) {
        text(x, y, font, size, vertical, new Color(25, 25, 35), Color.WHITE, lines);
    }

    private void text(int x, int y, String font, int size, boolean vertical, Color paper, Color ink, String... lines) {
        int longest = 0;
        for (String l : lines) longest = Math.max(longest, l.length());
        int step = (int) (size * 1.35), pad = size;
        int along = longest * size + 2 * pad, across = lines.length * step + 2 * pad;
        var area = vertical ? new Rectangle(x, y, across, along) : new Rectangle(x, y, along, across);
        g.setColor(paper);
        g.fillRoundRect(area.x, area.y, area.width, area.height, size * 3, size * 3);
        g.setColor(Color.BLACK);
        g.setStroke(new BasicStroke(3));
        g.drawRoundRect(area.x, area.y, area.width, area.height, size * 3, size * 3);
        g.setColor(ink);
        g.setFont(font(font, size));
        var metrics = g.getFontMetrics();
        for (int i = 0; i < lines.length; i++) {
            if (!vertical) {
                g.drawString(lines[i], x + pad, y + pad + i * step + (step - metrics.getHeight()) / 2 + metrics.getAscent());
                continue;
            }
            int left = area.x + area.width - pad - (i + 1) * step + (step - size) / 2;
            for (int c = 0; c < lines[i].length(); c++) {
                String ch = lines[i].substring(c, c + 1);
                int top = y + pad + c * size;
                // Printed vertical text puts commas and full stops in the top right corner and turns brackets.
                boolean corner = "，。、".contains(ch), turned = "「」…".contains(ch);
                var saved = g.getTransform();
                if (corner) g.translate(size * .55, -size * .55);
                if (turned) g.rotate(Math.PI / 2, left + size / 2.0, top + size / 2.0);
                g.drawString(ch, left, top + (int) (size * .87));
                g.setTransform(saved);
            }
        }
        bubbles.add(new Bubble(area, vertical, List.of(lines)));
    }

    /** Large tilted, outlined lettering drawn straight on the art. */
    private void effect(int x, int y, String font, int size, double degrees, String text, Color fill, Color outline) {
        var saved = g.getTransform();
        g.rotate(Math.toRadians(degrees), x, y);
        var shape = new TextLayout(text, font(font, size), g.getFontRenderContext()).getOutline(
                java.awt.geom.AffineTransform.getTranslateInstance(x, y));
        g.setColor(outline);
        g.setStroke(new BasicStroke(size / 9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(shape);
        g.setColor(fill);
        g.fill(shape);
        var area = g.getTransform().createTransformedShape(shape).getBounds();
        g.setTransform(saved);
        area.grow(size / 8, size / 8);
        bubbles.add(new Bubble(area, false, List.of(text)));
    }

    private static Font font(String family, int size) {
        if (!FAMILIES.contains(family)) {
            System.err.println("Font missing, using a substitute: " + family);
            family = "PingFang SC";
        }
        return new Font(family, Font.PLAIN, size);
    }

    private Page done() {
        g.dispose();
        return new Page(name, image, List.copyOf(bubbles));
    }
}
