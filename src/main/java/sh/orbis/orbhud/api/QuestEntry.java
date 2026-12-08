package sh.orbis.orbhud.api;

import java.util.List;
import java.util.Objects;

public record QuestEntry(
        String id,
        QuestType type,
        String title,
        String subtitle,
        String iconAssetPath,
        List<QuestObjective> objectives,
        boolean tracked,
        boolean pinned) {

    public QuestEntry {
        Objects.requireNonNull(id, "id");
        id = id.trim();
        if (id.isEmpty()) {
            throw new IllegalArgumentException("Quest id must not be blank");
        }
        type = type == null ? QuestType.SIDE : type;
        title = title == null ? "" : title.trim();
        subtitle = subtitle == null ? "" : subtitle.trim();
        iconAssetPath =
                iconAssetPath == null || iconAssetPath.isBlank() ? null : iconAssetPath.trim();
        objectives =
                objectives == null
                        ? List.of()
                        : objectives.stream().filter(Objects::nonNull).toList();
    }

    public static QuestEntry of(
            String id, QuestType type, String title, List<QuestObjective> objectives) {
        return new QuestEntry(id, type, title, "", null, objectives, true, false);
    }

    public static QuestEntry main(String id, String title, List<QuestObjective> objectives) {
        return of(id, QuestType.MAIN, title, objectives);
    }

    public static QuestEntry side(String id, String title, List<QuestObjective> objectives) {
        return of(id, QuestType.SIDE, title, objectives);
    }

    public static QuestEntry bounty(String id, String title, List<QuestObjective> objectives) {
        return of(id, QuestType.BOUNTY, title, objectives);
    }

    public static QuestEntry event(String id, String title, List<QuestObjective> objectives) {
        return of(id, QuestType.EVENT, title, objectives);
    }

    public static QuestEntry combat(String id, String title, List<QuestObjective> objectives) {
        return of(id, QuestType.COMBAT, title, objectives);
    }

    public static QuestEntry gather(String id, String title, List<QuestObjective> objectives) {
        return of(id, QuestType.GATHER, title, objectives);
    }

    public static QuestEntry delivery(String id, String title, List<QuestObjective> objectives) {
        return of(id, QuestType.DELIVERY, title, objectives);
    }

    public static QuestEntry talk(String id, String title, List<QuestObjective> objectives) {
        return of(id, QuestType.TALK, title, objectives);
    }

    public static QuestEntry explore(String id, String title, List<QuestObjective> objectives) {
        return of(id, QuestType.EXPLORE, title, objectives);
    }

    public static QuestEntry daily(String id, String title, List<QuestObjective> objectives) {
        return of(id, QuestType.DAILY, title, objectives);
    }

    public QuestEntry withSubtitle(String nextSubtitle) {
        return new QuestEntry(
                id, type, title, nextSubtitle, iconAssetPath, objectives, tracked, pinned);
    }

    public QuestEntry withIcon(String nextIconAssetPath) {
        return new QuestEntry(
                id, type, title, subtitle, nextIconAssetPath, objectives, tracked, pinned);
    }

    public QuestEntry withObjectives(List<QuestObjective> nextObjectives) {
        return new QuestEntry(
                id, type, title, subtitle, iconAssetPath, nextObjectives, tracked, pinned);
    }

    public QuestEntry withTracked(boolean nextTracked) {
        return tracked == nextTracked
                ? this
                : new QuestEntry(
                        id, type, title, subtitle, iconAssetPath, objectives, nextTracked, pinned);
    }

    public QuestEntry withPinned(boolean nextPinned) {
        if (pinned == nextPinned && (!nextPinned || tracked)) {
            return this;
        }
        return new QuestEntry(
                id,
                type,
                title,
                subtitle,
                iconAssetPath,
                objectives,
                nextPinned || tracked,
                nextPinned);
    }

    public String resolvedIconPath() {
        return iconAssetPath != null ? iconAssetPath : type.iconAssetPath();
    }

    public boolean isCompleted() {
        return !objectives.isEmpty() && objectives.stream().allMatch(QuestObjective::completed);
    }
}
