package dev.lamia.ui.engine;

import java.util.Arrays;

/**
 * Reusable mutable character buffer for formatting counters, gauges and clocks without per-frame string allocation.
 */
public final class TextBuffer implements CharSequence {

    private static final long[] POW10 = {1L, 10L, 100L, 1_000L, 10_000L, 100_000L, 1_000_000L, 10_000_000L,
            100_000_000L, 1_000_000_000L};

    private char[] chars;
    private int length;
    private final char[] digits = new char[20];

    public TextBuffer(int capacity) {
        this.chars = new char[Math.max(16, capacity)];
    }

    public TextBuffer() {
        this(64);
    }

    public TextBuffer clear() {
        length = 0;
        return this;
    }

    public void setLength(int length) {
        if (length < 0 || length > this.length) throw new IndexOutOfBoundsException(length);
        this.length = length;
    }

    public char[] array() {
        return chars;
    }

    @Override
    public int length() {
        return length;
    }

    @Override
    public char charAt(int index) {
        if (index < 0 || index >= length) throw new IndexOutOfBoundsException(index);
        return chars[index];
    }

    @Override
    public CharSequence subSequence(int start, int end) {
        return new String(chars, start, end - start);
    }

    @Override
    public String toString() {
        return new String(chars, 0, length);
    }

    public boolean contentEquals(CharSequence other) {
        if (other == null || other.length() != length) return false;
        for (int i = 0; i < length; i++) if (chars[i] != other.charAt(i)) return false;
        return true;
    }

    public TextBuffer append(char c) {
        ensure(1);
        chars[length++] = c;
        return this;
    }

    public TextBuffer append(CharSequence text) {
        return append(text, 0, text.length());
    }

    public TextBuffer append(CharSequence text, int start, int end) {
        int count = end - start;
        if (count <= 0) return this;
        ensure(count);
        for (int i = 0; i < count; i++) chars[length++] = text.charAt(start + i);
        return this;
    }

    public TextBuffer append(long value) {
        if (value == Long.MIN_VALUE) return append("-9223372036854775808");
        if (value < 0L) {
            append('-');
            value = -value;
        }
        writeUnsigned(value);
        return this;
    }

    /** Appends {@code value} rounded to {@code decimals} (0 to 9) fractional digits. */
    public TextBuffer append(double value, int decimals) {
        if (Double.isNaN(value)) return append("NaN");
        if (Double.isInfinite(value)) return append(value < 0D ? "-Infinity" : "Infinity");
        int places = Math.max(0, Math.min(POW10.length - 1, decimals));
        if (value < 0D) {
            append('-');
            value = -value;
        }
        long scale = POW10[places];
        long scaled = Math.round(value * scale);
        writeUnsigned(scaled / scale);
        if (places > 0) {
            append('.');
            long frac = scaled % scale;
            for (long divisor = scale / 10L; divisor > 0L; divisor /= 10L) {
                append((char) ('0' + (frac / divisor) % 10L));
            }
        }
        return this;
    }

    /** Formats {@code seconds} as {@code M:SS} (or {@code H:MM:SS} from one hour), optionally with tenths. */
    public TextBuffer appendClock(double seconds, boolean tenths) {
        double clamped = Math.max(0D, seconds);
        long totalTenths = Math.round(clamped * 10D);
        long whole = tenths ? totalTenths / 10L : Math.round(clamped);
        long hours = whole / 3600L;
        long minutes = (whole % 3600L) / 60L;
        long secs = whole % 60L;
        if (hours > 0L) {
            append(hours).append(':');
            if (minutes < 10L) append('0');
        }
        append(minutes).append(':');
        if (secs < 10L) append('0');
        append(secs);
        if (tenths) append('.').append((char) ('0' + totalTenths % 10L));
        return this;
    }

    private void writeUnsigned(long value) {
        int pos = digits.length;
        do {
            digits[--pos] = (char) ('0' + value % 10L);
            value /= 10L;
        } while (value != 0L);
        int count = digits.length - pos;
        ensure(count);
        System.arraycopy(digits, pos, chars, length, count);
        length += count;
    }

    private void ensure(int extra) {
        int needed = length + extra;
        if (needed > chars.length) chars = Arrays.copyOf(chars, Math.max(needed, chars.length * 2));
    }
}
