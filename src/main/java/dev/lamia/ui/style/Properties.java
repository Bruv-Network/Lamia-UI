package dev.lamia.ui.style;

import dev.lamia.ui.paint.Background;
import dev.lamia.ui.style.Keywords.Align;
import dev.lamia.ui.style.Keywords.Display;
import dev.lamia.ui.style.Keywords.Distribute;
import dev.lamia.ui.style.Keywords.FlexDirection;
import dev.lamia.ui.style.Keywords.FlexWrap;
import dev.lamia.ui.style.Keywords.Overflow;
import dev.lamia.ui.style.Keywords.Position;
import dev.lamia.ui.style.Keywords.TextAlign;
import dev.lamia.ui.style.Keywords.Visibility;
import dev.lamia.ui.style.Keywords.WhiteSpace;
import dev.lamia.ui.style.Property.Effect;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/** Every style property Lamia understands, and the shorthands that expand into them. */
public final class Properties {

    private static final List<Property<?>> ALL = new ArrayList<>();
    private static final Map<String, Property<?>> BY_NAME = new HashMap<>();
    private static final Map<String, Function<List<Token>, List<Declaration>>> SHORTHANDS = new HashMap<>();
    private static final Map<String, List<Property<?>>> MEMBERS = new HashMap<>();

    public static final Property<Display> DISPLAY = layout("display", Display.FLEX, t -> Values.keyword(Display.class, t));
    public static final Property<Position> POSITION = layout("position", Position.RELATIVE, t -> Values.keyword(Position.class, t));
    public static final Property<FlexDirection> FLEX_DIRECTION =
            layout("flex-direction", FlexDirection.ROW, t -> Values.keyword(FlexDirection.class, t));
    public static final Property<FlexWrap> FLEX_WRAP = layout("flex-wrap", FlexWrap.NOWRAP, t -> Values.keyword(FlexWrap.class, t));
    public static final Property<Float> FLEX_GROW = number("flex-grow", 0F);
    public static final Property<Float> FLEX_SHRINK = number("flex-shrink", 1F);
    public static final Property<Length> FLEX_BASIS = length("flex-basis", Length.AUTO);
    public static final Property<Distribute> JUSTIFY_CONTENT =
            layout("justify-content", Distribute.AUTO, t -> Values.keyword(Distribute.class, t));
    public static final Property<Distribute> ALIGN_CONTENT =
            layout("align-content", Distribute.AUTO, t -> Values.keyword(Distribute.class, t));
    public static final Property<Align> ALIGN_ITEMS = layout("align-items", Align.AUTO, t -> Values.keyword(Align.class, t));
    public static final Property<Align> ALIGN_SELF = layout("align-self", Align.AUTO, t -> Values.keyword(Align.class, t));
    public static final Property<Length> ROW_GAP = length("row-gap", Length.ZERO);
    public static final Property<Length> COLUMN_GAP = length("column-gap", Length.ZERO);

    public static final Property<Length> WIDTH = length("width", Length.AUTO);
    public static final Property<Length> HEIGHT = length("height", Length.AUTO);
    public static final Property<Length> MIN_WIDTH = length("min-width", Length.AUTO);
    public static final Property<Length> MIN_HEIGHT = length("min-height", Length.AUTO);
    public static final Property<Length> MAX_WIDTH = length("max-width", Length.AUTO);
    public static final Property<Length> MAX_HEIGHT = length("max-height", Length.AUTO);
    public static final Property<Float> ASPECT_RATIO = register("aspect-ratio", Float.NaN, false, Effect.LAYOUT, Properties::aspectRatio, Properties::lerp);

    public static final Property<Length> TOP = length("top", Length.AUTO);
    public static final Property<Length> RIGHT = length("right", Length.AUTO);
    public static final Property<Length> BOTTOM = length("bottom", Length.AUTO);
    public static final Property<Length> LEFT = length("left", Length.AUTO);

    public static final Property<Length> MARGIN_TOP = length("margin-top", Length.ZERO);
    public static final Property<Length> MARGIN_RIGHT = length("margin-right", Length.ZERO);
    public static final Property<Length> MARGIN_BOTTOM = length("margin-bottom", Length.ZERO);
    public static final Property<Length> MARGIN_LEFT = length("margin-left", Length.ZERO);
    public static final Property<Length> PADDING_TOP = length("padding-top", Length.ZERO);
    public static final Property<Length> PADDING_RIGHT = length("padding-right", Length.ZERO);
    public static final Property<Length> PADDING_BOTTOM = length("padding-bottom", Length.ZERO);
    public static final Property<Length> PADDING_LEFT = length("padding-left", Length.ZERO);
    /** Layout insets only; what is drawn there comes from {@code background}. */
    public static final Property<Length> BORDER_TOP = length("border-top-width", Length.ZERO);
    public static final Property<Length> BORDER_RIGHT = length("border-right-width", Length.ZERO);
    public static final Property<Length> BORDER_BOTTOM = length("border-bottom-width", Length.ZERO);
    public static final Property<Length> BORDER_LEFT = length("border-left-width", Length.ZERO);

    public static final Property<Overflow> OVERFLOW = layout("overflow", Overflow.VISIBLE, t -> Values.keyword(Overflow.class, t));
    public static final Property<List<Grid.Track>> GRID_TEMPLATE_COLUMNS = layout("grid-template-columns", List.of(), Grid::parseTracks);
    public static final Property<List<Grid.Track>> GRID_TEMPLATE_ROWS = layout("grid-template-rows", List.of(), Grid::parseTracks);
    public static final Property<Grid.Lines> GRID_COLUMN = layout("grid-column", Grid.Lines.AUTO, Grid::parseLines);
    public static final Property<Grid.Lines> GRID_ROW = layout("grid-row", Grid.Lines.AUTO, Grid::parseLines);
    public static final Property<WhiteSpace> WHITE_SPACE =
            register("white-space", WhiteSpace.NORMAL, true, Effect.LAYOUT, t -> Values.keyword(WhiteSpace.class, t), null);

    public static final Property<Background> BACKGROUND = register("background", Background.NONE, false, Effect.PAINT, Backgrounds::parse, Backgrounds::blend);
    public static final Property<Integer> COLOR = color("color", 0xFF404040, true);
    /** Placeholder text in an empty text field; vanilla's EditBox hint grey by default. */
    public static final Property<Integer> HINT_COLOR = color("hint-color", 0xFF808080, true);
    public static final Property<Boolean> TEXT_SHADOW = paint("text-shadow", false, true, Values::bool);
    public static final Property<TextAlign> TEXT_ALIGN = paint("text-align", TextAlign.LEFT, true, t -> Values.keyword(TextAlign.class, t));
    public static final Property<Visibility> VISIBILITY =
            paint("visibility", Visibility.VISIBLE, true, t -> Values.keyword(Visibility.class, t));
    public static final Property<Float> OPACITY = register("opacity", 1F, false, Effect.PAINT, t -> clamp01(Values.number(t)), Properties::lerp);
    public static final Property<Transform> TRANSFORM = register("transform", Transform.NONE, false, Effect.PAINT, Transform::parse, Transform::lerp);
    /** CSS transitions: which properties ease to a new value, over how long, with which timing. Not inherited. */
    public static final Property<List<Transition>> TRANSITION = paint("transition", List.of(), false, Transition::parseList);
    /** Keyframe animations by {@code @keyframes} name, CSS's {@code animation} shorthand. */
    public static final Property<List<AnimationSpec>> ANIMATION = paint("animation", List.of(), false, AnimationSpec::parseList);
    public static final Property<Integer> Z_INDEX = register("z-index", 0, false, Effect.PAINT, t -> Math.round(Values.number(t)), (a, b, t) -> Math.round(a + (b - a) * t));

    static final Property<?>[] ARRAY = ALL.toArray(Property<?>[]::new);
    static final Property<?>[] INHERITED = ALL.stream().filter(Property::inherited).toArray(Property<?>[]::new);
    static final Property<?>[] ANIMATABLE = ALL.stream().filter(Property::animatable).toArray(Property<?>[]::new);
    private static final List<Property<?>> ALL_VIEW = Collections.unmodifiableList(ALL);

    static {
        if (ARRAY.length > Long.SIZE) throw new IllegalStateException("too many properties for bitmask: " + ARRAY.length);
        box("margin", MARGIN_TOP, MARGIN_RIGHT, MARGIN_BOTTOM, MARGIN_LEFT);
        box("padding", PADDING_TOP, PADDING_RIGHT, PADDING_BOTTOM, PADDING_LEFT);
        box("inset", TOP, RIGHT, BOTTOM, LEFT);
        box("border-width", BORDER_TOP, BORDER_RIGHT, BORDER_BOTTOM, BORDER_LEFT);
        SHORTHANDS.put("gap", tokens -> {
            if (tokens.size() > 2) throw new IllegalArgumentException("gap takes one or two lengths");
            Length row = Values.length(tokens.get(0));
            Length column = tokens.size() == 2 ? Values.length(tokens.get(1)) : row;
            return List.of(Declaration.of(ROW_GAP, row), Declaration.of(COLUMN_GAP, column));
        });
        SHORTHANDS.put("flex", Properties::flex);
        MEMBERS.put("gap", List.of(ROW_GAP, COLUMN_GAP));
        MEMBERS.put("flex", List.of(FLEX_GROW, FLEX_SHRINK, FLEX_BASIS));
    }

    private Properties() {}

    public static List<Property<?>> all() {
        return ALL_VIEW;
    }

    public static Property<?> byName(String name) {
        return BY_NAME.get(name.toLowerCase(Locale.ROOT));
    }

    /** Parses one {@code name: value}, expanding shorthands; throws {@link IllegalArgumentException} on errors. */
    public static List<Declaration> declarations(String name, String value, boolean important) {
        String key = name.trim().toLowerCase(Locale.ROOT);
        List<Token> tokens = Token.tokenize(value);
        if (tokens.isEmpty()) throw new IllegalArgumentException("'" + key + "' has no value");
        Function<List<Token>, List<Declaration>> shorthand = SHORTHANDS.get(key);
        if (shorthand != null) {
            List<Declaration> expanded = shorthand.apply(tokens);
            if (!important) return expanded;
            return expanded.stream().map(d -> new Declaration(d.property(), d.value(), true)).toList();
        }
        Property<?> property = BY_NAME.get(key);
        if (property == null) throw new IllegalArgumentException("unknown property '" + key + "'");
        return List.of(new Declaration(property, property.parse(tokens), important));
    }

    private static <T> Property<T> layout(String name, T initial, Property.Parser<T> parser) {
        return register(name, initial, false, Effect.LAYOUT, parser, null);
    }

    private static Property<Length> length(String name, Length initial) {
        return register(name, initial, false, Effect.LAYOUT, Values::length, Length::lerp);
    }

    private static Property<Float> number(String name, float initial) {
        return register(name, initial, false, Effect.LAYOUT, Values::number, Properties::lerp);
    }

    private static <T> Property<T> paint(String name, T initial, boolean inherited, Property.Parser<T> parser) {
        return register(name, initial, inherited, Effect.PAINT, parser, null);
    }

    private static Property<Integer> color(String name, int initial, boolean inherited) {
        return register(name, initial, inherited, Effect.PAINT, Values::color, Colors::mix);
    }

    private static <T> Property<T> register(String name, T initial, boolean inherited, Effect effect,
                                            Property.Parser<T> parser, Property.Blend<T> blend) {
        Property<T> property = new Property<>(ALL.size(), name, initial, inherited, effect, parser, blend);
        ALL.add(property);
        BY_NAME.put(name, property);
        return property;
    }

    /** The longhands a name stands for in a {@code transition} list: itself, or a shorthand's members. */
    static List<Property<?>> expand(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        List<Property<?>> members = MEMBERS.get(key);
        if (members != null) return members;
        Property<?> property = BY_NAME.get(key);
        if (property == null) throw new IllegalArgumentException("unknown property '" + name + "'");
        return List.of(property);
    }

    private static Float lerp(Float from, Float to, float t) {
        if (from.isNaN() || to.isNaN()) return t < 0.5F ? from : to;
        return from + (to - from) * t;
    }

    /** CSS box shorthand: one to four lengths, clockwise from the top. */
    private static void box(String name, Property<Length> top, Property<Length> right, Property<Length> bottom, Property<Length> left) {
        MEMBERS.put(name, List.of(top, right, bottom, left));
        SHORTHANDS.put(name, tokens -> {
            Length[] v = new Length[tokens.size()];
            for (int i = 0; i < v.length; i++) v[i] = Values.length(tokens.get(i));
            Length t, r, b, l;
            switch (v.length) {
                case 1 -> t = r = b = l = v[0];
                case 2 -> { t = b = v[0]; r = l = v[1]; }
                case 3 -> { t = v[0]; r = l = v[1]; b = v[2]; }
                case 4 -> { t = v[0]; r = v[1]; b = v[2]; l = v[3]; }
                default -> throw new IllegalArgumentException(name + " takes one to four lengths");
            }
            return List.of(Declaration.of(top, t), Declaration.of(right, r), Declaration.of(bottom, b), Declaration.of(left, l));
        });
    }

    /** {@code none}, {@code auto}, {@code <grow>}, {@code <grow> <shrink>} or {@code <grow> <shrink> <basis>}. */
    private static List<Declaration> flex(List<Token> tokens) {
        if (tokens.size() == 1 && tokens.get(0).isIdent("none"))
            return flexDeclarations(0F, 0F, Length.AUTO);
        if (tokens.size() == 1 && tokens.get(0).isIdent("auto"))
            return flexDeclarations(1F, 1F, Length.AUTO);
        if (tokens.size() > 3) throw new IllegalArgumentException("flex takes at most three values");
        float grow = Values.number(List.of(tokens.get(0)));
        float shrink = tokens.size() > 1 ? Values.number(List.of(tokens.get(1))) : 1F;
        Length basis = tokens.size() > 2 ? Values.length(tokens.get(2)) : Length.percent(0F);
        return flexDeclarations(grow, shrink, basis);
    }

    private static List<Declaration> flexDeclarations(float grow, float shrink, Length basis) {
        return List.of(Declaration.of(FLEX_GROW, grow), Declaration.of(FLEX_SHRINK, shrink), Declaration.of(FLEX_BASIS, basis));
    }

    private static float aspectRatio(List<Token> tokens) {
        if (tokens.size() == 1 && tokens.get(0).isIdent("auto")) return Float.NaN;
        if (tokens.size() == 3 && tokens.get(1).kind() == Token.Kind.SLASH)
            return Values.number(List.of(tokens.get(0))) / Values.number(List.of(tokens.get(2)));
        return Values.number(tokens);
    }

    private static float clamp01(float value) {
        return Math.max(0F, Math.min(1F, value));
    }
}
