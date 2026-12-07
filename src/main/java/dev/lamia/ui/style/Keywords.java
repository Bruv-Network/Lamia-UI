package dev.lamia.ui.style;

/** Keyword-valued properties. Constant names are the stylesheet keywords upper-cased with '-' as '_'. */
public final class Keywords {

    private Keywords() {}

    public enum Display { FLEX, GRID, BLOCK, NONE }

    public enum Position { RELATIVE, ABSOLUTE }

    public enum FlexDirection { ROW, COLUMN, ROW_REVERSE, COLUMN_REVERSE }

    public enum FlexWrap { NOWRAP, WRAP, WRAP_REVERSE }

    /** align-items / align-self; AUTO leaves the layout engine's default. */
    public enum Align { AUTO, START, END, FLEX_START, FLEX_END, CENTER, BASELINE, STRETCH }

    /** justify-content / align-content; AUTO leaves the layout engine's default. */
    public enum Distribute { AUTO, START, END, FLEX_START, FLEX_END, CENTER, STRETCH, SPACE_BETWEEN, SPACE_EVENLY, SPACE_AROUND }

    public enum Overflow { VISIBLE, HIDDEN }

    public enum TextAlign { LEFT, CENTER, RIGHT }

    /** NORMAL wraps text at word boundaries to fit; NOWRAP keeps only explicit line breaks. */
    public enum WhiteSpace { NORMAL, NOWRAP }

    public enum Visibility { VISIBLE, HIDDEN }
}
