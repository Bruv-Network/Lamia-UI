package dev.lamia.ui.element;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Ui;
import dev.lamia.ui.style.Stylesheet;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** The shipped theme, read from the jar's resources as the client would. */
class DefaultThemeTest {

    private static Stylesheet theme() throws IOException {
        try (InputStream in = DefaultThemeTest.class.getResourceAsStream("/assets/lamiaui/lamia/default.lss")) {
            assertNotNull(in, "default.lss is on the class path");
            Stylesheet.Parsed parsed = Stylesheet.parse("default.lss", new String(in.readAllBytes(), StandardCharsets.UTF_8));
            assertEquals(List.of(), parsed.problems());
            return parsed.sheet();
        }
    }

    @Test
    void aListSizedByFlexGrowStaysInsideItsParent() throws IOException {
        ListView<Integer> list = new ListView<>(12, () -> new Element("row"), (row, item, index) -> {});
        list.items(IntStream.range(0, 5000).boxed().toList()).style("flex-grow: 1");
        Element column = new Element().style("flex-direction: column; height: 100").add(list);
        Ui ui = new Ui(new Element().style("flex-direction: column").add(column));
        ui.stylesheet(theme());
        ui.resize(200, 400);
        for (int frame = 0; frame < 5; frame++) ui.update();
        assertEquals(100, list.height());
        assertEquals(10, list.children().get(0).children().size(), "a pool for 100 px of 12 px rows");
    }
}
