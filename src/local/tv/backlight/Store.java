package local.tv.backlight;

/**
 * Minimal key/value view of platform settings.
 *
 * <p>Keeping this interface free of Android types lets backup and restore be
 * exercised by plain JVM tests instead of only on a television.
 */
public interface Store {
    /** @return the stored value, or {@code null} when the key is absent. */
    String read(String key);

    /** Writes a non-null value. */
    void write(String key, String value);

    /** Removes the key so the platform default applies again. */
    void delete(String key);
}
