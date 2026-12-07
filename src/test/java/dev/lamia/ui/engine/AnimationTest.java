package dev.lamia.ui.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lamia.ui.paint.Background;
import dev.lamia.ui.style.AnimationSpec;
import dev.lamia.ui.style.Easing;
import dev.lamia.ui.style.Keyframes;
import dev.lamia.ui.style.Length;
import dev.lamia.ui.style.Properties;
import dev.lamia.ui.style.PseudoState;
import dev.lamia.ui.style.Stylesheet;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class AnimationTest {

    private final double[] clock = {0};

    private Ui ui(Element root, String css) {
        Ui ui = new Ui(root).clock(() -> clock[0]);
        Stylesheet.Parsed parsed = Stylesheet.parse("t", css);
        assertEquals(List.of(), parsed.problems());
        ui.stylesheet(parsed.sheet());
        ui.resize(200, 100);
        ui.update();
        return ui;
    }

    private void at(Ui ui, double seconds) {
        clock[0] = seconds;
        ui.update();
    }

    private static float opacity(Element e) {
        return e.computedStyle().get(Properties.OPACITY);
    }

    @Test
    void easingsMatchCss() {
        assertEquals(0.5F, Easing.LINEAR.apply(0.5F), 1e-6);
        assertEquals(0.5F, Easing.EASE_IN_OUT.apply(0.5F), 1e-4);
        assertEquals(0.8024F, Easing.EASE.apply(0.5F), 1e-3);
        assertEquals(0.5F, Easing.steps(2, false).apply(0.6F), 1e-6);
        assertEquals(1F, Easing.steps(2, true).apply(0.6F), 1e-6);
        assertEquals(0F, Easing.EASE_OUT.apply(0F), 1e-6);
        assertEquals(1F, Easing.EASE_OUT.apply(1F), 1e-6);
    }

    @Test
    void transitionRunsFromTheShownValueAndEndsWithAnEvent() {
        Element box = new Element().addClass("b");
        List<String> ends = new ArrayList<>();
        box.on(EventType.TRANSITION_END, (AnimationEvent e) -> ends.add(e.name()));
        Ui ui = ui(new Element().add(box), ".b { opacity: 1; transition: opacity 1s linear; } .b:hover { opacity: 0; }");
        box.setState(PseudoState.HOVER, true);
        at(ui, 0);
        assertEquals(1F, opacity(box), 1e-4);
        assertTrue(ui.isAnimating());
        at(ui, 0.5);
        assertEquals(0.5F, opacity(box), 1e-4);
        at(ui, 1.0);
        assertEquals(0F, opacity(box), 1e-4);
        assertEquals(List.of("opacity"), ends);
        at(ui, 1.5);
        assertFalse(ui.isAnimating());
        assertEquals(List.of("opacity"), ends);
    }

    /** CSS's reversing rule: turning back a quarter of the way takes a quarter of the duration. */
    @Test
    void aReversedTransitionTakesAsLongAsThePartAlreadyRun() {
        Element box = new Element().addClass("b");
        Ui ui = ui(new Element().add(box), ".b { opacity: 1; transition: opacity 1s linear; } .b:hover { opacity: 0; }");
        box.setState(PseudoState.HOVER, true);
        at(ui, 0);
        at(ui, 0.25);
        assertEquals(0.75F, opacity(box), 1e-4);
        box.setState(PseudoState.HOVER, false);
        at(ui, 0.25);
        at(ui, 0.375);
        assertEquals(0.875F, opacity(box), 1e-4);
        at(ui, 0.5);
        assertEquals(1F, opacity(box), 1e-4);
        assertFalse(ui.isAnimating());
    }

    @Test
    void keyframesLoopAlternateAndUseTheBaseValueForMissingEnds() {
        Element box = new Element().addClass("b");
        Ui ui = ui(new Element().add(box), """
                @keyframes pulse { 50% { opacity: 0.5; } }
                .b { opacity: 1; animation: pulse 2s linear infinite; }
                """);
        at(ui, 0.5);
        assertEquals(0.75F, opacity(box), 1e-4);
        at(ui, 1.0);
        assertEquals(0.5F, opacity(box), 1e-4);
        at(ui, 2.5);
        assertEquals(0.75F, opacity(box), 1e-4);
        assertTrue(ui.isAnimating());
    }

    @Test
    void fillForwardsHoldsTheLastFrameAndEndFiresOnce() {
        Element box = new Element().addClass("b");
        List<String> ends = new ArrayList<>();
        box.on(EventType.ANIMATION_END, (AnimationEvent e) -> ends.add(e.name()));
        Ui ui = ui(new Element().add(box), """
                @keyframes grow { from { width: 10; } to { width: 50; } }
                .b { width: 20; height: 5; animation: grow 1s linear 2 alternate forwards; }
                """);
        at(ui, 0.25);
        assertEquals(20, box.width());
        at(ui, 1.25);
        assertEquals(40, box.width(), "the second iteration runs backwards");
        at(ui, 3);
        assertEquals(10, box.width(), "an even count of alternate iterations ends on the first frame");
        at(ui, 4);
        assertEquals(List.of("grow"), ends);
        assertFalse(ui.isAnimating());
    }

    @Test
    void importantBeatsAnimationButTransitionsStillApply() {
        Element box = new Element().addClass("b");
        Ui ui = ui(new Element().add(box), """
                @keyframes fade { to { opacity: 0; } }
                .b { opacity: 1 !important; animation: fade 1s linear; }
                """);
        at(ui, 0.5);
        assertEquals(1F, opacity(box), 1e-4);
    }

    @Test
    void animateToEasesThenKeepsTheValueInline() {
        Element box = new Element().addClass("b");
        Ui ui = ui(new Element().add(box), ".b { opacity: 1; }");
        clock[0] = 10;
        box.animateTo(Properties.OPACITY, 0.2F, 1F, Easing.LINEAR);
        at(ui, 10);
        at(ui, 10.5);
        assertEquals(0.6F, opacity(box), 1e-4);
        at(ui, 11);
        assertEquals(0.2F, opacity(box), 1e-4);
        assertEquals(0.2F, box.inlineValue(Properties.OPACITY), 1e-6);
        at(ui, 12);
        assertFalse(ui.isAnimating());
        assertEquals(0.2F, opacity(box), 1e-4);
    }

    @Test
    void javaKeyframesStartOnAttachAndCancelRemovesThem() {
        Element box = new Element().addClass("b");
        Keyframes slide = Keyframes.of("slide").at(0F, Properties.LEFT, Length.px(0)).at(1F, Properties.LEFT, Length.px(100));
        var playing = box.animate(slide, AnimationSpec.of("slide", 1F).easing(Easing.LINEAR));
        clock[0] = 5;
        Ui ui = ui(new Element().add(box), ".b { position: absolute; width: 5; height: 5; }");
        at(ui, 5.5);
        assertEquals(50, box.x());
        playing.cancel();
        at(ui, 5.6);
        assertEquals(0, box.x());
    }

    @Test
    void inheritedColourAnimatesIntoChildren() {
        Element label = new Element();
        Element box = new Element().addClass("b").add(label);
        Ui ui = ui(new Element().add(box), """
                .b { color: #000000; transition: color 1s linear; }
                .b:hover { color: #ffffff; }
                """);
        box.setState(PseudoState.HOVER, true);
        at(ui, 0);
        at(ui, 0.5);
        int mid = label.computedStyle().get(Properties.COLOR);
        assertEquals(0xFF636363, mid, "OKLab halfway between black and white");
    }

    @Test
    void sdfBackgroundsParseAndBlend() {
        Element box = new Element().addClass("b");
        Ui ui = ui(new Element().add(box), """
                .b { background: sdf(#ff0000, 2 4, 1, #000000); transition: background 1s linear; }
                .b:hover { background: sdf(gradient(#ff0000, #0000ff), 10); }
                """);
        Background.Sdf start = (Background.Sdf) box.computedStyle().get(Properties.BACKGROUND);
        assertEquals(new Background.Sdf(0xFFFF0000, 0xFFFF0000, 2, 4, 2, 4, 1, 0xFF000000), start);
        box.setState(PseudoState.HOVER, true);
        at(ui, 0);
        at(ui, 0.5);
        Background.Sdf mid = (Background.Sdf) box.computedStyle().get(Properties.BACKGROUND);
        assertEquals(6F, mid.topLeft(), 1e-4);
        assertEquals(7F, mid.topRight(), 1e-4);
        assertEquals(0.5F, mid.strokeWidth(), 1e-4);
        assertEquals(0xFFFF0000, mid.top());
    }

    @Test
    void badKeyframesAreReportedWithTheirLine() {
        Stylesheet.Parsed parsed = Stylesheet.parse("t", """
                @keyframes a {
                  150% { opacity: 1; }
                  to { opacity: banana; }
                }
                @media screen { .x { } }
                .b { animation: 1s; }
                """);
        List<String> problems = parsed.problems().stream().map(Stylesheet.Problem::toString).toList();
        assertEquals(4, problems.size(), problems.toString());
        assertTrue(problems.get(0).startsWith("t:2:"), problems.toString());
        assertTrue(problems.get(1).startsWith("t:3:"), problems.toString());
        assertTrue(problems.get(2).contains("@media"), problems.toString());
        assertTrue(problems.get(3).contains("@keyframes name"), problems.toString());
        assertEquals(1, parsed.sheet().keyframes().get("a").frames().size());
    }

    @Test
    void rotateToAFullTurnSpinsInsteadOfFoldingToZero() {
        Element box = new Element().addClass("b");
        Ui ui = ui(new Element().add(box), """
                @keyframes spin { to { transform: rotate(360deg); } }
                .b { animation: spin 1s linear infinite; }
                """);
        at(ui, 0.25);
        assertEquals(90F, box.computedStyle().get(Properties.TRANSFORM).rotation(), 1e-3);
        assertTrue(Properties.TRANSFORM.initial().isIdentity());
    }

    @Test
    void anAnimationWithoutKeyframesDoesNotKeepTheUiAnimating() {
        Element box = new Element().addClass("b");
        Ui ui = ui(new Element().add(box), ".b { animation: pluse 1s infinite; }");
        at(ui, 0.5);
        at(ui, 0.6);
        assertFalse(ui.isAnimating());
    }

    @Test
    void aZeroDurationForwardsAnimationHoldsItsLastFrame() {
        Element box = new Element().addClass("b");
        Ui ui = ui(new Element().add(box), """
                @keyframes show { to { opacity: 1; } }
                .b { opacity: 0; animation: show 0s forwards; }
                """);
        at(ui, 0.1);
        assertEquals(1F, opacity(box), 1e-4);
    }

    @Test
    void cancellingAFinishedForwardsAnimationRemovesItsValueNextFrame() {
        Element box = new Element().addClass("b");
        Ui ui = ui(new Element().add(box), ".b { opacity: 1; }");
        var playing = box.animate(Keyframes.of("fade").at(1F, Properties.OPACITY, 0F),
                AnimationSpec.of("fade", 1F).easing(Easing.LINEAR).fill(AnimationSpec.Fill.FORWARDS));
        at(ui, 0);
        at(ui, 2);
        assertEquals(0F, opacity(box), 1e-4);
        at(ui, 3);
        assertFalse(ui.isAnimating());
        playing.cancel();
        at(ui, 3.1);
        assertEquals(1F, opacity(box), 1e-4);
    }

    @Test
    void aChildDoesNotRestartItsTransitionWhileItsParentAnimatesAnInheritedValue() {
        Element label = new Element().addClass("c");
        Element box = new Element().addClass("b").add(label);
        Ui ui = ui(new Element().add(box), """
                .b { color: #000000; transition: color 1s linear; }
                .b:hover { color: #ffffff; }
                .c { transition: color 1s linear; }
                """);
        box.setState(PseudoState.HOVER, true);
        at(ui, 0);
        at(ui, 0.5);
        assertEquals(box.computedStyle().get(Properties.COLOR), label.computedStyle().get(Properties.COLOR));
        at(ui, 1.0);
        at(ui, 1.1);
        assertEquals(0xFFFFFFFF, (int) label.computedStyle().get(Properties.COLOR));
    }
}
