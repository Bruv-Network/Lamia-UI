package dev.lamia.ui.svg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SvgImageTest {

    private static SvgImage svg(String body) throws IOException {
        String file = "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 10 10'>" + body + "</svg>";
        return SvgImage.read(new ByteArrayInputStream(file.getBytes(StandardCharsets.UTF_8)));
    }

    /** The colour at a point of the 10 by 10 picture drawn 40 pixels wide, well inside any edge. */
    private static String at(String body, double x, double y) throws IOException {
        return String.format("%08x", svg(body).pixels(40, 40, 0)[(int) (y * 4) * 40 + (int) (x * 4)]);
    }

    @Test
    void shapesFillWhereTheyStand() throws IOException {
        assertEquals("ffff0000", at("<rect x='2' y='2' width='4' height='4' fill='red'/>", 4, 4));
        assertEquals("00000000", at("<rect x='2' y='2' width='4' height='4' fill='red'/>", 8, 8));
        assertEquals("ff000000", at("<circle cx='5' cy='5' r='3'/>", 5, 5));
        assertEquals("ff00ff00", at("<polygon points='0,0 10,0 0,10' fill='#0f0'/>", 2, 2));
        assertEquals("ff0000ff", at("<line x1='0' y1='5' x2='10' y2='5' stroke='rgb(0,0,255)' stroke-width='2'/>", 5, 5));
    }

    @Test
    void pathDataReadsEveryWayItIsWritten() {
        Rectangle2D square = new Rectangle2D.Double(1, 1, 4, 4);
        for (String d : new String[] {"M1 1H5V5H1Z", "m1,1h4v4h-4z", "M1 1 5 1 5 5 1 5z", "M1 1l4 0 0 4-4 0z", "M1,1L5,1L5,5L1,5Z"}) {
            assertEquals(square, SvgPath.path(d).getBounds2D(), d);
        }
        assertEquals(new Rectangle2D.Double(0.5, 0.25, 1, 1), SvgPath.path("M.5.25 1.5.25 1.5 1.25").getBounds2D());
        assertEquals(new Rectangle2D.Double(0, 0, 100, 5), SvgPath.path("M0 0L1e2 5").getBounds2D());
        assertEquals(new Rectangle2D.Double(0, 0, 4, 0), SvgPath.path("M0 0L4 0L oops 9 9").getBounds2D());
    }

    @Test
    void arcsReachTheirEndOnTheRightSide() {
        Path2D over = SvgPath.path("M0 5a5 5 0 0 1 10 0"), under = SvgPath.path("M0 5a5 5 0 0010 0");
        assertEquals(0, over.getBounds2D().getMinY(), 1e-6);
        assertEquals(10, under.getBounds2D().getMaxY(), 1e-6);
        assertEquals(10, over.getCurrentPoint().getX(), 1e-9);
        // Radii too small to reach are grown until they do.
        assertEquals(0, SvgPath.path("M0 5A1 1 0 0 1 10 5").getBounds2D().getMinY(), 1e-6);
    }

    @Test
    void groupsPassStyleDownAndPlaceTheirChildren() throws IOException {
        String body = "<g fill='blue' transform='translate(4 4) scale(2)'><rect width='1' height='1'/></g>";
        assertEquals("ff0000ff", at(body, 5, 5));
        assertEquals("00000000", at(body, 7, 7));
        assertEquals("ff008000", at("<style>.a{fill:red}</style><rect class='a' style='fill:green' width='9' height='9'/>", 5, 5));
        assertEquals("ffff0000", at("<style>/* x */ .a, .b { fill: red }</style><rect class='b' fill='blue' width='9' height='9'/>", 5, 5));
    }

    @Test
    void groupOpacityFadesOverlapsAsOne() throws IOException {
        String two = "<rect width='6' height='6' fill='red'/><rect x='2' y='2' width='6' height='6' fill='red'/>";
        assertEquals(at("<g opacity='.5'>" + two + "</g>", 1, 1), at("<g opacity='.5'>" + two + "</g>", 4, 4));
        assertEquals("80", at("<g opacity='.5'>" + two + "</g>", 4, 4).substring(0, 2));
    }

    @Test
    void gradientsRunAcrossTheShapeAndShareStops() throws IOException {
        String body = "<defs><linearGradient id='a'><stop stop-color='red'/><stop offset='1' stop-color='blue'/></linearGradient>"
                + "<linearGradient id='b' href='#a' x2='0' y2='1'/></defs><rect width='10' height='10' fill='url(#%s)'/>";
        String left = at(body.formatted("a"), 0.2, 5), right = at(body.formatted("a"), 9.7, 5);
        assertTrue(left.startsWith("fff") && left.endsWith("0" + left.charAt(7)), left);
        assertTrue(right.startsWith("ff0") && right.compareTo("ff0000f0") > 0, right);
        assertEquals(at(body.formatted("b"), 1, 5), at(body.formatted("b"), 9, 5));
        String hard = "<defs><linearGradient id='c'><stop offset='.5' stop-color='red'/><stop offset='.5' stop-color='blue'/>"
                + "</linearGradient></defs><rect width='10' height='10' fill='url(#c)'/>";
        assertEquals("ffff0000", at(hard, 4, 5));
        assertEquals("ff0000ff", at(hard, 6, 5));
        String end = "<defs><linearGradient id='d'><stop stop-color='red'/><stop offset='1' stop-color='red'/>"
                + "<stop offset='1' stop-color='blue'/><stop offset='1' stop-color='lime'/></linearGradient></defs>"
                + "<rect width='10' height='10' fill='url(#d)'/>";
        assertEquals("ffff0000", at(end, 5, 5));
    }

    @Test
    void useClipAndLoopsOfReferences() throws IOException {
        String body = "<defs><rect id='r' width='4' height='4' fill='lime'/><clipPath id='c'><circle cx='2' cy='2' r='1'/></clipPath></defs>";
        assertEquals("ff00ff00", at(body + "<use href='#r' x='5' y='5'/>", 7, 7));
        assertEquals("00000000", at(body + "<g clip-path='url(#c)'><use href='#r'/></g>", 3.7, 3.7));
        assertEquals("ff00ff00", at(body + "<g clip-path='url(#c)'><use href='#r'/></g>", 2, 2));
        at("<g id='g'><use href='#g'/></g>", 5, 5);
        at("<linearGradient id='x' href='#x'/><rect width='9' height='9' fill='url(#x)'/>", 5, 5);
    }

    @Test
    void aspectRatioIsKeptUnlessToldOtherwise() throws IOException {
        SvgImage image = svg("<rect width='10' height='10' fill='red'/>");
        int[] wide = image.pixels(40, 20, 0);
        assertEquals(0, wide[10 * 40 + 2] >>> 24);
        assertEquals(0xFFFF0000, wide[10 * 40 + 20]);
    }

    @Test
    void theBorderIsClearButKeepsTheColourBesideIt() throws IOException {
        int[] pixels = svg("<rect width='10' height='10' fill='red'/>").pixels(8, 8, 1);
        assertEquals(100, pixels.length);
        assertEquals(0x00FF0000, pixels[5]);
        assertEquals(0xFFFF0000, pixels[11]);
    }

    @Test
    void whatIsLeftOutIsNamed() throws IOException {
        assertEquals(Set.of("filter", "text"), svg("<text>hi</text><g filter='url(#f)'><rect width='1' height='1'/></g>").skipped());
    }

    @Test
    void badFilesAreRefusedAndEntitiesNotLoaded() {
        for (String file : new String[] {"", "<html/>", "<svg><g></svg>", "<svg viewBox='0 0 0 0' width='0'/>",
                "<!DOCTYPE svg [<!ENTITY x SYSTEM 'file:///etc/hosts'>]><svg viewBox='0 0 1 1'><style>&x;</style></svg>"}) {
            assertThrows(IOException.class, () -> SvgImage.read(new ByteArrayInputStream(file.getBytes(StandardCharsets.UTF_8))), file);
        }
    }

    @Test
    void theGalleryPictureDrawsWhole() throws IOException {
        try (InputStream in = SvgImageTest.class.getResourceAsStream("/assets/lamiaui/svg/gallery.svg")) {
            SvgImage image = SvgImage.read(in);
            assertEquals(Set.of(), image.skipped());
            int[] pixels = image.pixels(64, 64, 0);
            assertEquals(0, pixels[0]);
            assertEquals(0xFF, pixels[32 * 64 + 32] >>> 24);
        }
    }
}
