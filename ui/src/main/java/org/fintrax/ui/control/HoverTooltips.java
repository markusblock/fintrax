package org.fintrax.ui.control;

import javafx.event.EventTarget;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Control;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import javafx.stage.Window;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Closes hover tooltips once the pointer moves at least 5 pixels on either
 * axis, even while the pointer is inside the tooltip popup.
 */
public final class HoverTooltips {
    private static final double MOVE_THRESHOLD_PX = 5;
    private static final String SCENE_FILTER_KEY = HoverTooltips.class.getName() + ".sceneFilter";
    private static final String POINTER_KEY = HoverTooltips.class.getName() + ".pointer";
    private static final String OWNER_TRACKED_KEY = HoverTooltips.class.getName() + ".ownerTracked";
    private static final String INSTALLED_TOOLTIP_KEY = "javafx.scene.control.Tooltip";

    private static final Map<Tooltip, Boolean> TRACKED = new WeakHashMap<>();
    private static final Map<Tooltip, Point2D> ANCHORS = new WeakHashMap<>();
    private static final Set<Tooltip> SHOWING = Collections.newSetFromMap(new WeakHashMap<>());

    private HoverTooltips() {}

    /** Creates a hover tooltip that closes when the pointer moves. */
    public static Tooltip create(String text) {
        Tooltip tooltip = new Tooltip(text);
        track(tooltip);
        return tooltip;
    }

    /** Associates an owner node with a tooltip and installs pointer tracking for its scene. */
    public static void attach(Node owner, Tooltip tooltip) {
        if (owner != null && owner.getProperties().putIfAbsent(OWNER_TRACKED_KEY, Boolean.TRUE) == null) {
            Scene scene = owner.getScene();
            if (scene != null) install(scene);
            owner.sceneProperty().addListener((observable, oldScene, newScene) -> install(newScene));
        }
        if (tooltip != null) track(tooltip);
    }

    /** Installs pointer tracking on the scene; safe to call repeatedly. */
    public static void install(Scene scene) {
        if (scene == null || scene.getProperties().containsKey(SCENE_FILTER_KEY)) return;
        scene.getProperties().put(SCENE_FILTER_KEY, Boolean.TRUE);
        scene.addEventFilter(MouseEvent.MOUSE_MOVED, event -> handleMouseEvent(scene, event));
        scene.addEventFilter(MouseEvent.MOUSE_DRAGGED, event -> handleMouseEvent(scene, event));
        scene.addEventFilter(MouseEvent.MOUSE_ENTERED, event -> handleMouseEvent(scene, event));
        scene.addEventFilter(MouseEvent.MOUSE_ENTERED_TARGET, event -> handleMouseEvent(scene, event));
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> handleMouseEvent(scene, event));
    }

    /** Tracks every tooltip currently attached anywhere below a node. */
    public static void attachAll(Node root) {
        if (root == null) return;
        if (root instanceof Control control) {
            Tooltip tooltip = control.getTooltip();
            if (tooltip != null) attach(control, tooltip);
        }
        Object installed = root.getProperties().get(INSTALLED_TOOLTIP_KEY);
        if (installed instanceof Tooltip tooltip) attach(root, tooltip);
        if (root instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                attachAll(child);
            }
        }
    }

    private static void track(Tooltip tooltip) {
        if (TRACKED.put(tooltip, Boolean.TRUE) != null) return;
        tooltip.showingProperty().addListener((observable, wasShowing, isShowing) ->
                handleShowing(tooltip, isShowing));
    }

    private static void handleShowing(Tooltip tooltip, boolean showing) {
        if (!showing) {
            SHOWING.remove(tooltip);
            ANCHORS.remove(tooltip);
            return;
        }
        Point2D pointer = pointerAt(ownerScene(tooltip));
        if (pointer == null) {
            ANCHORS.remove(tooltip);
        } else {
            ANCHORS.put(tooltip, pointer);
        }
        for (Tooltip other : new ArrayList<>(SHOWING)) {
            if (other != tooltip && other.isShowing()) {
                other.hide();
            }
        }
        SHOWING.add(tooltip);
        install(tooltip.getScene());
    }

    private static Scene ownerScene(Tooltip tooltip) {
        Window owner = tooltip.getOwnerWindow();
        return owner == null ? null : owner.getScene();
    }

    private static Point2D pointerAt(Scene scene) {
        if (scene == null) return null;
        Object pointer = scene.getProperties().get(POINTER_KEY);
        return pointer instanceof Point2D point ? point : null;
    }

    private static void handleMouseEvent(Scene scene, MouseEvent event) {
        Point2D pointer = new Point2D(event.getScreenX(), event.getScreenY());
        scene.getProperties().put(POINTER_KEY, pointer);
        trackHoveredTooltip(event.getTarget());
        if (event.getEventType() == MouseEvent.MOUSE_MOVED
                || event.getEventType() == MouseEvent.MOUSE_DRAGGED) {
            closeMovedTooltips(pointer);
        }
    }

    private static void trackHoveredTooltip(EventTarget target) {
        if (!(target instanceof Node node)) return;
        for (Node current = node; current != null; current = current.getParent()) {
            if (current instanceof Control control) {
                Tooltip tooltip = control.getTooltip();
                if (tooltip != null) track(tooltip);
            }
            Object installed = current.getProperties().get(INSTALLED_TOOLTIP_KEY);
            if (installed instanceof Tooltip tooltip) track(tooltip);
        }
    }

    private static void closeMovedTooltips(Point2D pointer) {
        if (SHOWING.isEmpty()) return;
        List<Tooltip> showing = new ArrayList<>(SHOWING);
        boolean shouldCloseAll = false;
        for (Tooltip tooltip : showing) {
            if (!tooltip.isShowing()) {
                SHOWING.remove(tooltip);
                ANCHORS.remove(tooltip);
            } else if (movedFromAnchor(tooltip, pointer)) {
                shouldCloseAll = true;
                break;
            }
        }
        if (!shouldCloseAll) return;
        for (Tooltip tooltip : showing) {
            if (tooltip.isShowing()) {
                tooltip.hide();
            }
        }
    }

    private static boolean movedFromAnchor(Tooltip tooltip, Point2D pointer) {
        Point2D anchor = ANCHORS.get(tooltip);
        return anchor == null
                || Math.abs(pointer.getX() - anchor.getX()) >= MOVE_THRESHOLD_PX
                || Math.abs(pointer.getY() - anchor.getY()) >= MOVE_THRESHOLD_PX;
    }
}
