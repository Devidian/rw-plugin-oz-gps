package de.omegazirkel.risingworld.gps.ui;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import de.omegazirkel.risingworld.OZTools;

/** Uses the shared theme when available while retaining compatibility with older Tools builds. */
final class GPSTheme {
    private static final Method COLOR = findColorMethod();

    private GPSTheme() {
    }

    private static Method findColorMethod() {
        try {
            Class<?> theme = Class.forName("de.omegazirkel.risingworld.tools.ui.theme.UITheme",
                    false, OZTools.class.getClassLoader());
            return theme.getMethod("color", String.class, int.class);
        } catch (ClassNotFoundException | NoSuchMethodException | LinkageError | SecurityException ignored) {
            return null;
        }
    }

    static int color(String role, int fallback) {
        if (COLOR == null) return fallback;
        try {
            return (int) COLOR.invoke(null, role, fallback);
        } catch (IllegalAccessException | InvocationTargetException | LinkageError | RuntimeException ignored) {
            return fallback;
        }
    }
}
