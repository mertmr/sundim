import local.tv.backlight.NightPicture;
import local.tv.backlight.Store;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public class NightPictureTest {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

    static final class MapStore implements Store {
        final Map<String, String> values = new LinkedHashMap<>();
        int writes;
        public String read(String key) { return values.get(key); }
        public void write(String key, String value) { writes++; values.put(key, value); }
        public void delete(String key) { writes++; values.remove(key); }
    }

    static final Map<String, String> NONE = Collections.emptyMap();

    public static void main(String[] args) {
        offTouchesNothing();
        nightOverrideThenHandBackOnce();
        missingKeysAreNotCreated();
        droppedKeyIsHandedBack();
        legacyAbsentValueIsDeleted();
        System.out.println("Night picture capture, override and hand-back checks passed.");
    }

    static MapStore tv() {
        MapStore store = new MapStore();
        store.values.put("picture_contrast", "50");
        store.values.put("picture_gamma", "2");
        return store;
    }

    static Map<String, String> profile(String... pairs) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) map.put(pairs[i], pairs[i + 1]);
        return map;
    }

    /** Regression: with no override active, menu changes must survive every tick. */
    static void offTouchesNothing() {
        MapStore store = tv();
        store.values.put("picture_contrast", "70"); // user changed it in the TV menu
        Map<String, String> planned = NightPicture.plan(store, null, NONE);
        check(planned.isEmpty(), "nothing captured");
        check(NightPicture.apply(store, planned, NONE) == null, "no snapshot kept");
        check(store.writes == 0, "no writes while off");
        check("70".equals(store.read("picture_contrast")), "menu value kept");
    }

    static void nightOverrideThenHandBackOnce() {
        MapStore store = tv();
        Map<String, String> night = profile("picture_contrast", "30");
        Map<String, String> snapshot = NightPicture.plan(store, null, night);
        check("50".equals(snapshot.get("picture_contrast")), "captured before override");
        check(store.writes == 0, "plan never writes");
        snapshot = NightPicture.apply(store, snapshot, night);
        check("30".equals(store.read("picture_contrast")), "night value applied");
        check("50".equals(snapshot.get("picture_contrast")), "snapshot kept during night");
        // A firmware reset at night is corrected again, without re-capturing.
        store.values.put("picture_contrast", "55");
        snapshot = NightPicture.apply(store, NightPicture.plan(store, snapshot, night), night);
        check("30".equals(store.read("picture_contrast")), "night value re-asserted");
        check("50".equals(snapshot.get("picture_contrast")), "original not replaced by reset value");
        // Sunrise: handed back once.
        snapshot = NightPicture.apply(store, NightPicture.plan(store, snapshot, NONE), NONE);
        check(snapshot == null, "snapshot cleared at sunrise");
        check("50".equals(store.read("picture_contrast")), "original restored");
        // Daytime menu change afterwards is left alone.
        store.values.put("picture_contrast", "80");
        int before = store.writes;
        check(NightPicture.apply(store, NightPicture.plan(store, null, NONE), NONE) == null, "still nothing kept");
        check(store.writes == before && "80".equals(store.read("picture_contrast")), "day menu change kept");
    }

    static void missingKeysAreNotCreated() {
        MapStore store = tv();
        Map<String, String> night = profile("picture_color_temperature", "4");
        Map<String, String> snapshot = NightPicture.plan(store, null, night);
        check(snapshot.isEmpty(), "absent key not captured");
        check(NightPicture.apply(store, snapshot, night) == null, "nothing kept");
        check(store.read("picture_color_temperature") == null, "absent key not created");
    }

    static void droppedKeyIsHandedBack() {
        MapStore store = tv();
        Map<String, String> both = profile("picture_contrast", "30", "picture_gamma", "1");
        Map<String, String> snapshot = NightPicture.apply(store, NightPicture.plan(store, null, both), both);
        Map<String, String> contrastOnly = profile("picture_contrast", "30");
        snapshot = NightPicture.apply(store, NightPicture.plan(store, snapshot, contrastOnly), contrastOnly);
        check("2".equals(store.read("picture_gamma")), "dropped key restored");
        check(!snapshot.containsKey("picture_gamma") && snapshot.containsKey("picture_contrast"), "only active key kept");
        NightPicture.restore(store, snapshot);
        check("50".equals(store.read("picture_contrast")), "stop restores the rest");
    }

    static void legacyAbsentValueIsDeleted() {
        MapStore store = tv();
        Map<String, String> legacy = new LinkedHashMap<>();
        legacy.put("picture_gamma", null);
        NightPicture.restore(store, legacy);
        check(store.read("picture_gamma") == null, "originally absent key removed");
    }
}
