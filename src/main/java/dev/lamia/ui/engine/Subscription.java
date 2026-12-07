package dev.lamia.ui.engine;

/** Ends a subscription; closing twice is harmless. */
@FunctionalInterface
public interface Subscription extends AutoCloseable {

    @Override
    void close();
}
