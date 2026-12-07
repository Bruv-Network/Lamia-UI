package dev.lamia.ui.layout;

/**
 * A node's computed border box, relative to its parent's border box, with the margin, border and padding insets
 * (top, right, bottom, left) and the size of its content including overflow.
 */
public record Box(float x, float y, float width, float height, float[] margin, float[] border, float[] padding,
                  float contentWidth, float contentHeight) {

    public static final Box EMPTY = new Box(0F, 0F, 0F, 0F, new float[4], new float[4], new float[4], 0F, 0F);

    public float contentLeft() {
        return padding[3] + border[3];
    }

    public float contentTop() {
        return padding[0] + border[0];
    }

    public float innerWidth() {
        return width - padding[1] - padding[3] - border[1] - border[3];
    }

    public float innerHeight() {
        return height - padding[0] - padding[2] - border[0] - border[2];
    }
}
