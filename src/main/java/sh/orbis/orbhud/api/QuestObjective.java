package sh.orbis.orbhud.api;

import java.util.Objects;

public record QuestObjective(
        String id, String text, int current, int target, boolean completed) {

    public QuestObjective {
        Objects.requireNonNull(id, "id");
        id = id.trim();
        if (id.isEmpty()) {
            throw new IllegalArgumentException("Objective id must not be blank");
        }
        text = text == null ? "" : text.trim();
        target = Math.max(0, target);
        current = Math.max(0, target > 0 ? Math.min(current, target) : current);
        completed = completed || (target > 0 && current >= target);
    }

    public static QuestObjective of(String id, String text) {
        return new QuestObjective(id, text, 0, 0, false);
    }

    public static QuestObjective of(String id, String text, boolean completed) {
        return new QuestObjective(id, text, 0, 0, completed);
    }

    public static QuestObjective progress(String id, String text, int current, int target) {
        if (target <= 0) {
            throw new IllegalArgumentException("Objective target must be positive");
        }
        return new QuestObjective(id, text, current, target, current >= target);
    }

    public QuestObjective withProgress(int nextCurrent) {
        if (target <= 0) {
            return new QuestObjective(id, text, Math.max(0, nextCurrent), 0, completed);
        }
        int clamped = Math.max(0, Math.min(nextCurrent, target));
        return new QuestObjective(id, text, clamped, target, clamped >= target);
    }

    public QuestObjective withCompleted(boolean nextCompleted) {
        int nextCurrent = target > 0 && nextCompleted ? target : current;
        return new QuestObjective(id, text, nextCurrent, target, nextCompleted);
    }

    public boolean hasProgress() {
        return target > 0;
    }

    public String progressText() {
        return target > 0 ? current + "/" + target : "";
    }
}
