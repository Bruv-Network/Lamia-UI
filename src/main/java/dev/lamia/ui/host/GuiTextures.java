package dev.lamia.ui.host;

import dev.lamia.ui.element.Canvas;

/** Turns free GUI drawing into a texture for a world panel; returns the texture's id, or null when it cannot. */
@FunctionalInterface
interface GuiTextures {

    String draw(int width, int height, Canvas.Drawing drawing);
}
