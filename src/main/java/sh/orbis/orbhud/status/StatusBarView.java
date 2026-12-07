package sh.orbis.orbhud.status;

import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import sh.orbis.orbhud.api.InboxEntry;
import sh.orbis.orbhud.api.StatusField;

/** Display-only snapshot. A null section is hidden, rather than shown as zero. */
public record StatusBarView(
        Balances balances,
        Integer mail,
        Integer notices,
        List<InboxEntry> entries,
        Map<String, String> fieldValues) {
    public static final StatusBarView EMPTY =
            new StatusBarView(null, null, null, List.of(), Map.of());
    public static final StatusBarView DEFAULT = new StatusBarView(null, 0, 0);

    public record Balances(long cash, long bank) {}

    public record ResolvedField(StatusField field, String value) {}

    public StatusBarView {
        entries = entries == null ? List.of() : List.copyOf(entries);
        fieldValues = sanitizeFieldValues(fieldValues);
    }

    public StatusBarView(Balances balances, Integer mail, Integer notices) {
        this(balances, mail, notices, List.of(), Map.of());
    }

    public StatusBarView(
            Balances balances, Integer mail, Integer notices, List<InboxEntry> entries) {
        this(balances, mail, notices, entries, Map.of());
    }

    public StatusBarView withBalances(Balances next) {
        return new StatusBarView(next, mail, notices, entries, fieldValues);
    }

    public StatusBarView withMail(Integer next) {
        return new StatusBarView(balances, next, notices, entries, fieldValues);
    }

    public StatusBarView withNotices(Integer next) {
        return new StatusBarView(balances, mail, next, entries, fieldValues);
    }

    public StatusBarView withFieldAmount(String fieldId, long amount) {
        return withFieldValue(fieldId, formatAmount(amount));
    }

    public StatusBarView withFieldValue(String fieldId, String value) {
        Objects.requireNonNull(fieldId, "fieldId");
        String id = fieldId.trim();
        if (id.isEmpty()) {
            throw new IllegalArgumentException("Status field id must not be blank");
        }
        if (value == null) {
            return withoutFieldValue(id);
        }
        if (value.equals(fieldValues.get(id))) {
            return this;
        }
        Map<String, String> updated = new LinkedHashMap<>(fieldValues);
        updated.put(id, value);
        return new StatusBarView(balances, mail, notices, entries, updated);
    }

    public StatusBarView withoutFieldValue(String fieldId) {
        if (fieldId == null) {
            return this;
        }
        String id = fieldId.trim();
        if (!fieldValues.containsKey(id)) {
            return this;
        }
        Map<String, String> updated = new LinkedHashMap<>(fieldValues);
        updated.remove(id);
        return new StatusBarView(balances, mail, notices, entries, updated);
    }

    public StatusBarView withEntries(List<InboxEntry> next) {
        List<InboxEntry> sanitized =
                next == null ? List.of() : next.stream().filter(Objects::nonNull).toList();
        return syncCountsFromEntries(sanitized);
    }

    public StatusBarView addEntry(InboxEntry entry) {
        Objects.requireNonNull(entry, "entry");
        List<InboxEntry> updated = new ArrayList<>(entries.size() + 1);
        updated.add(entry);
        for (InboxEntry existing : entries) {
            if (!existing.id().equals(entry.id())) {
                updated.add(existing);
            }
        }
        return syncCountsFromEntries(updated);
    }

    public StatusBarView removeEntry(String entryId) {
        if (entryId == null) return this;
        List<InboxEntry> updated = new ArrayList<>(entries.size());
        boolean removed = false;
        for (InboxEntry existing : entries) {
            if (existing.id().equals(entryId)) {
                removed = true;
            } else {
                updated.add(existing);
            }
        }
        return removed ? syncCountsFromEntries(updated) : this;
    }

    public StatusBarView markRead(String entryId) {
        if (entryId == null) return this;
        List<InboxEntry> updated = new ArrayList<>(entries.size());
        boolean changed = false;
        for (InboxEntry existing : entries) {
            if (existing.id().equals(entryId) && !existing.read()) {
                updated.add(existing.withRead(true));
                changed = true;
            } else {
                updated.add(existing);
            }
        }
        return changed ? syncCountsFromEntries(updated) : this;
    }

    public StatusBarView markAllRead(InboxEntry.Kind filterKind) {
        List<InboxEntry> updated = new ArrayList<>(entries.size());
        boolean changed = false;
        for (InboxEntry existing : entries) {
            boolean matches = filterKind == null || existing.kind() == filterKind;
            if (matches && !existing.read()) {
                updated.add(existing.withRead(true));
                changed = true;
            } else {
                updated.add(existing);
            }
        }
        return changed ? syncCountsFromEntries(updated) : this;
    }

    public List<ResolvedField> resolveFields(List<StatusField> definitions) {
        if (definitions == null || definitions.isEmpty() || fieldValues.isEmpty()) {
            return List.of();
        }
        List<ResolvedField> resolved = new ArrayList<>();
        for (StatusField field : definitions) {
            if (field == null) {
                continue;
            }
            String value = fieldValues.get(field.id());
            if (value != null) {
                resolved.add(new ResolvedField(field, value));
            }
        }
        return List.copyOf(resolved);
    }

    public boolean isEmpty() {
        return balances == null
                && mail == null
                && notices == null
                && entries.isEmpty()
                && fieldValues.isEmpty();
    }

    public boolean isEmpty(List<StatusField> definitions) {
        return balances == null
                && mail == null
                && notices == null
                && entries.isEmpty()
                && resolveFields(definitions).isEmpty();
    }

    public void appendTo(UICommandBuilder commands) {
        appendTo(commands, List.of());
    }

    public void appendTo(UICommandBuilder commands, List<StatusField> definitions) {
        commands.append("OrbHud/StatusBar.ui");
        apply(commands, definitions, null);
    }

    public void apply(UICommandBuilder commands) {
        apply(commands, List.of(), null);
    }

    public void apply(
            UICommandBuilder commands,
            List<StatusField> definitions,
            List<ResolvedField> previousFields) {
        renderAmount(commands, "#OrbCash", balances == null ? null : balances.cash());
        renderAmount(commands, "#OrbBank", balances == null ? null : balances.bank());
        renderCustomFields(commands, resolveFields(definitions), previousFields);
        renderBadge(commands, "#OrbMail", mail);
        renderBadge(commands, "#OrbNotices", notices);
    }

    private StatusBarView syncCountsFromEntries(List<InboxEntry> nextEntries) {
        int totalMail = 0;
        int unreadMail = 0;
        int totalNotices = 0;
        int unreadNotices = 0;

        for (InboxEntry entry : nextEntries) {
            if (entry.kind() == InboxEntry.Kind.MAIL) {
                totalMail++;
                if (!entry.read()) unreadMail++;
            } else {
                totalNotices++;
                if (!entry.read()) unreadNotices++;
            }
        }

        Integer nextMail = totalMail > 0 ? unreadMail : (mail == null ? null : 0);
        Integer nextNotices = totalNotices > 0 ? unreadNotices : null;
        return new StatusBarView(balances, nextMail, nextNotices, nextEntries, fieldValues);
    }

    private static void renderCustomFields(
            UICommandBuilder commands,
            List<ResolvedField> resolved,
            List<ResolvedField> previousFields) {
        if (previousFields != null && sameFieldStructure(previousFields, resolved)) {
            for (int i = 0; i < resolved.size(); i++) {
                ResolvedField next = resolved.get(i);
                if (!next.value().equals(previousFields.get(i).value())) {
                    String selector = "#OrbCustomFields[" + i + "]";
                    renderFieldValue(commands, selector, next.field(), next.value());
                }
            }
            return;
        }

        if (previousFields != null && !previousFields.isEmpty()) {
            commands.clear("#OrbCustomFields");
        }

        commands.set("#OrbCustomFields.Visible", !resolved.isEmpty());
        for (int i = 0; i < resolved.size(); i++) {
            ResolvedField item = resolved.get(i);
            StatusField field = item.field();
            commands.append("#OrbCustomFields", "OrbHud/StatusField.ui");
            String selector = "#OrbCustomFields[" + i + "]";
            commands.set(selector + " #Label.Text", field.label());
            if (field.iconAssetPath() != null) {
                commands.set(selector + " #IconWrap.Visible", true);
                commands.set(selector + " #Icon.AssetPath", field.iconAssetPath());
            } else {
                commands.set(selector + " #IconWrap.Visible", false);
            }
            renderFieldValue(commands, selector, field, item.value());
        }
    }

    private static boolean sameFieldStructure(
            List<ResolvedField> first, List<ResolvedField> second) {
        if (first.size() != second.size()) {
            return false;
        }
        for (int i = 0; i < first.size(); i++) {
            if (!first.get(i).field().equals(second.get(i).field())) {
                return false;
            }
        }
        return true;
    }

    private static void renderFieldValue(
            UICommandBuilder commands, String selector, StatusField field, String value) {
        if (field.valueColor() != null) {
            commands.set(selector + " #Value.TextSpans", Message.raw(value).color(field.valueColor()));
        } else {
            commands.set(selector + " #Value.Text", value);
        }
    }

    private static void renderAmount(UICommandBuilder commands, String selector, Long value) {
        commands.set(selector + ".Visible", value != null);
        commands.set(selector + " #Value.Text", value == null ? "" : formatAmount(value));
    }

    private static void renderBadge(UICommandBuilder commands, String selector, Integer count) {
        boolean visible = count != null;
        boolean hasUnread = visible && count > 0;
        commands.set(selector + ".Visible", visible);
        commands.set(selector + " #Badge.Visible", hasUnread);
        commands.set(selector + " #Badge #Value.Text", hasUnread ? formatBadge(count) : "");
    }

    private static Map<String, String> sanitizeFieldValues(Map<String, String> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        Map<String, String> cleaned = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : source.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                String id = entry.getKey().trim();
                if (!id.isEmpty()) {
                    cleaned.put(id, entry.getValue());
                }
            }
        }
        return cleaned.isEmpty() ? Map.of() : Map.copyOf(cleaned);
    }

    static String formatAmount(long value) {
        return String.format(Locale.US, "%,d", value);
    }

    static String formatBadge(int count) {
        return count > 99 ? "99+" : Integer.toString(count);
    }
}
