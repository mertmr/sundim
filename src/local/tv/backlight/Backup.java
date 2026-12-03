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
     *
     * @throws IllegalStateException after trying every key, naming those that failed
     */
    public static void restore(Store store, Map<String, String> snapshot, Collection<String> keys) {
        // A key the firmware rejects must not stop the remaining keys (the
        // backlight itself comes last) from being restored. Failures are
        // collected and reported together once every key has been tried.
        StringBuilder failed = new StringBuilder();
        RuntimeException first = null;
        for (String key : keys) {
            if (!snapshot.containsKey(key)) continue;
            String value = snapshot.get(key);
            try {
                if (value == null || ABSENT.equals(value)) store.delete(key);
                else store.write(key, value);
            } catch (RuntimeException e) {
                if (first == null) first = e;
                failed.append(failed.length() == 0 ? "" : ", ").append(key);
            }
        }
        if (first != null) throw new IllegalStateException("Could not restore " + failed, first);
    }
}
