package sh.orbis.orbhud.status;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import sh.orbis.orbhud.api.StatusField;
import sh.orbis.orbhud.api.StatusFieldRegistration;

/** Thread-safe registry of custom status bar fields, sorted by order and registration sequence. */
final class StatusFieldRegistry {
    private static final Comparator<RegisteredEntry> DISPLAY_ORDER =
            Comparator.comparingInt((RegisteredEntry entry) -> entry.field().order())
                    .thenComparingLong(RegisteredEntry::sequence);

    private record RegisteredEntry(StatusField field, long sequence, Object token) {}

    private final Map<String, RegisteredEntry> entries = new ConcurrentHashMap<>();
    private final AtomicLong nextSequence = new AtomicLong();
    private volatile List<StatusField> orderedSnapshot = List.of();

    synchronized StatusFieldRegistration register(StatusField field, Runnable onChange) {
        Objects.requireNonNull(field, "field");
        RegisteredEntry existing = entries.get(field.id());
        long sequence = existing != null ? existing.sequence() : nextSequence.getAndIncrement();
        Object token = new Object();
        entries.put(field.id(), new RegisteredEntry(field, sequence, token));
        rebuildSnapshot();
        if (onChange != null) {
            onChange.run();
        }
        return new StatusFieldRegistration() {
            @Override
            public String fieldId() {
                return field.id();
            }

            @Override
            public void close() {
                if (unregisterIfTokenMatches(field.id(), token) && onChange != null) {
                    onChange.run();
                }
            }
        };
    }

    synchronized boolean unregister(String fieldId) {
        if (fieldId == null) {
            return false;
        }
        String normalized = fieldId.trim();
        if (normalized.isEmpty()) {
            return false;
        }
        if (entries.remove(normalized) == null) {
            return false;
        }
        rebuildSnapshot();
        return true;
    }

    synchronized void clear() {
        entries.clear();
        orderedSnapshot = List.of();
    }

    List<StatusField> snapshot() {
        return orderedSnapshot;
    }

    private synchronized boolean unregisterIfTokenMatches(String fieldId, Object token) {
        RegisteredEntry current = entries.get(fieldId);
        if (current == null || current.token() != token) {
            return false;
        }
        entries.remove(fieldId);
        rebuildSnapshot();
        return true;
    }

    private void rebuildSnapshot() {
        orderedSnapshot =
                entries.values().stream()
                        .sorted(DISPLAY_ORDER)
                        .map(RegisteredEntry::field)
                        .toList();
    }
}
