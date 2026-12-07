package dev.lamia.ui.host;

import dev.golem.core.client.ClientTicks;
import dev.golem.core.client.ScrollInput;
import dev.golem.core.client.UseInput;
import dev.golem.core.render.BlockOutlines;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.EventType;
import dev.lamia.ui.engine.Ui;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;

/**
 * The crosshair as the pointer of trees outside screens: the HUD and panels in the world. Each client tick the
 * nearest target under the crosshair gets the pointer and hover. The use key presses the element under it and the
 * wheel scrolls it, but only when that element is clickable or scrollable; otherwise both reach the world as usual.
 */
final class Crosshair {

    /** A tree the crosshair can point into. */
    interface Target {
        Ui ui();

        /** Where the crosshair meets the tree, in its pixels, with the distance to it; null when it misses. */
        Hit hit(Minecraft minecraft);
    }

    record Hit(float x, float y, double distance) {}

    private static final Set<Target> TARGETS = Collections.newSetFromMap(new WeakHashMap<>());
    private static final float AWAY = -1.0E6F;
    private static boolean installed;
    private static Target current;
    private static Hit point;
    private static Target pressing;

    private Crosshair() {}

    static void add(Target target) {
        TARGETS.add(target);
        if (installed) return;
        installed = true;
        ClientTicks.onEndTick(Crosshair::tick);
        UseInput.takeWhile(() -> current != null && clickable(current.ui().input().hovered()), Crosshair::press);
        ScrollInput.takeWhile(() -> current != null && scrollable(current.ui().input().hovered()), Crosshair::scroll);
        // The block behind a world panel is not what the player is looking at.
        BlockOutlines.suppressWhen(() -> current instanceof WorldPanel);
    }

    static void remove(Target target) {
        TARGETS.remove(target);
        if (current == target) current = null;
        if (pressing == target) pressing = null;
    }

    /** The target the crosshair is on, for tests and the harness. */
    static Target current() {
        return current;
    }

    private static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        Target nearest = null;
        Hit nearestHit = null;
        if (minecraft.player != null && minecraft.screen == null) {
            for (Target target : TARGETS.toArray(Target[]::new)) {
                if (!target.ui().isOpen()) continue;
                Hit hit = target.hit(minecraft);
                if (hit != null && (nearestHit == null || hit.distance() < nearestHit.distance())) {
                    nearest = target;
                    nearestHit = hit;
                }
            }
        }
        if (current != null && current != nearest && current.ui().isOpen()) current.ui().input().pointerMove(AWAY, AWAY);
        current = nearest;
        point = nearestHit;
        if (current != null) current.ui().input().pointerMove(point.x(), point.y());
        if (pressing != null && !minecraft.options.keyUse.isDown()) {
            Hit at = pressing == current ? point : new Hit(AWAY, AWAY, 0D);
            pressing.ui().input().pointerUp(at.x(), at.y(), 0, 0);
            pressing = null;
        }
    }

    private static void press() {
        if (current == null || pressing != null) return;
        if (current.ui().input().pointerDown(point.x(), point.y(), 0, 0, false)) pressing = current;
    }

    private static void scroll(double amount) {
        if (current != null) current.ui().input().scroll(point.x(), point.y(), 0F, (float) amount);
    }

    private static boolean clickable(Element element) {
        for (Element e = element; e != null; e = e.parent()) {
            if (!e.isEnabled()) return false;
            if (e.isFocusable() || e.hasListener(EventType.CLICK) || e.hasListener(EventType.POINTER_DOWN)) return true;
        }
        return false;
    }

    private static boolean scrollable(Element element) {
        for (Element e = element; e != null; e = e.parent()) {
            if (e.hasListener(EventType.SCROLL)) return true;
        }
        return false;
    }
}
