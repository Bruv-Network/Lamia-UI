package dev.lamia.ui.engine;

import dev.lamia.ui.layout.Box;
import dev.lamia.ui.layout.LayoutTree;
import dev.lamia.ui.layout.Measure;
import dev.lamia.ui.paint.Painter;
import dev.lamia.ui.style.AnimationSpec;
import dev.lamia.ui.style.Cascade;
import dev.lamia.ui.style.ComputedStyle;
import dev.lamia.ui.style.Declaration;
import dev.lamia.ui.style.Easing;
import dev.lamia.ui.style.Keyframes;
import dev.lamia.ui.style.Keywords;
import dev.lamia.ui.style.Properties;
import dev.lamia.ui.style.Property;
import dev.lamia.ui.style.PseudoState;
import dev.lamia.ui.style.Selector;
import dev.lamia.ui.style.StyleAnimator;
import dev.lamia.ui.style.Styleable;
import dev.lamia.ui.style.Stylesheet;
import dev.lamia.ui.style.Transform;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * A node of the UI tree. It carries a type name, id, classes and interaction states for selectors, inline style
 * set from Java, and its computed style and box once attached to a {@link Ui}. Subclasses supply content through
 * {@link #measure()} and {@link #paintContent}.
 */
public class Element implements Styleable {

    /** Anti-aliased edges, text shadows and item counts draw a little past a box. */
    private static final float REACH_MARGIN = 2F;
    private static final int DISABLED_BIT = 1 << PseudoState.DISABLED.ordinal();
    private static final int FOCUSED_BIT = 1 << PseudoState.FOCUSED.ordinal();

    private final String type;
    private String id;
    private final Set<String> classes = new LinkedHashSet<>();
    private int stateMask;
    private final Map<Property<?>, Declaration> inline = new LinkedHashMap<>();

    private Element parent;
    private final List<Element> children = new ArrayList<>();
    private final List<Supplier<Subscription>> bindings = new ArrayList<>();
    private final List<Subscription> active = new ArrayList<>();

    private final Map<EventType<?>, List<Consumer<? super UiEvent>>> captureListeners = new LinkedHashMap<>();
    private final Map<EventType<?>, List<Consumer<? super UiEvent>>> bubbleListeners = new LinkedHashMap<>();
    private final Map<Attribute<?>, Object> attributes = new LinkedHashMap<>();
    private boolean focusable;
    private boolean passToHost;
    private int tabIndex;
    private float scrollX, scrollY;

    private Ui ui;
    private LayoutTree.Node node;
    private ComputedStyle style = ComputedStyle.INITIAL;
    /** The cascaded style before animation; {@link #style} is what is shown. */
    private ComputedStyle cascaded;
    private StyleAnimator animator;
    private List<Cascade.Match> matches = List.of();
    private boolean styleDirty = true;
    private boolean subtreeStyleDirty = true;
    private boolean animationDirty;
    private boolean queuedAnimating;
    /** A fresh layout node has taffy's defaults until it is given this element's style. */
    private boolean nodeStyled;
    private Box box = Box.EMPTY;
    private int x, y;
    /** Where the parent last placed this element, so a placement pass skips subtrees nothing moved. */
    private int parentX = Integer.MIN_VALUE, parentY;
    /** A scroll offset or a new element at or below this one, which the layout alone would not show. */
    private boolean placeAgain;
    /** Where this subtree draws (x0, y0, x1, y1) in parent space (after this element's transform). */
    private boolean reachValid;
    private float reachX0, reachY0, reachX1, reachY1;
    /** Children by z-index; null until computed again. Points to {@link #children} when already in order. */
    private List<Element> paintOrder;

    public Element(String type) {
        this.type = type;
    }

    public Element() {
        this("box");
    }

    /** This element as the type the caller assigns it to; unchecked, so a wrong type fails at run time. */
    @SuppressWarnings("unchecked")
    protected final <S extends Element> S self() {
        return (S) this;
    }

    @Override
    public String styleType() {
        return type;
    }

    @Override
    public String styleId() {
        return id;
    }

    @Override
    public boolean hasStyleClass(String name) {
        return classes.contains(name);
    }

    @Override
    public boolean hasState(PseudoState state) {
        return (stateMask & (1 << state.ordinal())) != 0;
    }

    @Override
    public Iterable<String> styleClasses() {
        return classes;
    }

    @Override
    public int stateMask() {
        return stateMask;
    }

    @Override
    public Styleable styleParent() {
        return parent;
    }

    public String id() {
        return id;
    }

    public <S extends Element> S id(String id) {
        this.id = id;
        markStyleDirty();
        return self();
    }

    public Set<String> classes() {
        return Collections.unmodifiableSet(classes);
    }

    public <S extends Element> S addClass(String... names) {
        if (Collections.addAll(classes, names)) markStyleDirty();
        return self();
    }

    public <S extends Element> S removeClass(String name) {
        if (classes.remove(name)) markStyleDirty();
        return self();
    }

    public <S extends Element> S toggleClass(String name, boolean on) {
        return on ? addClass(name) : removeClass(name);
    }

    public <S extends Element> S setState(PseudoState state, boolean on) {
        int bit = 1 << state.ordinal();
        int next = on ? (stateMask | bit) : (stateMask & ~bit);
        if (next != stateMask) {
            stateMask = next;
            Cascade cascade = ui == null ? null : ui.cascade();
            if (cascade == null || cascade.affectsDescendants(this, state)) markStyleDirty();
            else markSelfStyleDirty();
        }
        return self();
    }

    /** Inline declarations in stylesheet syntax, such as {@code "width: 40; color: #fff"}. */
    public <S extends Element> S style(String declarations) {
        for (Declaration declaration : Stylesheet.parseInline(declarations)) inline.put(declaration.property(), declaration);
        markSelfStyleDirty();
        return self();
    }

    /** Sets one inline value; setting the value already there does nothing. */
    public <S extends Element, T> S style(Property<T> property, T value) {
        Declaration previous = inline.get(property);
        if (previous != null && !previous.important() && previous.value().equals(value)) return self();
        inline.put(property, Declaration.of(property, value));
        markSelfStyleDirty();
        return self();
    }

    /** The inline value set for {@code property}, or null. */
    @SuppressWarnings("unchecked")
    public <T> T inlineValue(Property<T> property) {
        Declaration declaration = inline.get(property);
        return declaration == null ? null : (T) declaration.value();
    }

    public <S extends Element> S clearStyle(Property<?> property) {
        if (inline.remove(property) != null) markSelfStyleDirty();
        return self();
    }

    public <S extends Element> S add(Element... added) {
        for (Element child : added) insert(children.size(), child);
        return self();
    }

    /** Moves {@code child} here at {@code index}, counted in this list as it was before the call. */
    public <S extends Element> S insert(int index, Element child) {
        for (Element ancestor = this; ancestor != null; ancestor = ancestor.parent) {
            if (ancestor == child) throw new IllegalArgumentException(child + " would contain itself");
        }
        paintOrder = null;
        invalidateReach();
        if (child.parent == this) {
            int old = children.indexOf(child);
            children.remove(old);
            children.add(old < index ? index - 1 : index, child);
            if (ui != null) syncLayoutChildren();
            return self();
        }
        if (child.parent == null && child.ui != null) throw new IllegalArgumentException(child + " is the root of a UI");
        if (child.parent != null) child.parent.remove(child);
        child.parent = this;
        children.add(index, child);
        if (ui != null) {
            child.attach(ui);
            syncLayoutChildren();
        }
        return self();
    }

    public <S extends Element> S remove(Element child) {
        if (!children.remove(child)) return self();
        paintOrder = null;
        invalidateReach();
        if (ui != null) {
            child.detach();
            syncLayoutChildren();
        }
        child.parent = null;
        return self();
    }

    public <S extends Element> S clear() {
        for (Element child : List.copyOf(children)) remove(child);
        return self();
    }

    public List<Element> children() {
        return Collections.unmodifiableList(children);
    }

    public Element parent() {
        return parent;
    }

    /** Runs {@code configure} on this element; handy inside builder expressions. */
    public <S extends Element> S with(Consumer<Element> configure) {
        configure.accept(this);
        return self();
    }

    /** Calls {@code apply} with the value now and on every change while this element is in a live UI. */
    public <S extends Element, T> S bind(Observable<T> value, Consumer<? super T> apply) {
        Supplier<Subscription> binding = () -> value.subscribe(apply);
        bindings.add(binding);
        if (ui != null) active.add(binding.get());
        return self();
    }

    /** Listens in the bubble phase (and at the target). */
    @SuppressWarnings("unchecked")
    public <S extends Element, E extends UiEvent> S on(EventType<E> type, Consumer<? super E> listener) {
        bubbleListeners.computeIfAbsent(type, t -> new ArrayList<>()).add(e -> listener.accept((E) e));
        return self();
    }

    /** Listens in the capture phase, before descendants see the event. */
    @SuppressWarnings("unchecked")
    public <S extends Element, E extends UiEvent> S onCapture(EventType<E> type, Consumer<? super E> listener) {
        captureListeners.computeIfAbsent(type, t -> new ArrayList<>()).add(e -> listener.accept((E) e));
        return self();
    }

    /** Runs {@code action} on a primary-button click, or Enter/Space while focused. */
    public <S extends Element> S onClick(Runnable action) {
        return on(EventType.CLICK, (PointerEvent e) -> {
            if (e.button() != 0) return;
            action.run();
            e.consume();
        });
    }

    public boolean hasListener(EventType<?> type) {
        return bubbleListeners.containsKey(type) || captureListeners.containsKey(type);
    }

    void fire(UiEvent event, boolean capture) {
        List<Consumer<? super UiEvent>> listeners = (capture ? captureListeners : bubbleListeners).get(event.type());
        if (listeners == null) return;
        for (Consumer<? super UiEvent> listener : List.copyOf(listeners)) listener.accept(event);
    }

    /**
     * Leaves presses and wheel turns on this element to the host, such as a container slot that vanilla clicks.
     * The element still takes {@code :hover}.
     */
    public <S extends Element> S passToHost(boolean passToHost) {
        this.passToHost = passToHost;
        return self();
    }

    public boolean passesToHost() {
        return passToHost;
    }

    /** Whether a click or Tab can focus this element; disabled or hidden elements never can. */
    public <S extends Element> S focusable(boolean focusable) {
        this.focusable = focusable;
        return self();
    }

    public boolean isFocusable() {
        return focusable && isEnabled() && ui != null && isShown();
    }

    /** Tab order: positive values first in ascending order, then 0 in tree order; negative leaves the Tab cycle. */
    public <S extends Element> S tabIndex(int tabIndex) {
        this.tabIndex = tabIndex;
        return self();
    }

    public int tabIndex() {
        return tabIndex;
    }

    public <S extends Element> S disabled(boolean disabled) {
        return setState(PseudoState.DISABLED, disabled);
    }

    /** False when this element or an ancestor is disabled. */
    public boolean isEnabled() {
        for (Element e = this; e != null; e = e.parent) if ((e.stateMask & DISABLED_BIT) != 0) return false;
        return true;
    }

    /** False when this element or an ancestor is hidden by display, visibility or zero opacity. */
    public boolean isShown() {
        for (Element e = this; e != null; e = e.parent) if (!e.visible()) return false;
        return true;
    }

    public boolean isFocused() {
        return (stateMask & FOCUSED_BIT) != 0;
    }

    /** Gives this element focus if it can take it. */
    public <S extends Element> S focus() {
        if (ui != null) ui.input().focus(this);
        return self();
    }

    @SuppressWarnings("unchecked")
    public <T> T attribute(Attribute<T> key) {
        return (T) attributes.get(key);
    }

    /** Attaches host data such as a tooltip; null removes it. */
    public <S extends Element, T> S attribute(Attribute<T> key, T value) {
        if (value == null) attributes.remove(key);
        else attributes.put(key, value);
        return self();
    }

    public float scrollX() {
        return scrollX;
    }

    public float scrollY() {
        return scrollY;
    }

    /** Shifts the children by the offset, as a scroll container does; no new layout pass is needed. */
    protected void setScroll(float x, float y) {
        if (x == scrollX && y == scrollY) return;
        scrollX = x;
        scrollY = y;
        requestPlacement();
    }

    /** Marks the path from here to the root for the next placement pass. */
    private void requestPlacement() {
        for (Element e = this; e != null && !e.placeAgain; e = e.parent) e.placeAgain = true;
        if (ui != null) ui.markPlacementDirty();
    }

    /**
     * Plays keyframes on this element at the animation level of the cascade: above every declaration but
     * {@code !important} ones. It starts at the next frame, or on attach. {@code onEnd} runs once the last iteration
     * ends, after that frame's style pass.
     */
    public StyleAnimator.Playing animate(Keyframes keyframes, AnimationSpec spec, Runnable onEnd) {
        if (animator == null) animator = new StyleAnimator();
        StyleAnimator.Playing playing = animator.play(keyframes, spec, Double.NaN, onEnd, this::markAnimationDirty);
        markAnimationDirty();
        return playing;
    }

    public StyleAnimator.Playing animate(Keyframes keyframes, AnimationSpec spec) {
        return animate(keyframes, spec, null);
    }

    /** Eases {@code property} from what is shown to {@code value}, then keeps {@code value} as an inline style. */
    public <T> StyleAnimator.Playing animateTo(Property<T> property, T value, float seconds, Easing easing) {
        Keyframes keyframes = Keyframes.of("to-" + property.name()).at(1F, property, value);
        AnimationSpec spec = AnimationSpec.of(keyframes.name(), seconds).easing(easing).fill(AnimationSpec.Fill.FORWARDS);
        StyleAnimator.Playing[] self = new StyleAnimator.Playing[1];
        self[0] = animate(keyframes, spec, () -> {
            style(property, value);
            self[0].cancel();
        });
        return self[0];
    }

    /** The first element in this subtree, this one included, that matches {@code selector}; null if none. */
    public Element find(String selector) {
        List<Element> all = findAll(selector);
        return all.isEmpty() ? null : all.get(0);
    }

    public List<Element> findAll(String selector) {
        List<Selector> selectors = Selector.parseList(selector);
        List<Element> out = new ArrayList<>();
        collect(selectors, out);
        return out;
    }

    private void collect(List<Selector> selectors, List<Element> out) {
        for (Selector selector : selectors) {
            if (selector.matches(this)) {
                out.add(this);
                break;
            }
        }
        for (Element child : children) child.collect(selectors, out);
    }

    public ComputedStyle computedStyle() {
        return style;
    }

    /** Rules that matched at the last style pass, in stylesheet order. */
    public List<Cascade.Match> matchedRules() {
        return matches;
    }

    public Box box() {
        return box;
    }

    /** Border box in absolute GUI pixels, valid after {@link Ui#update()}. */
    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int width() {
        return Math.round(box.width());
    }

    public int height() {
        return Math.round(box.height());
    }

    public Ui ui() {
        return ui;
    }

    /** Intrinsic size for a leaf with content, or null to size from children and style alone. */
    protected Measure measure() {
        return null;
    }

    /** The content changed size; the next update measures again. */
    protected final void invalidateMeasure() {
        if (node == null) return;
        node.markDirty();
        ui.markLayoutDirty();
    }

    /** Draws this element's own content inside its content box, after the background and before children. */
    protected void paintContent(Painter painter, int x, int y, int width, int height) {}

    /** Where {@link #paintContent} draws past the box (x0, y0, x1, y1), given the content box; null for nowhere. */
    protected float[] contentReach(int x, int y, int width, int height) {
        return null;
    }

    /** Expands this element's pre-transform reach for content drawn past its box. */
    protected void expandContentReach(int x, int y, int width, int height) {
        float[] content = contentReach(x, y, width, height);
        if (content != null) growReach(content[0], content[1], content[2], content[3]);
    }

    protected final void growReach(float x0, float y0, float x1, float y1) {
        if (x0 < reachX0) reachX0 = x0;
        if (y0 < reachY0) reachY0 = y0;
        if (x1 > reachX1) reachX1 = x1;
        if (y1 > reachY1) reachY1 = y1;
    }

    /** What this element paints changed extent without a style or layout change, such as new text of the same size. */
    protected final void invalidateReach() {
        reachValid = false;
        invalidateParentReach();
    }

    /** Recomputes a leaf's reach and skips invalidating ancestors when the new reach still stays within the parent's. */
    protected final void refreshLeafReach() {
        if (children.isEmpty() && visible() && parent != null && parent.reachValid
                && (parent.clipsChildren() || parent.style.get(Properties.TRANSFORM).isIdentity())) {
            reachValid = false;
            ensureReach();
            if (parent.clipsChildren() || (reachX0 >= parent.reachX0 && reachY0 >= parent.reachY0
                    && reachX1 <= parent.reachX1 && reachY1 <= parent.reachY1)) {
                return;
            }
            invalidateParentReach();
            return;
        }
        invalidateReach();
    }

    private void invalidateParentReach() {
        for (Element element = parent; element != null && element.reachValid; element = element.parent) {
            if (element.clipsChildren()) break;
            element.reachValid = false;
        }
    }

    /** Whether {@link #onPlaced} needs to run for this instance; built-in leaves that leave it empty return false. */
    protected boolean observesPlacement() {
        return getClass() != Element.class;
    }

    /** Resource packs reloaded: language, fonts and textures may differ. Content caches are dropped here. */
    protected void onResourcesReloaded() {}

    void resourcesReloaded() {
        onResourcesReloaded();
        if (node != null) node.markDirty();
        for (Element child : children) child.resourcesReloaded();
    }

    /**
     * Runs after a placement pass that placed this element: it moved, changed size, scrolled, was attached, or has
     * such an element below it. Parents run before children, once boxes and positions are final. A scroll container
     * clamps its offset here; a virtual list binds its visible rows. Changes made here to this element's subtree
     * settle within the same {@link Ui#update()}, which runs up to three passes.
     */
    protected void onPlaced() {}

    protected void onAttach() {}

    protected void onDetach() {}

    void attach(Ui ui) {
        if (this.ui != null) throw new IllegalStateException(this + " is already in a UI");
        this.ui = ui;
        node = ui.layout().create();
        nodeStyled = false;
        parentX = Integer.MIN_VALUE;
        requestPlacement();
        node.setMeasure(measure());
        for (Element child : children) child.attach(ui);
        syncLayoutChildren();
        for (Supplier<Subscription> binding : bindings) active.add(binding.get());
        styleDirty = true;
        subtreeStyleDirty = true;
        markAncestorStyleDirty();
        ui.markLayoutDirty();
        onAttach();
    }

    void detach() {
        onDetach();
        if (animator != null) animator.clear();
        queuedAnimating = false;
        cascaded = null;
        ui.input().forget(this);
        for (Subscription subscription : active) subscription.close();
        active.clear();
        for (Element child : children) child.detach();
        node.remove();
        node = null;
        ui = null;
    }

    LayoutTree.Node node() {
        return node;
    }

    private void syncLayoutChildren() {
        List<LayoutTree.Node> nodes = new ArrayList<>(children.size());
        for (Element child : children) nodes.add(child.node);
        node.setChildren(nodes);
        ui.markLayoutDirty();
    }

    private void markAncestorStyleDirty() {
        for (Element e = parent; e != null && !e.subtreeStyleDirty; e = e.parent) e.subtreeStyleDirty = true;
        if (ui != null) ui.markStyleDirty();
    }

    private void markSelfStyleDirty() {
        markAncestorStyleDirty();
        styleDirty = true;
        subtreeStyleDirty = true;
    }

    /** Selectors can depend on ancestors and inherited values flow down, so the whole subtree restyles. */
    public final void markStyleDirty() {
        markAncestorStyleDirty();
        if (styleDirty) return;
        styleDirty = true;
        subtreeStyleDirty = true;
        for (int i = 0, n = children.size(); i < n; i++) children.get(i).markSubtreeDirty();
    }

    boolean markQueuedAnimating() {
        if (queuedAnimating) return false;
        queuedAnimating = true;
        return true;
    }

    void clearQueuedAnimating() {
        queuedAnimating = false;
    }

    private void markSubtreeDirty() {
        if (styleDirty) return;
        styleDirty = true;
        subtreeStyleDirty = true;
        for (int i = 0, n = children.size(); i < n; i++) children.get(i).markSubtreeDirty();
    }

    void markAnimationDirty() {
        animationDirty = true;
        markAncestorStyleDirty();
    }

    void restyle(Cascade cascade, ComputedStyle parentStyle, boolean force) {
        boolean recascade = styleDirty || force;
        if (!recascade && !animationDirty && !subtreeStyleDirty) return;
        subtreeStyleDirty = false;
        if (recascade || animationDirty) {
            ComputedStyle previousCascade = cascaded;
            if (recascade) {
                List<Cascade.Match> found = ui.inspecting() ? new ArrayList<>() : null;
                cascaded = cascade.compute(this, inline.isEmpty() ? List.of() : inline.values(), List.of(), parentStyle, found);
                matches = found == null ? List.of() : List.copyOf(found);
            }
            ComputedStyle next = animated(previousCascade, cascade);
            ComputedStyle.Change change = next.changeFrom(style);
            boolean reachChanged = change == ComputedStyle.Change.LAYOUT || next.reachDiffers(style);
            if (parent != null && !next.get(Properties.Z_INDEX).equals(style.get(Properties.Z_INDEX))) parent.paintOrder = null;
            if (change == ComputedStyle.Change.LAYOUT || !nodeStyled) {
                node.setStyle(next);
                nodeStyled = true;
                ui.markLayoutDirty();
            }
            boolean inheritedChanged = next.inheritedDiffers(style);
            style = next;
            styleDirty = false;
            animationDirty = false;
            if (reachChanged) {
                if (change == ComputedStyle.Change.LAYOUT) invalidateReach();
                else refreshLeafReach();
            }
            boolean childForce = force || inheritedChanged;
            for (int i = 0, n = children.size(); i < n; i++) children.get(i).restyle(cascade, style, childForce);
            return;
        }
        for (int i = 0, n = children.size(); i < n; i++) children.get(i).restyle(cascade, style, false);
    }

    /** Lays running transitions and animations over the cascaded style and keeps the UI ticking while they run. */
    private ComputedStyle animated(ComputedStyle previousCascade, Cascade cascade) {
        if (animator == null) {
            boolean wanted = !cascaded.get(Properties.ANIMATION).isEmpty() || !cascaded.get(Properties.TRANSITION).isEmpty();
            if (!wanted) return cascaded;
            animator = new StyleAnimator();
        }
        List<StyleAnimator.Ended> ended = ui.endedScratch();
        double now = ui.now();
        ComputedStyle shown = animator.apply(previousCascade, cascaded, previousCascade == null ? null : style, now,
                cascade, parent != null, ended);
        if (animator.isRunning(now)) ui.keepAnimating(this);
        for (int i = 0, n = ended.size(); i < n; i++) ui.ended(this, ended.get(i));
        return shown;
    }

    /** Places this subtree under a parent at {@code (parentX, parentY)}, unless nothing in it moved. */
    void place(int parentX, int parentY) {
        boolean layoutMoved = node.moved();
        if (parentX == this.parentX && parentY == this.parentY && !placeAgain && !layoutMoved) return;
        if (layoutMoved || this.parentX == Integer.MIN_VALUE) {
            this.parentX = parentX;
            this.parentY = parentY;
            placeAgain = false;
            reachValid = false;
            box = node.box();
            x = parentX + Math.round(box.x());
            y = parentY + Math.round(box.y());
            if (observesPlacement()) ui.placed(this);
            int childX = x - Math.round(scrollX), childY = y - Math.round(scrollY);
            for (int i = 0, n = children.size(); i < n; i++) children.get(i).place(childX, childY);
            node.placed();
            return;
        }
        int dx = parentX - this.parentX, dy = parentY - this.parentY;
        if (!placeAgain) {
            shiftSubtree(dx, dy);
            return;
        }
        this.parentX = parentX;
        this.parentY = parentY;
        placeAgain = false;
        x += dx;
        y += dy;
        if (!clipsChildren()) {
            invalidateReach();
        } else if (reachValid && (dx != 0 || dy != 0)) {
            reachX0 += dx;
            reachY0 += dy;
            reachX1 += dx;
            reachY1 += dy;
        }
        if (observesPlacement()) ui.placed(this);
        int childX = x - Math.round(scrollX), childY = y - Math.round(scrollY);
        for (int i = 0, n = children.size(); i < n; i++) children.get(i).place(childX, childY);
    }

    /** Translates a settled subtree whose own layout and scroll offsets did not change. */
    private void shiftSubtree(int dx, int dy) {
        parentX += dx;
        parentY += dy;
        x += dx;
        y += dy;
        if (reachValid) {
            reachX0 += dx;
            reachY0 += dy;
            reachX1 += dx;
            reachY1 += dy;
        }
        if (observesPlacement()) ui.placed(this);
        for (int i = 0, n = children.size(); i < n; i++) children.get(i).shiftSubtree(dx, dy);
    }

    /** Children in paint order: ascending z-index, tree order among equals. */
    protected final List<Element> paintOrder() {
        List<Element> order = paintOrderRaw();
        return order == children ? Collections.unmodifiableList(children) : order;
    }

    private List<Element> paintOrderRaw() {
        if (paintOrder == null) {
            int n = children.size();
            boolean ordered = true;
            if (n > 1) {
                int prev = children.get(0).style.get(Properties.Z_INDEX);
                for (int i = 1; i < n; i++) {
                    int z = children.get(i).style.get(Properties.Z_INDEX);
                    if (z < prev) {
                        ordered = false;
                        break;
                    }
                    prev = z;
                }
            }
            if (ordered) {
                paintOrder = children;
            } else {
                List<Element> order = new ArrayList<>(children);
                order.sort(Comparator.comparingInt(e -> e.style.get(Properties.Z_INDEX)));
                paintOrder = Collections.unmodifiableList(order);
            }
        }
        return paintOrder;
    }

    /** Paints this subtree; a subclass draws through {@link #paintContent}, which culling knows about. */
    public final void paint(Painter painter) {
        paint(painter, false, 0F, 0F, 0F, 0F);
    }

    /** Paints unless this reaches nothing of the visible rectangle in parent space. */
    void paint(Painter painter, boolean hasClip, float vx0, float vy0, float vx1, float vy1) {
        if (!visible()) return;
        Transform transform = style.get(Properties.TRANSFORM);
        if (hasClip) {
            ensureReach();
            if (reachX0 >= vx1 || vx0 >= reachX1 || reachY0 >= vy1 || vy0 >= reachY1) return;
        }
        boolean innerClip = hasClip && transform.isIdentity();
        float ix0 = vx0, iy0 = vy0, ix1 = vx1, iy1 = vy1;
        float opacity = style.get(Properties.OPACITY);
        int w = width(), h = height();
        if (!transform.isIdentity()) {
            painter.pushTransform(transform.translateX(), transform.translateY(), transform.scale(),
                    (float) Math.toRadians(transform.rotation()), x + w / 2F, y + h / 2F);
        }
        if (opacity < 1F) painter.pushOpacity(opacity);
        style.get(Properties.BACKGROUND).paint(painter, x, y, w, h);
        paintContent(painter, x + Math.round(box.contentLeft()), y + Math.round(box.contentTop()),
                Math.round(box.innerWidth()), Math.round(box.innerHeight()));
        boolean clip = clipsChildren();
        if (clip) {
            float[] border = box.border();
            int rx0 = x + Math.round(border[3]);
            int ry0 = y + Math.round(border[0]);
            int rx1 = x + w - Math.round(border[1]);
            int ry1 = y + h - Math.round(border[2]);
            painter.pushClip(rx0, ry0, rx1, ry1);
            if (innerClip) {
                ix0 = Math.max(ix0, rx0);
                iy0 = Math.max(iy0, ry0);
                ix1 = Math.min(ix1, rx1);
                iy1 = Math.min(iy1, ry1);
            } else {
                innerClip = true;
                ix0 = rx0;
                iy0 = ry0;
                ix1 = rx1;
                iy1 = ry1;
            }
        }
        List<Element> order = paintOrderRaw();
        for (int i = 0, n = order.size(); i < n; i++) order.get(i).paint(painter, innerClip, ix0, iy0, ix1, iy1);
        if (clip) painter.popClip();
        if (opacity < 1F) painter.popOpacity();
        if (!transform.isIdentity()) painter.popTransform();
    }

    /** Computes parent-space bounds of this subtree, with its own transform applied. */
    private void ensureReach() {
        if (reachValid) return;
        int w = width(), h = height();
        reachX0 = x - REACH_MARGIN;
        reachY0 = y - REACH_MARGIN;
        reachX1 = x + w + REACH_MARGIN;
        reachY1 = y + h + REACH_MARGIN;
        expandContentReach(x + Math.round(box.contentLeft()), y + Math.round(box.contentTop()),
                Math.round(box.innerWidth()), Math.round(box.innerHeight()));
        if (!clipsChildren()) {
            for (int i = 0, n = children.size(); i < n; i++) {
                Element child = children.get(i);
                if (!child.visible()) continue;
                child.ensureReach();
                if (child.reachX0 < reachX0) reachX0 = child.reachX0;
                if (child.reachY0 < reachY0) reachY0 = child.reachY0;
                if (child.reachX1 > reachX1) reachX1 = child.reachX1;
                if (child.reachY1 > reachY1) reachY1 = child.reachY1;
            }
        }
        Transform transform = style.get(Properties.TRANSFORM);
        if (!transform.isIdentity()) {
            float r0 = reachX0, r1 = reachY0, r2 = reachX1, r3 = reachY1;
            float cx = x + w / 2F, cy = y + h / 2F;
            double angle = Math.toRadians(transform.rotation());
            float scale = transform.scale();
            float cos = (float) Math.cos(angle) * scale, sin = (float) Math.sin(angle) * scale;
            float tx = cx + transform.translateX(), ty = cy + transform.translateY();
            float dx0 = r0 - cx, dx1 = r2 - cx, dy0 = r1 - cy, dy1 = r3 - cy;
            float ax = tx + dx0 * cos - dy0 * sin, ay = ty + dx0 * sin + dy0 * cos;
            float bx = tx + dx1 * cos - dy0 * sin, by = ty + dx1 * sin + dy0 * cos;
            float px = tx + dx0 * cos - dy1 * sin, py = ty + dx0 * sin + dy1 * cos;
            float qx = tx + dx1 * cos - dy1 * sin, qy = ty + dx1 * sin + dy1 * cos;
            reachX0 = Math.min(Math.min(ax, bx), Math.min(px, qx));
            reachY0 = Math.min(Math.min(ay, by), Math.min(py, qy));
            reachX1 = Math.max(Math.max(ax, bx), Math.max(px, qx));
            reachY1 = Math.max(Math.max(ay, by), Math.max(py, qy));
        }
        reachValid = true;
    }

    /** From style alone; a subclass that hides on other grounds calls {@link #invalidateReach} when they change. */
    protected boolean visible() {
        return style.get(Properties.DISPLAY) != Keywords.Display.NONE
                && style.get(Properties.VISIBILITY) == Keywords.Visibility.VISIBLE
                && style.get(Properties.OPACITY) > 0F;
    }

    private boolean clipsChildren() {
        return style.get(Properties.OVERFLOW) == Keywords.Overflow.HIDDEN;
    }

    /** The topmost visible element under the point in this subtree, or null. Transforms are inverted. */
    public Element elementAt(float px, float py) {
        if (!visible()) return null;
        ensureReach();
        if (px < reachX0 || py < reachY0 || px >= reachX1 || py >= reachY1) return null;
        Transform transform = style.get(Properties.TRANSFORM);
        int w = width(), h = height();
        if (!transform.isIdentity()) {
            float cx = x + w / 2F, cy = y + h / 2F;
            float dx = px - transform.translateX() - cx, dy = py - transform.translateY() - cy;
            double angle = -Math.toRadians(transform.rotation());
            float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
            px = cx + (dx * cos - dy * sin) / transform.scale();
            py = cy + (dx * sin + dy * cos) / transform.scale();
        }
        boolean inside = px >= x && py >= y && px < x + w && py < y + h;
        boolean childrenReachable = true;
        if (clipsChildren()) {
            float[] border = box.border();
            int rx0 = x + Math.round(border[3]);
            int ry0 = y + Math.round(border[0]);
            int rx1 = x + w - Math.round(border[1]);
            int ry1 = y + h - Math.round(border[2]);
            childrenReachable = px >= rx0 && py >= ry0 && px < rx1 && py < ry1;
        }
        if (childrenReachable) {
            List<Element> order = paintOrderRaw();
            for (int i = order.size() - 1; i >= 0; i--) {
                Element hit = order.get(i).elementAt(px, py);
                if (hit != null) return hit;
            }
        }
        return inside ? this : null;
    }

    @Override
    public String toString() {
        StringBuilder out = new StringBuilder(type);
        if (id != null) out.append('#').append(id);
        for (String name : classes) out.append('.').append(name);
        for (PseudoState state : PseudoState.values()) if (hasState(state)) out.append(':').append(state.cssName());
        return out.toString();
    }
}
