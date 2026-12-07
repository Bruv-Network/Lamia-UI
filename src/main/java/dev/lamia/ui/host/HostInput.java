package dev.lamia.ui.host;

import com.mojang.blaze3d.platform.InputConstants;
import dev.golem.core.gui.CharInput;
import dev.golem.core.gui.KeyInput;
import dev.golem.core.gui.MouseInput;
import dev.lamia.ui.engine.Input;
import dev.lamia.ui.engine.Key;
import net.minecraft.client.Minecraft;

/**
 * Feeds Golem Core's input records into a tree's {@link Input}. Key codes are compared with vanilla's
 * {@code InputConstants}, which name the same keys on every node though 26.3's codes are SDL's.
 */
public final class HostInput {

    private HostInput() {}

    public static boolean pressed(Input input, MouseInput event, boolean doubleClick) {
        return input.pointerDown((float) event.x(), (float) event.y(), event.button(), pointerModifiers(event), doubleClick);
    }

    public static boolean released(Input input, MouseInput event) {
        return input.pointerUp((float) event.x(), (float) event.y(), event.button(), pointerModifiers(event));
    }

    public static boolean dragged(Input input, MouseInput event, double dx, double dy) {
        return input.pointerDrag((float) event.x(), (float) event.y(), event.button(), pointerModifiers(event),
                (float) dx, (float) dy);
    }

    public static boolean keyPressed(Input input, KeyInput event) {
        return input.keyDown(key(event.key()), event.key(), modifiers(event), shortcut(event));
    }

    public static boolean keyReleased(Input input, KeyInput event) {
        return input.keyUp(key(event.key()), event.key(), modifiers(event));
    }

    public static boolean charTyped(Input input, CharInput event) {
        boolean used = false;
        for (int codePoint : event.text().codePoints().toArray()) used |= input.charTyped(codePoint, 0);
        return used;
    }

    public static String clipboard() {
        return Minecraft.getInstance().keyboardHandler.getClipboard();
    }

    public static void setClipboard(String text) {
        Minecraft.getInstance().keyboardHandler.setClipboard(text);
    }

    static Key key(int code) {
        return switch (code) {
            case InputConstants.KEY_TAB -> Key.TAB;
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> Key.ENTER;
            case InputConstants.KEY_SPACE -> Key.SPACE;
            case InputConstants.KEY_ESCAPE -> Key.ESCAPE;
            case InputConstants.KEY_BACKSPACE -> Key.BACKSPACE;
            case InputConstants.KEY_DELETE -> Key.DELETE;
            case InputConstants.KEY_LEFT -> Key.LEFT;
            case InputConstants.KEY_RIGHT -> Key.RIGHT;
            case InputConstants.KEY_UP -> Key.UP;
            case InputConstants.KEY_DOWN -> Key.DOWN;
            case InputConstants.KEY_HOME -> Key.HOME;
            case InputConstants.KEY_END -> Key.END;
            case InputConstants.KEY_PAGEUP -> Key.PAGE_UP;
            case InputConstants.KEY_PAGEDOWN -> Key.PAGE_DOWN;
            default -> Key.OTHER;
        };
    }

    private static int modifiers(KeyInput event) {
        return (event.hasShiftDown() ? Key.SHIFT : 0) | (event.hasControlDown() ? Key.CONTROL : 0)
                | (event.hasAltDown() ? Key.ALT : 0);
    }

    private static int pointerModifiers(MouseInput event) {
        return event.shiftDown() ? Key.SHIFT : 0;
    }

    private static Key.Shortcut shortcut(KeyInput event) {
        if (event.isSelectAll()) return Key.Shortcut.SELECT_ALL;
        if (event.isCopy()) return Key.Shortcut.COPY;
        if (event.isPaste()) return Key.Shortcut.PASTE;
        if (event.isCut()) return Key.Shortcut.CUT;
        if (event.hasControlDown() && !event.hasAltDown()) {
            if (event.key() == InputConstants.KEY_Z) return event.hasShiftDown() ? Key.Shortcut.REDO : Key.Shortcut.UNDO;
            if (event.key() == InputConstants.KEY_Y && !event.hasShiftDown()) return Key.Shortcut.REDO;
        }
        return Key.Shortcut.NONE;
    }
}
