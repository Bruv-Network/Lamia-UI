package dev.lamia.ui.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lamia.ui.element.ScrollView;
import dev.lamia.ui.layout.Box;
import dev.lamia.ui.layout.Measure;
import dev.lamia.ui.style.Length;
import dev.lamia.ui.style.Properties;
import dev.lamia.ui.style.Stylesheet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/** Incremental layout places every element where taffy's own cache would, while measuring only what changed. */
class IncrementalLayoutTest {

    private static final String CSS = """
            .page { flex-direction: column; padding: 3; gap: 2; }
            .page > scroll { flex-grow: 1; min-height: 0; }
            .grid { flex-direction: row; flex-wrap: wrap; gap: 4; }
            .card { flex-direction: column; width: 61; padding: 2.5; gap: 1; }
            .row { align-items: center; gap: 3; }
            .grow { flex-grow: 1; }
            .third { width: 33.3%; }
            .table { display: grid; grid-template-columns: 1fr 2fr; gap: 1.5; }
            .hidden { display: none; }
            .pinned { position: absolute; left: 7.5; top: 3; }
            """;

    /** Text at six pixels a character and nine a line, wrapped to the width it is given. */
    static final class Leaf extends Element {
        private String text;
        private int measures;

        Leaf(String text) {
            super("leaf");
            this.text = text;
        }

        void text(String text) {
            this.text = text;
            invalidateMeasure();
        }

        @Override
        protected Measure measure() {
            return (knownWidth, knownHeight, availableWidth, availableHeight) -> {
                measures++;
                float width = text.length() * 6F;
                float limit = !Float.isNaN(knownWidth) ? knownWidth : availableWidth == 0F ? 18F : availableWidth;
                int lines = width <= limit ? 1 : (int) Math.ceil(width / Math.max(1F, limit));
                return new Measure.Size(Float.isNaN(knownWidth) ? Math.min(width, Math.max(limit, 18F)) : knownWidth,
                        lines * 9F);
            };
        }
    }

    /** One copy of the test page and the parts the steps change. */
    private record Page(Ui ui, List<Leaf> leaves, Element grid, ScrollView scroll, Element hidden) {

        static Page build(boolean incremental) {
            System.setProperty("lamia.layout.incremental", Boolean.toString(incremental));
            try {
                List<Leaf> leaves = new ArrayList<>();
                ScrollView scroll = new ScrollView();
                Element grid = scroll.content().addClass("grid");
                for (int i = 0; i < 12; i++) grid.add(card(i, leaves));
                Element hidden = new Element().addClass("hidden").add(leaf("hidden text", leaves));
                Element table = new Element().addClass("table").add(leaf("cell a", leaves),
                        leaf("cell b is longer", leaves), new Element().addClass("third").add(leaf("x", leaves)));
                Element page = new Element().addClass("page").add(table, hidden, scroll,
                        new Element().addClass("pinned").add(leaf("pinned", leaves)));
                Ui ui = new Ui(page);
                ui.stylesheet(Stylesheet.parse("t", CSS).sheet());
                ui.resize(201.5F, 140F);
                ui.update();
                return new Page(ui, leaves, grid, scroll, hidden);
            } finally {
                System.clearProperty("lamia.layout.incremental");
            }
        }

        static Element card(int i, List<Leaf> leaves) {
            return new Element().addClass("card").add(
                    new Element().addClass("row").add(new Element().style(Properties.WIDTH, Length.px(5)),
                            leaf("Card " + i, leaves).addClass("grow")),
                    leaf("Line " + i + " wraps across", leaves));
        }

        static Leaf leaf(String text, List<Leaf> leaves) {
            Leaf leaf = new Leaf(text);
            leaves.add(leaf);
            return leaf;
        }

        String boxes() {
            StringBuilder out = new StringBuilder();
            describe(ui.root(), out);
            return out.toString();
        }

        private static void describe(Element e, StringBuilder out) {
            Box b = e.box();
            out.append(e.x()).append(',').append(e.y()).append(' ').append(b.width()).append('x').append(b.height())
                    .append(" content ").append(b.contentWidth()).append('x').append(b.contentHeight())
                    .append(Arrays.toString(b.padding())).append('\n');
            for (Element child : e.children()) describe(child, out);
        }
    }

    @Test
    void placesEverythingAsTaffyDoesThroughChanges() {
        Page stock = Page.build(false), incremental = Page.build(true);
        assertEquals(stock.boxes(), incremental.boxes(), "first layout");
        List<Consumer<Page>> steps = List.of(
                p -> p.leaves().get(4).text("Card 1 is now a good deal longer"),
                p -> p.leaves().get(4).text("C"),
                p -> p.leaves().forEach(l -> l.text(l.text + "!")),
                p -> p.leaves().get(24).text("hidden text changed while hidden"),
                p -> p.hidden().removeClass("hidden"),
                p -> p.leaves().get(24).text("shown"),
                p -> p.hidden().addClass("hidden"),
                p -> p.grid().add(Page.card(99, p.leaves())),
                p -> p.grid().remove(p.grid().children().get(3)),
                p -> p.ui().resize(160.25F, 151F),
                p -> p.grid().children().get(0).style(Properties.WIDTH, Length.percent(47.5F)),
                p -> p.scroll().scrollTo(13.5F),
                p -> p.leaves().get(1).text("A much longer line that wraps across several lines of the card"),
                p -> p.leaves().get(p.leaves().size() - 1).text("pinned and longer"));
        for (int i = 0; i < steps.size(); i++) {
            steps.get(i).accept(stock);
            steps.get(i).accept(incremental);
            stock.ui().update();
            incremental.ui().update();
            assertEquals(stock.boxes(), incremental.boxes(), "after step " + i);
        }
    }

    @Test
    void aChangedTextMeasuresNothingElse() {
        Page page = Page.build(true);
        page.leaves().forEach(l -> l.measures = 0);
        Leaf title = page.leaves().get(4);
        title.text("Card 2!");
        page.ui().update();
        assertTrue(title.measures > 0);
        for (Leaf leaf : page.leaves()) {
            if (leaf != title) assertEquals(0, leaf.measures, leaf.text);
        }
    }

    @Test
    void textInsideAHiddenElementLaysNothingOut() {
        Page page = Page.build(true);
        String before = page.boxes();
        page.leaves().forEach(l -> l.measures = 0);
        page.leaves().get(24).text("hidden text changed while hidden");
        page.ui().update();
        assertEquals(0, page.leaves().stream().mapToInt(l -> l.measures).sum());
        assertEquals(before, page.boxes());
    }
}
