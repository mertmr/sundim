package local.tv.backlight;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Snapshot and restore of the platform settings the schedule touches.
 *
 * <p>Restore is deliberately migration-safe: it only writes keys the snapshot
 * actually contains. Adding a key to {@link Backlight} in a later release can
 * therefore never make a backup captured by an older release fail half way
 * through, which would otherwise leave the television partly modified.
 */
public final class Backup {
    /** Marker for keys that were absent when the snapshot was taken. */
    public static final String ABSENT = "__absent__";

    private Backup() {}

    /** @return an ordered snapshot; an absent key maps to {@code null}. */
    public static Map<String, String> capture(Store store, Collection<String> keys) {
        Map<String, String> snapshot = new LinkedHashMap<>();
        for (String key : keys) snapshot.put(key, store.read(key));
        return snapshot;
    }

    /**
     * Restores every key present in {@code snapshot}. Keys that exist in
     * {@code keys} but not in the snapshot are skipped.
     */
    public static void restore(Store store, Map<String, String> snapshot, Collection<String> keys) {
        for (String key : keys) {
            if (!snapshot.containsKey(key)) continue;
            String value = snapshot.get(key);
            if (value == null || ABSENT.equals(value)) store.delete(key);
            else store.write(key, value);
        }
    }
}
