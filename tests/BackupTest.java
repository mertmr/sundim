import local.tv.backlight.Backup;
import local.tv.backlight.Store;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

public class BackupTest {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

    /** In-memory store; a null value means the key is absent. */
    static class MapStore implements Store {
        final Map<String, String> values = new LinkedHashMap<>();
        public String read(String key) { return values.get(key); }
        public void write(String key, String value) { values.put(key, value); }
        public void delete(String key) { values.remove(key); }
    }

    public static void main(String[] args) {
        roundTrip();
        absentKeysAreDeletedAgain();
        olderSnapshotDoesNotBreakRestore();
        oneFailingKeyDoesNotStopTheRest();
        System.out.println("Backup capture, restore, absent-key and migration checks passed.");
    }

    static void roundTrip() {
        MapStore store = new MapStore();
        store.values.put("picture_backlight", "100");
        store.values.put("picture_contrast", "50");
        Map<String, String> snapshot = Backup.capture(store, Arrays.asList("picture_backlight", "picture_contrast"));
        store.values.put("picture_backlight", "25");
        store.values.put("picture_contrast", "80");
        Backup.restore(store, snapshot, Arrays.asList("picture_backlight", "picture_contrast"));
        check("100".equals(store.read("picture_backlight")), "backlight restored");
        check("50".equals(store.read("picture_contrast")), "contrast restored");
    }

    static void absentKeysAreDeletedAgain() {
        MapStore store = new MapStore();
        Map<String, String> snapshot = Backup.capture(store, Arrays.asList("picture_backlight"));
        check(snapshot.get("picture_backlight") == null, "capture records absence as null");
        store.values.put("picture_backlight", "25");
        Backup.restore(store, snapshot, Arrays.asList("picture_backlight"));
        check(store.read("picture_backlight") == null, "originally absent key is removed");
        check(!store.values.containsKey("picture_backlight"), "removal, not blank value");
    }

    /**
     * Regression: a snapshot captured before a key existed must restore the keys
     * it does know about and simply skip the new one, instead of throwing and
     * leaving the television partly modified.
     */
    static void olderSnapshotDoesNotBreakRestore() {
        MapStore store = new MapStore();
        store.values.put("picture_backlight", "40");
        store.values.put("picture_contrast", "50");
        // Snapshot taken by an older release that knew only about the backlight.
        Map<String, String> old = new LinkedHashMap<>();
        old.put("picture_backlight", "40");
        store.values.put("picture_backlight", "5");
        Backup.restore(store, old, Arrays.asList("picture_backlight", "picture_contrast", "picture_gamma"));
        check("40".equals(store.read("picture_backlight")), "known key still restored");
        check("50".equals(store.read("picture_contrast")), "unknown key left untouched");
        check(store.read("picture_gamma") == null, "key absent from snapshot is not created");
    }

    /** Regression: the backlight is restored last and must not be skipped when an earlier key fails. */
    static void oneFailingKeyDoesNotStopTheRest() {
        MapStore store = new MapStore() {
            @Override public void delete(String key) {
                if ("stuck".equals(key)) throw new IllegalStateException("Could not remove stuck");
                super.delete(key);
            }
        };
        store.values.put("stuck", "1");
        store.values.put("picture_backlight", "15");
        Map<String, String> snapshot = new LinkedHashMap<>();
        snapshot.put("stuck", null);
        snapshot.put("picture_backlight", "90");
        try {
            Backup.restore(store, snapshot, Arrays.asList("stuck", "picture_backlight"));
            throw new AssertionError("failure not reported");
        } catch (IllegalStateException expected) {
            check(expected.getMessage().contains("stuck"), "failed key named");
        }
        check("90".equals(store.read("picture_backlight")), "backlight still restored");
    }
}
