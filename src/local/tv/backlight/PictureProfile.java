package local.tv.backlight;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The picture-quality settings the experimental night profile can override.
 *
 * <p>These are the global Vestel keys observed on the reference MB185 firmware
 * (Android 14, software R2.0.1.0.0.V1.25.12). They are written exactly like the
 * television's own picture menu writes them, and every value changed here is
 * backed up and restored with the rest of the schedule.
 */
public final class PictureProfile {
    /** One overridable picture setting. */
    public static final class Spec {
        public final String key;
        public final String label;
        public final int min;
        public final int max;
        public final int fallback;
        Spec(String key, String label, int min, int max, int fallback) {
            this.key = key; this.label = label; this.min = min; this.max = max; this.fallback = fallback;
        }
    }

    public static final Spec CONTRAST = new Spec("picture_contrast", "Contrast", 0, 100, 50);
    public static final Spec BRIGHTNESS = new Spec("picture_brightness", "Black level", 0, 100, 50);
    public static final Spec GAMMA = new Spec("picture_gamma", "Gamma", 0, 4, 2);
    public static final Spec COLOR_TEMPERATURE = new Spec("picture_color_temperature", "Warmth", 0, 4, 2);
    public static final Spec SATURATION = new Spec("picture_saturation", "Colour", 0, 100, 60);

    public static final Spec[] SPECS = { CONTRAST, BRIGHTNESS, GAMMA, COLOR_TEMPERATURE, SATURATION };

    private static final Map<String, Spec> BY_KEY;
    static {
        Map<String, Spec> byKey = new LinkedHashMap<>();
        for (Spec spec : SPECS) byKey.put(spec.key, spec);
        BY_KEY = Collections.unmodifiableMap(byKey);
    }

    private PictureProfile() {}

    public static Spec spec(String key) { return BY_KEY.get(key); }

    public static boolean isKnown(String key) { return BY_KEY.containsKey(key); }

    public static int clamp(Spec spec, int value) {
        return Math.max(spec.min, Math.min(spec.max, value));
    }

    /** @return the spec keys, in presentation order. */
    public static List<String> keys() {
        return Collections.unmodifiableList(java.util.Arrays.asList(
                CONTRAST.key, BRIGHTNESS.key, GAMMA.key, COLOR_TEMPERATURE.key, SATURATION.key));
    }
}
