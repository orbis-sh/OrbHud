package sh.orbis.orbhud.api;

import com.hypixel.hytale.server.core.universe.PlayerRef;
import java.util.List;
import java.util.Objects;
import sh.orbis.orbhud.status.StatusBarService;
import sh.orbis.orbhud.status.StatusBarView.Balances;

/**
 * Updates the live player's status bar and expandable mail/notification drawer. Call player-scoped
 * updates from the player's world thread. Each update replaces only its own section. Nothing is
 * persisted.
 */
public final class OrbStatusBar {
    private OrbStatusBar() {}

    /**
     * Registers (or updates) a custom field in the top-right status bar. Registered fields appear
     * after the built-in Cash and Bank sections, ordered by {@link StatusField#order()} and then
     * registration order. Close the returned handle or call {@link #unregisterField(String)} on
     * plugin shutdown.
     */
    public static StatusFieldRegistration registerField(StatusField field) {
        return StatusBarService.registerField(field);
    }

    /** Unregisters a previously registered custom field by id and removes it from active HUDs. */
    public static boolean unregisterField(String fieldId) {
        return StatusBarService.unregisterField(fieldId);
    }

    /** Returns an immutable snapshot of all registered custom fields in display order. */
    public static List<StatusField> getRegisteredFields() {
        return StatusBarService.getRegisteredFields();
    }

    /** Sets a numeric value for a registered custom field, formatted identically to Cash and Bank. */
    public static void setFieldAmount(PlayerRef player, String fieldId, long amount) {
        String id = requireFieldId(fieldId);
        StatusBarService.update(player, view -> view.withFieldAmount(id, amount));
    }

    /**
     * Sets a custom field's displayed text for a player. Passing {@code null} hides the field for
     * that player (equivalent to {@link #clearFieldValue}).
     */
    public static void setFieldValue(PlayerRef player, String fieldId, String value) {
        String id = requireFieldId(fieldId);
        StatusBarService.update(player, view -> view.withFieldValue(id, value));
    }

    /** Hides a custom field for a player without unregistering it globally. */
    public static void clearFieldValue(PlayerRef player, String fieldId) {
        String id = requireFieldId(fieldId);
        StatusBarService.update(player, view -> view.withoutFieldValue(id));
    }

    public static void setBalances(PlayerRef player, long cash, long bank) {
        StatusBarService.update(player, view -> view.withBalances(new Balances(cash, bank)));
    }

    public static void clearBalances(PlayerRef player) {
        StatusBarService.update(player, view -> view.withBalances(null));
    }

    /** Pass zero to show the mail icon without a badge; call {@link #clearMail} to hide the section. */
    public static void setUnreadMail(PlayerRef player, int unread) {
        int count = requireUnreadCount(unread);
        StatusBarService.update(player, view -> view.withMail(count));
    }

    public static void clearMail(PlayerRef player) {
        StatusBarService.update(player, view -> view.withMail(null));
    }

    public static void setUnreadNotices(PlayerRef player, int unread) {
        int count = requireUnreadCount(unread);
        StatusBarService.update(player, view -> view.withNotices(count));
    }

    public static void clearNotices(PlayerRef player) {
        StatusBarService.update(player, view -> view.withNotices(null));
    }

    /** Replaces the player's mail and notification list and syncs unread badge counts. */
    public static void setInboxEntries(PlayerRef player, List<InboxEntry> entries) {
        StatusBarService.update(player, view -> view.withEntries(entries));
    }

    /** Prepends a mail or notification entry (replacing any existing entry with the same id). */
    public static void addInboxEntry(PlayerRef player, InboxEntry entry) {
        StatusBarService.update(player, view -> view.addEntry(entry));
    }

    public static void removeInboxEntry(PlayerRef player, String entryId) {
        StatusBarService.update(player, view -> view.removeEntry(entryId));
    }

    public static void clearInboxEntries(PlayerRef player) {
        StatusBarService.update(player, view -> view.withEntries(List.of()));
    }

    public static boolean openInbox(PlayerRef player) {
        return StatusBarService.openDrawer(player);
    }

    public static void closeInbox(PlayerRef player) {
        StatusBarService.closeDrawer(player);
    }

    public static boolean toggleInbox(PlayerRef player) {
        return StatusBarService.toggleDrawer(player);
    }

    private static int requireUnreadCount(int count) {
        if (count < 0) {
            throw new IllegalArgumentException("Unread count must not be negative");
        }
        return count;
    }

    private static String requireFieldId(String fieldId) {
        Objects.requireNonNull(fieldId, "fieldId");
        String trimmed = fieldId.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("Status field id must not be blank");
        }
        return trimmed;
    }
}
