package dev.lamia.ui.style;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lamia.ui.paint.Background;
import java.util.List;
import org.junit.jupiter.api.Test;

class StylesheetTest {

    @Test
    void parsesRulesWithCommentsAndSelectorLists() {
        Stylesheet.Parsed parsed = Stylesheet.parse("t", """
                /* a comment
                   over two lines */
                button, .primary > label {
                    width: 40px;
                    color: #ff0000;
                }
                """);
        assertEquals(List.of(), parsed.problems());
        assertEquals(2, parsed.sheet().rules().size());
        Stylesheet.Rule first = parsed.sheet().rules().get(0);
        assertEquals(3, first.line());
        assertEquals(Length.px(40F), first.declarations().get(0).value());
        assertEquals(0xFFFF0000, first.declarations().get(1).value());
    }

    @Test
    void reportsBadDeclarationsWithLineAndKeepsTheRest() {
        Stylesheet.Parsed parsed = Stylesheet.parse("sheet.lss", """
                box {
                    width: 10;
                    colour: red;
                    height: wide;
                }
                :nope { width: 1; }
                label { color: blue; }
                """);
        List<String> problems = parsed.problems().stream().map(Stylesheet.Problem::toString).toList();
        assertEquals(3, problems.size(), problems.toString());
        assertTrue(problems.get(0).startsWith("sheet.lss:3: colour: unknown property"), problems.get(0));
        assertTrue(problems.get(1).startsWith("sheet.lss:4: height:"), problems.get(1));
        assertTrue(problems.get(2).startsWith("sheet.lss:6:"), problems.get(2));
        assertEquals(2, parsed.sheet().rules().size());
        assertEquals(1, parsed.sheet().rules().get(0).declarations().size());
    }

    @Test
    void expandsShorthands() {
        List<Declaration> margin = Properties.declarations("margin", "1 2 3", false);
        assertEquals(List.of(Length.px(1F), Length.px(2F), Length.px(3F), Length.px(2F)),
                margin.stream().map(Declaration::value).toList());
        List<Declaration> flex = Properties.declarations("flex", "2", true);
        assertEquals(2F, flex.get(0).value());
        assertEquals(Length.percent(0F), flex.get(2).value());
        assertTrue(flex.stream().allMatch(Declaration::important));
    }

    @Test
    void parsesImportantAndColours() {
        Stylesheet.Parsed parsed = Stylesheet.parse("t", "x { color: #12345680 !important; opacity: 0.5 }");
        Declaration color = parsed.sheet().rules().get(0).declarations().get(0);
        assertTrue(color.important());
        assertEquals(0x80123456, color.value());
        assertEquals(0xFFAABBCC, Colors.parse("#abc"));
    }

    @Test
    void parsesBackgrounds() {
        Object layered = Properties.declarations("background",
                "nine-slice(lamiaui:textures/gui/panel.png, 16, 16, 4), #c6c6c6", false).get(0).value();
        Background.Layers layers = assertInstanceOf(Background.Layers.class, layered);
        Background.NineSlice slice = assertInstanceOf(Background.NineSlice.class, layers.layers().get(0));
        assertEquals("lamiaui:textures/gui/panel.png", slice.sprite().texture());
        assertEquals(4, slice.left());
        assertEquals(new Background.Fill(0xFFC6C6C6), layers.layers().get(1));

        Object region = Properties.declarations("background", "sprite(\"gui/x.png\", 256, 256, 0, 166, 176, 90)", false)
                .get(0).value();
        Background.Sprite sprite = assertInstanceOf(Background.Sprite.class, region);
        assertEquals("minecraft:gui/x.png", sprite.texture());
        assertEquals(166, sprite.v());
        assertEquals(176, sprite.regionWidth());

        assertThrows(IllegalArgumentException.class, () -> Properties.declarations("background", "sprite(a)", false));
    }

    @Test
    void recoversAfterANestedBlockAndRejectsMalformedValues() {
        Stylesheet.Parsed parsed = Stylesheet.parse("t", "x { y { color: red } }\n.c { color: blue }\n.d, { width: 1 }");
        assertEquals(1, parsed.sheet().rules().size());
        assertEquals(2, parsed.problems().size(), parsed.problems().toString());

        for (String[] bad : new String[][] {
                {"grid-template-columns", "repeat(auto-fill, 10px)"},
                {"grid-template-columns", "repeat(-2, 10px)"},
                {"grid-column", "span 0"},
                {"grid-row", "0"},
                {"transform", "scale(2, 3)"},
                {"transform", "rotate(1deg, 2deg)"},
                {"background", "sprite(a, 256, 256, 0, 0)"},
                {"background", "sprite(\"mod:Textures/X.png\", 16, 16)"},
                {"padding", "5px-3"},
        }) {
            assertThrows(IllegalArgumentException.class, () -> Properties.declarations(bad[0], bad[1], false),
                    bad[0] + ": " + bad[1]);
        }
    }

    @Test
    void transformsComposeInWrittenOrder() {
        Transform rotated = (Transform) Properties.declarations("transform", "rotate(90deg) translate(10, 0)", false)
                .get(0).value();
        assertEquals(new Transform(0F, 10F, 1F, 90F), rotated);
        Transform scaled = (Transform) Properties.declarations("transform", "scale(2) translate(10)", false).get(0).value();
        assertEquals(new Transform(20F, 0F, 2F, 0F), scaled);
    }

    @Test
    void parsesGridAndTransforms() {
        Object tracks = Properties.declarations("grid-template-columns", "repeat(3, 1fr) 20px", false).get(0).value();
        assertEquals(4, ((List<?>) tracks).size());
        Grid.Lines lines = (Grid.Lines) Properties.declarations("grid-column", "1 / span 2", false).get(0).value();
        assertEquals(new Grid.Placement(Grid.Placement.Kind.SPAN, 2), lines.end());
        Transform transform = (Transform) Properties.declarations("transform", "translate(4, 2) scale(2) rotate(90deg)", false)
                .get(0).value();
        assertEquals(new Transform(4F, 2F, 2F, 90F), transform);
    }
}
