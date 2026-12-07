package sh.orbis.orbhud.api;

import java.util.Objects;

/**
 * Definition of a custom field shown in the top-right status bar (for example, an extra currency
 * such as Karma or Black Money, or a short status readout).
 *
 * @param id unique stable identifier (e.g. {@code "orbeconomy:karma"})
 * @param label caption shown above the value (e.g. {@code "Karma"})
 * @param iconAssetPath optional {@code Common/}-relative texture path for the 20x20 icon (e.g.
 *     {@code "UI/Custom/OrbEconomy/IconKarma.png"}); {@code null} or blank hides the icon
 * @param order sort key among custom fields; lower values appear further left, ties break by
 *     registration order
 * @param valueColor optional hex color for the value text (e.g. {@code "#d8a4ff"}); {@code null}
 *     uses the default status bar value color
 */
public record StatusField(
        String id, String label, String iconAssetPath, int order, String valueColor) {

    public StatusField {
        Objects.requireNonNull(id, "id");
        id = id.trim();
        if (id.isEmpty()) {
            throw new IllegalArgumentException("Status field id must not be blank");
        }
        Objects.requireNonNull(label, "label");
        label = label.trim();
        iconAssetPath = normalizeAssetPath(iconAssetPath);
        valueColor = normalizeColor(valueColor);
    }

    public static StatusField of(String id, String label) {
        return new StatusField(id, label, null, 0, null);
    }

    public static StatusField of(String id, String label, String iconAssetPath) {
        return new StatusField(id, label, iconAssetPath, 0, null);
    }

    public static StatusField of(String id, String label, String iconAssetPath, int order) {
        return new StatusField(id, label, iconAssetPath, order, null);
    }

    public StatusField withLabel(String nextLabel) {
        return new StatusField(id, nextLabel, iconAssetPath, order, valueColor);
    }

    public StatusField withIcon(String nextIconAssetPath) {
        return new StatusField(id, label, nextIconAssetPath, order, valueColor);
    }

    public StatusField withOrder(int nextOrder) {
        return new StatusField(id, label, iconAssetPath, nextOrder, valueColor);
    }

    public StatusField withValueColor(String nextValueColor) {
        return new StatusField(id, label, iconAssetPath, order, nextValueColor);
    }

    private static String normalizeAssetPath(String path) {
        if (path == null) {
            return null;
        }
        String trimmed = path.trim();
        while (trimmed.startsWith("/")) {
            trimmed = trimmed.substring(1);
        }
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String normalizeColor(String color) {
        if (color == null) {
            return null;
        }
        String trimmed = color.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
