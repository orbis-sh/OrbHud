package sh.orbis.orbhud.api;

/** Handle returned by {@link OrbStatusBar#registerField(StatusField)} to unregister the field. */
public interface StatusFieldRegistration extends AutoCloseable {
    String fieldId();

    @Override
    void close();
}
