package dev.lamia.ui.paint;

/** One laid-out line of text. The host supplies the implementation and draws it; the engine only measures. */
public interface TextLine {

    int width();
}
