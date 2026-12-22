package dev.lamia.ui.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lamia.ui.layout.Measure;
import dev.lamia.ui.style.AnimationSpec;
import dev.lamia.ui.style.Cascade;
import dev.lamia.ui.style.ComputedStyle;
import dev.lamia.ui.style.Declaration;
import dev.lamia.ui.style.Keyframes;
import dev.lamia.ui.style.Origin;
import dev.lamia.ui.style.Properties;
import dev.lamia.ui.style.PseudoState;
import dev.lamia.ui.style.StyleAnimator;
import dev.lamia.ui.style.Stylesheet;
import dev.lamia.ui.style.Transform;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class OptimizationParityTest {

    private static final String HUD_CSS = """
            button { height: 20; padding: 0 6; justify-content: center; align-items: center; }
            .hud-root { justify-content: center; align-items: center; }
            .hud-info { position: absolute; left: 4; top: 4; flex-direction: column; gap: 2; }
            .hud-centre { flex-direction: column; align-items: center; gap: 2; }
            #hud-button { width: 80; }
            """;

    private static final class WrappingLeaf extends Element {
        private final String text;

        WrappingLeaf(String text) {
            super("label");
            this.text = text;
        }

        @Override
        protected Measure measure() {
            return (kw, kh, aw, ah) -> {
                float w = Float.isNaN(kw) ? aw : kw;
                if (w == 0F) w = 42F; // "presses"
                float full = text.length() * 6F;
                int lines = full <= w ? 1 : 3;
                float outW = Float.isNaN(kw) ? (lines == 1 ? full : 42F) : kw;
                return new Measure.Size(outW, lines * 9F);
            };
        }
    }

    private static String layoutHud(boolean incremental) {
        System.setProperty("lamia.layout.incremental", Boolean.toString(incremental));
        try {
            Element btn = new Element("button").id("hud-button").add(new WrappingLeaf("HUD button"));
            Element count = new WrappingLeaf("HUD presses 0").addClass("hud-count");
            Element centre = new Element().addClass("hud-centre").add(btn, count);
            Element info = new Element().addClass("hud-info").add(new WrappingLeaf("Lamia HUD"));
            Element root = new Element().addClass("hud-root").add(info, centre);
            Ui ui = new Ui(root);
            ui.stylesheet(Stylesheet.parse("hud", HUD_CSS).sheet());
            ui.resize(640F, 360F);
            ui.update();
            return "centre=" + centre.x() + "," + centre.y() + " " + centre.width() + "x" + centre.height()
                    + " btn=" + btn.x() + "," + btn.y() + " " + btn.width() + "x" + btn.height()
                    + " count=" + count.x() + "," + count.y() + " " + count.width() + "x" + count.height()
                    + " hit=" + ui.elementAt(320F, 180F);
        } finally {
            System.clearProperty("lamia.layout.incremental");
        }
    }

    @Test
    void demoHudLayoutMatchesStockTaffy() {
        String stock = layoutHud(false);
        String inc = layoutHud(true);
        assertEquals(stock, inc);
    }

    @Test
    void indexedCascadeMatchesLinearScan() {
        Stylesheet def = Stylesheet.parse("def", """
                button { height: 20; color: #ffffff; }
                button:hover { color: #ffff00; }
                .panel { padding: 7; }
                :dragging { opacity: 0.5; }
                """).sheet();
        Stylesheet custom = Stylesheet.parse("custom", """
                #hud-button { width: 80; }
                .panel > button.primary:hover { width: 100; }
                """).sheet();
        Cascade cascade = new Cascade(List.of(new Cascade.Sheet(def, Origin.DEFAULT),
                new Cascade.Sheet(custom, Origin.STYLESHEET)));
        Element parent = new Element().addClass("panel");
        Element btn = new Element("button").id("hud-button").addClass("primary").setState(PseudoState.HOVER, true);
        parent.add(btn);
        List<Cascade.Match> matches = new ArrayList<>();
        ComputedStyle linear = cascade.compute(btn, List.of(), List.of(), ComputedStyle.INITIAL, matches);
        ComputedStyle indexed = cascade.compute(btn, List.of(), List.of(), ComputedStyle.INITIAL, null);
        assertEquals(linear, indexed);
    }

    @Test
    void elementAtWithReachCullingMatchesChildren() {
        Element a = new Element().id("a").style("width: 30; height: 20;");
        Element b = new Element().id("b").style("width: 30; height: 20; transform: translate(50px, 0);");
        Element root = new Element().style("flex-direction: column;").add(a, b);
        Ui ui = new Ui(root);
        ui.resize(200, 200);
        ui.update();
        assertSame(a, ui.elementAt(10, 10));
        assertSame(b, ui.elementAt(60, 25));
        assertSame(root, ui.elementAt(10, 25));
    }

    @Test
    void animatedOverlayMatchesFlatComputedStyle() {
        Stylesheet sheet = Stylesheet.parse("anim", """
                @keyframes one { from { opacity: 0; } to { opacity: 1; } }
                @keyframes two { from { opacity: 0; color: #000000; } to { opacity: 1; color: #ffffff; } }
                @keyframes three { from { opacity: 0; color: #000000; z-index: 0; } to { opacity: 1; color: #ffffff; z-index: 10; } }
                .one { animation: one 1s linear infinite; }
                .two { animation: two 1s linear infinite; }
                .three { animation: three 1s linear infinite; }
                """).sheet();
        Cascade cascade = new Cascade(List.of(new Cascade.Sheet(sheet, Origin.STYLESHEET)));
        for (String cls : List.of("one", "two", "three")) {
            Element el = new Element().addClass(cls);
            ComputedStyle base = cascade.compute(el, List.of(), List.of(), ComputedStyle.INITIAL, null);
            StyleAnimator animator = new StyleAnimator();
            List<StyleAnimator.Ended> ended = new ArrayList<>();
            ComputedStyle at0 = animator.apply(null, base, null, 0.0, cascade, false, ended);
            ComputedStyle atHalf = animator.apply(base, base, at0, 0.5, cascade, false, ended);
            List<Declaration> flatDecls = new ArrayList<>();
            flatDecls.add(Declaration.of(Properties.OPACITY, atHalf.get(Properties.OPACITY)));
            if (!cls.equals("one")) flatDecls.add(Declaration.of(Properties.COLOR, atHalf.get(Properties.COLOR)));
            if (cls.equals("three")) flatDecls.add(Declaration.of(Properties.Z_INDEX, atHalf.get(Properties.Z_INDEX)));
            ComputedStyle flat = cascade.compute(el, List.of(), flatDecls, ComputedStyle.INITIAL, null);
            assertEquals(flat, atHalf, cls);
            assertEquals(flat.hashCode(), atHalf.hashCode(), cls);
            assertEquals(ComputedStyle.Change.PAINT, atHalf.changeFrom(at0), cls);
            assertEquals(!cls.equals("one"), atHalf.inheritedDiffers(at0), cls);
            assertTrue(atHalf.reachDiffers(at0), cls);
        }
        // Keyframes updating transform without changing inherited properties keep inheritedDiffers false.
        Keyframes move = Keyframes.of("move").at(0F, Properties.TRANSFORM, Transform.NONE)
                .at(1F, Properties.TRANSFORM, new Transform(10F, 0F, 1F, 0F));
        StyleAnimator animator = new StyleAnimator();
        animator.play(move, AnimationSpec.of("move", 1F), 0.0, null, null);
        ComputedStyle t0 = animator.apply(null, ComputedStyle.INITIAL, null, 0.0, name -> null, p -> false, new ArrayList<>());
        ComputedStyle t1 = animator.apply(ComputedStyle.INITIAL, ComputedStyle.INITIAL, t0, 0.5, name -> null, p -> false, new ArrayList<>());
        assertFalse(t1.inheritedDiffers(t0));
        assertTrue(t1.reachDiffers(t0));
        assertEquals(ComputedStyle.Change.PAINT, t1.changeFrom(t0));
    }

    @Test
    void selectiveDirtyingPropagatesAncestorSelectorsAndInheritedValues() {
        Stylesheet sheet = Stylesheet.parse("sel", """
                .wrap:hover { color: #112233; }
                .card:hover .title { opacity: 0.5; }
                .card .title { opacity: 1; }
                """).sheet();
        Element title = new Element().addClass("title");
        Element card = new Element().addClass("card").add(title);
        Element wrap = new Element().addClass("wrap").add(card);
        Element root = new Element().add(wrap);
        Ui ui = new Ui(root);
        ui.stylesheet(sheet);
        ui.resize(100, 100);
        ui.update();
        assertEquals(1F, title.computedStyle().get(Properties.OPACITY));

        // Ancestor :hover changing an inherited property flows down even without an ancestor selector rule.
        wrap.setState(PseudoState.HOVER, true);
        ui.update();
        assertEquals(0xFF112233, title.computedStyle().get(Properties.COLOR));

        // Ancestor selector rule (.card:hover .title) dirties descendants when .card hovers.
        card.setState(PseudoState.HOVER, true);
        ui.update();
        assertEquals(0.5F, title.computedStyle().get(Properties.OPACITY));
        card.setState(PseudoState.HOVER, false);
        ui.update();
        assertEquals(1F, title.computedStyle().get(Properties.OPACITY));

        // Inline style changing an inherited property flows down to descendants.
        wrap.style(Properties.COLOR, 0xFF445566);
        ui.update();
        assertEquals(0xFF445566, title.computedStyle().get(Properties.COLOR));
    }

    @Test
    void scrollShiftSubtreeUpdatesPositionsReachAndOnPlaced() {
        int[] placedCalls = {0};
        Element observer = new Element() {
            @Override
            protected void onPlaced() {
                placedCalls[0]++;
            }
        };
        observer.style("width: 40; height: 20;");
        Element shifted = new Element().style("width: 20; height: 10; transform: translate(30px, 0);");
        observer.add(shifted);
        Element scroller = new Element().style("width: 100; height: 50; overflow: hidden;").add(observer);
        Ui ui = new Ui(scroller);
        ui.resize(100, 50);
        ui.update();
        assertEquals(0, observer.y());
        assertEquals(1, placedCalls[0]);
        assertSame(shifted, ui.elementAt(35, 5));

        scroller.setScroll(0F, -15F);
        ui.update();
        assertEquals(15, observer.y());
        assertEquals(15, shifted.y());
        assertEquals(2, placedCalls[0]);
        assertSame(shifted, ui.elementAt(35, 20));
    }
}
