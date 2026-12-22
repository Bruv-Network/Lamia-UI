package dev.lamia.ui.layout;

import dev.lamia.ui.style.ComputedStyle;
import dev.lamia.ui.style.Grid;
import dev.lamia.ui.style.Keywords;
import dev.lamia.ui.style.Length;
import dev.lamia.ui.style.Properties;
import dev.lamia.ui.style.Property;
import dev.vfyjxf.taffy.geometry.TaffyLine;
import dev.vfyjxf.taffy.geometry.TaffyPoint;
import dev.vfyjxf.taffy.geometry.TaffyRect;
import dev.vfyjxf.taffy.geometry.TaffySize;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import dev.vfyjxf.taffy.style.GridPlacement;
import dev.vfyjxf.taffy.style.LengthPercentage;
import dev.vfyjxf.taffy.style.LengthPercentageAuto;
import dev.vfyjxf.taffy.style.Overflow;
import dev.vfyjxf.taffy.style.TaffyDimension;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import dev.vfyjxf.taffy.style.TaffyPosition;
import dev.vfyjxf.taffy.style.TaffyStyle;
import dev.vfyjxf.taffy.style.TrackSizingFunction;
import java.util.ArrayList;
import java.util.List;

/** Maps Lamia's computed style onto taffy's. Percentages are stored as fractions, as taffy expects. */
final class TaffyStyles {

    private TaffyStyles() {}

    static TaffyStyle from(ComputedStyle s) {
        TaffyStyle t = new TaffyStyle();
        t.display = switch (s.get(Properties.DISPLAY)) {
            case FLEX -> TaffyDisplay.FLEX;
            case GRID -> TaffyDisplay.GRID;
            case BLOCK -> TaffyDisplay.BLOCK;
            case NONE -> TaffyDisplay.NONE;
        };
        t.position = s.get(Properties.POSITION) == Keywords.Position.ABSOLUTE ? TaffyPosition.ABSOLUTE : TaffyPosition.RELATIVE;
        t.flexDirection = switch (s.get(Properties.FLEX_DIRECTION)) {
            case ROW -> FlexDirection.ROW;
            case COLUMN -> FlexDirection.COLUMN;
            case ROW_REVERSE -> FlexDirection.ROW_REVERSE;
            case COLUMN_REVERSE -> FlexDirection.COLUMN_REVERSE;
        };
        t.flexWrap = switch (s.get(Properties.FLEX_WRAP)) {
            case NOWRAP -> FlexWrap.NO_WRAP;
            case WRAP -> FlexWrap.WRAP;
            case WRAP_REVERSE -> FlexWrap.WRAP_REVERSE;
        };
        t.flexGrow = s.get(Properties.FLEX_GROW);
        t.flexShrink = s.get(Properties.FLEX_SHRINK);
        t.flexBasis = dimension(s.get(Properties.FLEX_BASIS));
        t.justifyContent = alignContent(s.get(Properties.JUSTIFY_CONTENT));
        t.alignContent = alignContent(s.get(Properties.ALIGN_CONTENT));
        t.alignItems = alignItems(s.get(Properties.ALIGN_ITEMS));
        t.alignSelf = alignItems(s.get(Properties.ALIGN_SELF));
        t.gap = TaffySize.of(lengthPercentage(s.get(Properties.COLUMN_GAP)), lengthPercentage(s.get(Properties.ROW_GAP)));

        t.size = size(s, Properties.WIDTH, Properties.HEIGHT);
        t.minSize = size(s, Properties.MIN_WIDTH, Properties.MIN_HEIGHT);
        t.maxSize = size(s, Properties.MAX_WIDTH, Properties.MAX_HEIGHT);
        t.aspectRatio = s.get(Properties.ASPECT_RATIO);
        // TaffyRect's constructor takes left, right, top, bottom (its ltrb factory reorders).
        t.inset = new TaffyRect<>(auto(s.get(Properties.LEFT)), auto(s.get(Properties.RIGHT)),
                auto(s.get(Properties.TOP)), auto(s.get(Properties.BOTTOM)));
        t.margin = new TaffyRect<>(auto(s.get(Properties.MARGIN_LEFT)), auto(s.get(Properties.MARGIN_RIGHT)),
                auto(s.get(Properties.MARGIN_TOP)), auto(s.get(Properties.MARGIN_BOTTOM)));
        t.padding = new TaffyRect<>(lengthPercentage(s.get(Properties.PADDING_LEFT)), lengthPercentage(s.get(Properties.PADDING_RIGHT)),
                lengthPercentage(s.get(Properties.PADDING_TOP)), lengthPercentage(s.get(Properties.PADDING_BOTTOM)));
        t.border = new TaffyRect<>(lengthPercentage(s.get(Properties.BORDER_LEFT)), lengthPercentage(s.get(Properties.BORDER_RIGHT)),
                lengthPercentage(s.get(Properties.BORDER_TOP)), lengthPercentage(s.get(Properties.BORDER_BOTTOM)));
        Overflow overflow = s.get(Properties.OVERFLOW) == Keywords.Overflow.HIDDEN ? Overflow.HIDDEN : Overflow.VISIBLE;
        t.overflow = new TaffyPoint<>(overflow, overflow);

        t.gridTemplateColumns = tracks(s.get(Properties.GRID_TEMPLATE_COLUMNS));
        t.gridTemplateRows = tracks(s.get(Properties.GRID_TEMPLATE_ROWS));
        t.gridColumn = lines(s.get(Properties.GRID_COLUMN));
        t.gridRow = lines(s.get(Properties.GRID_ROW));
        return t;
    }

    private static TaffySize<TaffyDimension> size(ComputedStyle s, Property<Length> width, Property<Length> height) {
        return TaffySize.of(dimension(s.get(width)), dimension(s.get(height)));
    }

    private static TaffyDimension dimension(Length length) {
        return switch (length.unit()) {
            case PX -> TaffyDimension.length(length.value());
            case PERCENT -> TaffyDimension.percent(length.value() / 100F);
            case AUTO -> TaffyDimension.auto();
        };
    }

    private static LengthPercentageAuto auto(Length length) {
        return switch (length.unit()) {
            case PX -> LengthPercentageAuto.length(length.value());
            case PERCENT -> LengthPercentageAuto.percent(length.value() / 100F);
            case AUTO -> LengthPercentageAuto.auto();
        };
    }

    /** Padding, border and gap have no {@code auto}; it reads as zero, as in CSS. */
    private static LengthPercentage lengthPercentage(Length length) {
        return switch (length.unit()) {
            case PX -> LengthPercentage.length(length.value());
            case PERCENT -> LengthPercentage.percent(length.value() / 100F);
            case AUTO -> LengthPercentage.ZERO;
        };
    }

    private static AlignContent alignContent(Keywords.Distribute d) {
        return switch (d) {
            case AUTO -> AlignContent.AUTO;
            case START -> AlignContent.START;
            case END -> AlignContent.END;
            case FLEX_START -> AlignContent.FLEX_START;
            case FLEX_END -> AlignContent.FLEX_END;
            case CENTER -> AlignContent.CENTER;
            case STRETCH -> AlignContent.STRETCH;
            case SPACE_BETWEEN -> AlignContent.SPACE_BETWEEN;
            case SPACE_EVENLY -> AlignContent.SPACE_EVENLY;
            case SPACE_AROUND -> AlignContent.SPACE_AROUND;
        };
    }

    private static AlignItems alignItems(Keywords.Align a) {
        return switch (a) {
            case AUTO -> AlignItems.AUTO;
            case START -> AlignItems.START;
            case END -> AlignItems.END;
            case FLEX_START -> AlignItems.FLEX_START;
            case FLEX_END -> AlignItems.FLEX_END;
            case CENTER -> AlignItems.CENTER;
            case BASELINE -> AlignItems.BASELINE;
            case STRETCH -> AlignItems.STRETCH;
        };
    }

    private static List<TrackSizingFunction> tracks(List<Grid.Track> tracks) {
        if (tracks.isEmpty()) return List.of();
        List<TrackSizingFunction> out = new ArrayList<>(tracks.size());
        for (int i = 0, n = tracks.size(); i < n; i++) {
            Grid.Track track = tracks.get(i);
            out.add(switch (track.kind()) {
                case PX -> TrackSizingFunction.fixed(track.value());
                case PERCENT -> TrackSizingFunction.percent(track.value() / 100F);
                case FR -> TrackSizingFunction.fr(track.value());
                case AUTO -> TrackSizingFunction.auto();
                case MIN_CONTENT -> TrackSizingFunction.minContent();
                case MAX_CONTENT -> TrackSizingFunction.maxContent();
            });
        }
        return out;
    }

    private static TaffyLine<GridPlacement> lines(Grid.Lines lines) {
        return new TaffyLine<>(placement(lines.start()), placement(lines.end()));
    }

    private static GridPlacement placement(Grid.Placement placement) {
        return switch (placement.kind()) {
            case AUTO -> GridPlacement.auto();
            case LINE -> GridPlacement.line(placement.value());
            case SPAN -> GridPlacement.span(placement.value());
        };
    }
}
