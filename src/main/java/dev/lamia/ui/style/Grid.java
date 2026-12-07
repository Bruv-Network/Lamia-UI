package dev.lamia.ui.style;

import java.util.ArrayList;
import java.util.List;

/** Grid values: track lists for {@code grid-template-*} and line placements for {@code grid-row/column}. */
public final class Grid {

    private Grid() {}

    public record Track(float value, Kind kind) {
        public enum Kind { PX, PERCENT, FR, AUTO, MIN_CONTENT, MAX_CONTENT }
    }

    public record Placement(Kind kind, int value) {
        public enum Kind { AUTO, LINE, SPAN }

        public static final Placement AUTO = new Placement(Kind.AUTO, 0);
    }

    /** {@code start / end}; a single value leaves the end automatic. */
    public record Lines(Placement start, Placement end) {
        public static final Lines AUTO = new Lines(Placement.AUTO, Placement.AUTO);
    }

    static List<Track> parseTracks(List<Token> tokens) {
        if (tokens.size() == 1 && tokens.get(0).isIdent("none")) return List.of();
        ArrayList<Track> tracks = new ArrayList<>();
        for (Token token : tokens) {
            if (token.kind() == Token.Kind.FUNCTION && token.text().equalsIgnoreCase("repeat")) {
                if (token.args().size() != 2) throw new IllegalArgumentException("repeat(count, tracks)");
                int count = positive(token.args().get(0), "repeat count");
                List<Track> inner = parseTracks(token.args().get(1));
                for (int i = 0; i < count; i++) tracks.addAll(inner);
            } else {
                tracks.add(track(token));
            }
        }
        return List.copyOf(tracks);
    }

    private static Track track(Token token) {
        if (token.isIdent("auto")) return new Track(0F, Track.Kind.AUTO);
        if (token.isIdent("min-content")) return new Track(0F, Track.Kind.MIN_CONTENT);
        if (token.isIdent("max-content")) return new Track(0F, Track.Kind.MAX_CONTENT);
        if (token.kind() == Token.Kind.NUMBER) {
            switch (token.unit()) {
                case "", "px": return new Track(token.number(), Track.Kind.PX);
                case "%": return new Track(token.number(), Track.Kind.PERCENT);
                case "fr": return new Track(token.number(), Track.Kind.FR);
                default: break;
            }
        }
        throw new IllegalArgumentException("bad grid track '" + token + "'");
    }

    static Lines parseLines(List<Token> tokens) {
        int slash = -1;
        for (int i = 0; i < tokens.size(); i++) if (tokens.get(i).kind() == Token.Kind.SLASH) slash = i;
        if (slash < 0) return new Lines(placement(tokens), Placement.AUTO);
        return new Lines(placement(tokens.subList(0, slash)), placement(tokens.subList(slash + 1, tokens.size())));
    }

    /** {@code auto}, a non-zero line number (negative counts from the end) or {@code span n} with n of 1 or more. */
    private static Placement placement(List<Token> tokens) {
        if (tokens.size() == 1 && tokens.get(0).isIdent("auto")) return Placement.AUTO;
        if (tokens.size() == 1) {
            int line = integer(tokens.get(0), "grid line");
            if (line == 0) throw new IllegalArgumentException("grid line 0 does not exist");
            return new Placement(Placement.Kind.LINE, line);
        }
        if (tokens.size() == 2 && tokens.get(0).isIdent("span"))
            return new Placement(Placement.Kind.SPAN, positive(tokens.subList(1, 2), "span"));
        throw new IllegalArgumentException("bad grid line '" + tokens + "'");
    }

    private static int positive(List<Token> tokens, String what) {
        if (tokens.size() != 1) throw new IllegalArgumentException(what + " must be one number");
        int value = integer(tokens.get(0), what);
        if (value < 1) throw new IllegalArgumentException(what + " must be 1 or more");
        return value;
    }

    private static int integer(Token token, String what) {
        if (token.kind() != Token.Kind.NUMBER || !token.unit().isEmpty() || token.number() != Math.rint(token.number()))
            throw new IllegalArgumentException(what + " must be a whole number, got '" + token + "'");
        return (int) token.number();
    }
}
