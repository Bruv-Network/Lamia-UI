package dev.lamia.ui.layout;

/**
 * Intrinsic size of a leaf, such as text. A known dimension is NaN when free. An available dimension is a
 * definite size, {@link Float#POSITIVE_INFINITY} for max-content or 0 for min-content.
 */
@FunctionalInterface
public interface Measure {

    Size measure(float knownWidth, float knownHeight, float availableWidth, float availableHeight);

    record Size(float width, float height) {}
}
