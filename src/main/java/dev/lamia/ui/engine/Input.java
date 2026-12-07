package dev.lamia.ui.engine;

import dev.lamia.ui.style.PseudoState;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Turns host input into tree events. It tracks the hovered chain ({@code :hover} on the element under the pointer
 * and its ancestors), the pressed chain ({@code :active}), the element a press began on (it receives the drag and the
 * release, as pointer capture), focus with Tab order, and synthesises clicks.
 *
 * <p>Methods return whether Lamia used the input; the host passes unused input on to vanilla.
 */
public final class Input {

    private final Ui ui;
    private List<Element> hoverChain = List.of();
    private List<Element> activeChain = List.of();
    private Element pressed;
    private int pressedButton = -1;
    private int pressedClicks;
    /** Whether Lamia used the held press; its drag and release then stay with Lamia, otherwise they go to vanilla. */
    private boolean pressUsed;
    /** The pressed element left the tree mid-press; the release still belongs here, not to the host. */
    private boolean pressOrphaned;
    private Element focused;
    private float pointerX = Float.NaN, pointerY = Float.NaN;

    Input(Ui ui) {
        this.ui = ui;
    }

    public float pointerX() {
        return pointerX;
    }

    public float pointerY() {
        return pointerY;
    }

    /** The deepest element under the pointer at the last move, or null. */
    public Element hovered() {
        return hoverChain.isEmpty() ? null : hoverChain.get(0);
    }

    public Element focused() {
        return focused;
    }

    /** The element a held press began on, or null. */
    public Element pressed() {
        return pressed;
    }

    public void pointerMove(float x, float y) {
        pointerX = x;
        pointerY = y;
        List<Element> next = chain(ui.elementAt(x, y));
        if (next.equals(hoverChain)) return;
        List<Element> previous = hoverChain;
        hoverChain = next;
        for (Element left : previous) {
            if (next.contains(left)) continue;
            left.setState(PseudoState.HOVER, false);
            dispatch(left, new PointerEvent(EventType.LEAVE, x, y, -1, 0, 0, 0F, 0F));
        }
        for (int i = next.size() - 1; i >= 0; i--) {
            Element entered = next.get(i);
            if (previous.contains(entered)) continue;
            entered.setState(PseudoState.HOVER, true);
            dispatch(entered, new PointerEvent(EventType.ENTER, x, y, -1, 0, 0, 0F, 0F));
        }
    }

    public boolean pointerDown(float x, float y, int button, int modifiers, boolean doubleClick) {
        pointerMove(x, y);
        ui.pressing(hovered());
        pointerMove(x, y);
        Element target = hovered();
        if (target == null || pressed != null || !target.isEnabled() || target.passesToHost()) return false;
        Element focusable = target;
        while (focusable != null && !focusable.isFocusable()) focusable = focusable.parent();
        // A popup's rows are not focusable; pressing one keeps the focus its owner holds.
        if (focusable != null || !ui.inLayer(target)) setFocus(focusable, false);
        pressOrphaned = false;
        pressed = target;
        pressedButton = button;
        pressedClicks = doubleClick ? 2 : 1;
        releaseActive();
        activeChain = chain(target);
        for (Element element : activeChain) element.setState(PseudoState.ACTIVE, true);
        PointerEvent event = new PointerEvent(EventType.POINTER_DOWN, x, y, button, modifiers, pressedClicks, 0F, 0F);
        dispatch(target, event);
        pressUsed = event.isConsumed() || target != ui.root();
        return pressUsed;
    }

    public boolean pointerDrag(float x, float y, int button, int modifiers, float dx, float dy) {
        pointerMove(x, y);
        if (pressed == null || button != pressedButton) return pressOrphaned && button == pressedButton && pressUsed;
        dispatch(pressed, new PointerEvent(EventType.DRAG, x, y, button, modifiers, pressedClicks, dx, dy));
        return pressUsed;
    }

    /** The click goes to the deepest element containing both where the press began and where it ended. */
    public boolean pointerUp(float x, float y, int button, int modifiers) {
        pointerMove(x, y);
        if (pressed == null && pressOrphaned && button == pressedButton) {
            pressOrphaned = false;
            pressedButton = -1;
            return pressUsed;
        }
        if (pressed == null || button != pressedButton) return false;
        Element began = pressed;
        pressed = null;
        pressedButton = -1;
        releaseActive();
        if (began.ui() != ui) return pressUsed;
        dispatch(began, new PointerEvent(EventType.POINTER_UP, x, y, button, modifiers, pressedClicks, 0F, 0F));
        Element common = commonAncestor(began, hovered());
        if (common != null && common.isEnabled()) {
            dispatch(common, new PointerEvent(EventType.CLICK, x, y, button, modifiers, pressedClicks, 0F, 0F));
        }
        return pressUsed;
    }

    private void releaseActive() {
        for (Element element : activeChain) element.setState(PseudoState.ACTIVE, false);
        activeChain = List.of();
    }

    public boolean scroll(float x, float y, float dx, float dy) {
        pointerMove(x, y);
        Element target = hovered();
        if (target == null || target.passesToHost()) return false;
        ScrollEvent event = new ScrollEvent(x, y, dx, dy);
        dispatch(target, event);
        return event.isConsumed();
    }

    /** Unused Tab moves focus; unused Enter or Space clicks the focused element if it listens for clicks. */
    public boolean keyDown(Key key, int rawCode, int modifiers, Key.Shortcut shortcut) {
        KeyboardEvent event = new KeyboardEvent(EventType.KEY_DOWN, key, rawCode, modifiers, shortcut);
        dispatch(keyTarget(), event);
        if (event.isConsumed()) return true;
        if (key == Key.TAB) {
            moveFocus((modifiers & Key.SHIFT) == 0);
            return true;
        }
        if ((key == Key.ENTER || key == Key.SPACE) && focused != null && focused.hasListener(EventType.CLICK)) {
            dispatch(focused, new PointerEvent(EventType.CLICK, focused.x() + focused.width() / 2F,
                    focused.y() + focused.height() / 2F, 0, modifiers, 0, 0F, 0F));
            return true;
        }
        return false;
    }

    public boolean keyUp(Key key, int rawCode, int modifiers) {
        KeyboardEvent event = new KeyboardEvent(EventType.KEY_UP, key, rawCode, modifiers, Key.Shortcut.NONE);
        dispatch(keyTarget(), event);
        return event.isConsumed();
    }

    public boolean charTyped(int codePoint, int modifiers) {
        CharEvent event = new CharEvent(codePoint, modifiers);
        dispatch(keyTarget(), event);
        return event.isConsumed();
    }

    /** Focuses {@code element}, or clears focus for null; an element that cannot take focus is ignored. */
    public void focus(Element element) {
        if (element == null || element.isFocusable()) setFocus(element, false);
    }

    /** Moves focus to the next (or previous) element in Tab order, wrapping around. */
    public void moveFocus(boolean forward) {
        List<Element> order = focusOrder();
        if (order.isEmpty()) {
            setFocus(null, true);
            return;
        }
        int index = order.indexOf(focused);
        int next = index < 0 ? (forward ? 0 : order.size() - 1)
                : Math.floorMod(index + (forward ? 1 : -1), order.size());
        setFocus(order.get(next), true);
    }

    /** Positive tab indices first in ascending order, then index 0 in tree order, as in HTML. */
    public List<Element> focusOrder() {
        List<Element> out = new ArrayList<>();
        collectFocusable(ui.root(), out);
        out.sort(Comparator.comparingInt(e -> e.tabIndex() == 0 ? Integer.MAX_VALUE : e.tabIndex()));
        return out;
    }

    private void collectFocusable(Element element, List<Element> out) {
        if (!element.isShown()) return;
        if (element.isFocusable() && element.tabIndex() >= 0) out.add(element);
        for (Element child : element.children()) collectFocusable(child, out);
    }

    private void setFocus(Element next, boolean byKeyboard) {
        if (next == focused) return;
        Element previous = focused;
        focused = next;
        if (previous != null) {
            previous.setState(PseudoState.FOCUSED, false);
            dispatch(previous, new FocusEvent(EventType.BLUR, next, byKeyboard));
        }
        if (next != null) {
            next.setState(PseudoState.FOCUSED, true);
            dispatch(next, new FocusEvent(EventType.FOCUS, previous, byKeyboard));
        }
    }

    /** Keys go to the focused element; one disabled or hidden since it took focus loses it first. */
    private Element keyTarget() {
        if (focused != null && !focused.isFocusable()) setFocus(null, false);
        return focused != null ? focused : ui.root();
    }

    /**
     * Called as an element leaves the tree: it gives up hover, press and focus, states included, so a tree reopened
     * later shows none of them. Losing the pressed element ends the press for its whole chain.
     */
    void forget(Element element) {
        if (hoverChain.contains(element)) {
            hoverChain = new ArrayList<>(hoverChain);
            hoverChain.remove(element);
        }
        if (pressed == element) {
            pressed = null;
            pressOrphaned = true;
            releaseActive();
        } else if (activeChain.contains(element)) {
            activeChain = new ArrayList<>(activeChain);
            activeChain.remove(element);
        }
        if (focused == element) focused = null;
        element.setState(PseudoState.HOVER, false);
        element.setState(PseudoState.ACTIVE, false);
        element.setState(PseudoState.FOCUSED, false);
    }

    /** Capture from the root down to the target's parent, then the target, then bubble back up if the type bubbles. */
    static void dispatch(Element target, UiEvent event) {
        List<Element> path = chain(target);
        for (int i = path.size() - 1; i >= 1; i--) {
            Element element = path.get(i);
            event.route(target, element, UiEvent.Phase.CAPTURE);
            element.fire(event, true);
            if (event.isStopped()) return;
        }
        event.route(target, target, UiEvent.Phase.TARGET);
        target.fire(event, true);
        target.fire(event, false);
        if (event.isStopped() || !event.type().bubbles()) return;
        for (int i = 1; i < path.size(); i++) {
            Element element = path.get(i);
            event.route(target, element, UiEvent.Phase.BUBBLE);
            element.fire(event, false);
            if (event.isStopped()) return;
        }
    }

    /** {@code element} and its ancestors, deepest first; empty for null. */
    private static List<Element> chain(Element element) {
        List<Element> out = new ArrayList<>();
        for (Element e = element; e != null; e = e.parent()) out.add(e);
        return out;
    }

    private static Element commonAncestor(Element a, Element b) {
        if (b == null) return null;
        List<Element> ofA = chain(a);
        for (Element e = b; e != null; e = e.parent()) if (ofA.contains(e)) return e;
        return null;
    }
}
