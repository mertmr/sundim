package local.tv.backlight;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pure logic for the experimental night picture override.
 *
 * <p>A picture setting is only touched while the app is actively overriding
 * it. Its value is captured immediately before the first override and handed
 * back exactly once when the override ends (sunrise, feature switched off or
 * schedule stopped). Outside an override the television's own picture menu and
 * picture-mode changes are left alone.
 *
 * <p>Applying is split in two so the caller can persist the snapshot before
 * any setting is written: {@link #plan} only reads, {@link #apply} writes.
 */
public final class NightPicture {
    private NightPicture() {}

    /**
     * @param snapshot values captured before the current override (a {@code null}
     *                 value means the key was absent), or {@code null} when no
     *                 override is active
     * @param profile  the values to enforce now; empty when nothing should be overridden
     * @return {@code snapshot} extended with the current value of every profile
     *         key it does not cover yet. Keys this television does not have are
     *         skipped. Never writes to {@code store}.
     */
    public static Map<String, String> plan(Store store, Map<String, String> snapshot, Map<String, String> profile) {
        Map<String, String> planned = snapshot == null ? new LinkedHashMap<String, String>() : new LinkedHashMap<>(snapshot);
        for (Map.Entry<String, String> entry : profile.entrySet()) {
            if (!usable(entry.getValue()) || planned.containsKey(entry.getKey())) continue;
            String current = store.read(entry.getKey());
            if (current != null) planned.put(entry.getKey(), current);
        }
        return planned;
    }

    /**
     * Writes every profile value covered by {@code snapshot} and hands back
     * every snapshot key the profile no longer names.
     *
     * @param snapshot the result of {@link #plan}, already persisted
     * @return the snapshot still needed afterwards, or {@code null} when nothing
     *         remains overridden
     */
    public static Map<String, String> apply(Store store, Map<String, String> snapshot, Map<String, String> profile) {
        Map<String, String> remaining = snapshot == null ? new LinkedHashMap<String, String>() : new LinkedHashMap<>(snapshot);
        for (Iterator<Map.Entry<String, String>> it = remaining.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, String> entry = it.next();
            String target = profile.get(entry.getKey());
            if (usable(target)) {
                if (!target.equals(store.read(entry.getKey()))) store.write(entry.getKey(), target);
            } else {
                handBack(store, entry.getKey(), entry.getValue());
                it.remove();
            }
        }
        return remaining.isEmpty() ? null : remaining;
    }

    /** Returns every key in {@code snapshot} to its captured value. */
    public static void restore(Store store, Map<String, String> snapshot) {
        if (snapshot == null) return;
        for (Map.Entry<String, String> entry : snapshot.entrySet()) handBack(store, entry.getKey(), entry.getValue());
    }

    private static void handBack(Store store, String key, String original) {
        String current = store.read(key);
        if (original == null || Backup.ABSENT.equals(original)) {
            if (current != null) store.delete(key);
        } else if (!original.equals(current)) {
            store.write(key, original);
        }
    }

    private static boolean usable(String value) { return value != null && !value.isEmpty(); }
}
