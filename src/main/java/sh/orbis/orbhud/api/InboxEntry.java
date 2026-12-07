package sh.orbis.orbhud.api;

import java.util.Objects;

public record InboxEntry(
        String id,
        Kind kind,
        String title,
        String body,
        String sender,
        String timestamp,
        boolean read) {
    public enum Kind {
        MAIL,
        NOTICE
    }

    public InboxEntry {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(kind, "kind");
        title = title == null ? "" : title;
        body = body == null ? "" : body;
        sender = sender == null ? "" : sender;
        timestamp = timestamp == null ? "" : timestamp;
    }

    public static InboxEntry mail(
            String id, String title, String body, String sender, String timestamp) {
        return new InboxEntry(id, Kind.MAIL, title, body, sender, timestamp, false);
    }

    public static InboxEntry notice(
            String id, String title, String body, String sender, String timestamp) {
        return new InboxEntry(id, Kind.NOTICE, title, body, sender, timestamp, false);
    }

    public InboxEntry withRead(boolean nextRead) {
        return read == nextRead
                ? this
                : new InboxEntry(id, kind, title, body, sender, timestamp, nextRead);
    }
}
