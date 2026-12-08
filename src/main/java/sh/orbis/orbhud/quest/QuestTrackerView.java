package sh.orbis.orbhud.quest;

import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import sh.orbis.orbhud.api.QuestEntry;
import sh.orbis.orbhud.api.QuestObjective;
import sh.orbis.orbhud.api.QuestType;

public record QuestTrackerView(List<QuestEntry> quests, int maxVisible) {
    public static final int DEFAULT_MAX_VISIBLE = 3;
    public static final QuestTrackerView EMPTY = new QuestTrackerView(List.of(), DEFAULT_MAX_VISIBLE);

    private static final Comparator<QuestEntry> TRACKER_ORDER =
            Comparator.comparing(QuestEntry::pinned).reversed()
                    .thenComparingInt(quest -> quest.type().ordinal());

    public QuestTrackerView {
        quests = sanitizeQuests(quests);
        maxVisible = maxVisible <= 0 ? DEFAULT_MAX_VISIBLE : maxVisible;
    }

    public QuestTrackerView withQuests(List<QuestEntry> next) {
        return new QuestTrackerView(next, maxVisible);
    }

    public QuestTrackerView withMaxVisible(int nextMaxVisible) {
        return new QuestTrackerView(quests, nextMaxVisible);
    }

    public QuestTrackerView upsertQuest(QuestEntry quest) {
        Objects.requireNonNull(quest, "quest");
        List<QuestEntry> updated = new ArrayList<>(quests.size() + 1);
        boolean replaced = false;
        for (QuestEntry existing : quests) {
            if (existing.id().equals(quest.id())) {
                updated.add(quest);
                replaced = true;
            } else {
                updated.add(existing);
            }
        }
        if (!replaced) {
            updated.add(quest);
        }
        return new QuestTrackerView(updated, maxVisible);
    }

    public QuestTrackerView removeQuest(String questId) {
        if (questId == null) {
            return this;
        }
        String id = questId.trim();
        List<QuestEntry> updated = new ArrayList<>(quests.size());
        boolean removed = false;
        for (QuestEntry existing : quests) {
            if (existing.id().equals(id)) {
                removed = true;
            } else {
                updated.add(existing);
            }
        }
        return removed ? new QuestTrackerView(updated, maxVisible) : this;
    }

    public QuestTrackerView setTracked(String questId, boolean tracked) {
        return updateQuest(questId, quest -> quest.withTracked(tracked));
    }

    public QuestTrackerView setPinned(String questId, boolean pinned) {
        return updateQuest(questId, quest -> quest.withPinned(pinned));
    }

    public QuestTrackerView toggleTracked(String questId) {
        return updateQuest(questId, quest -> quest.withTracked(!quest.tracked()));
    }

    public QuestTrackerView togglePinned(String questId) {
        return updateQuest(questId, quest -> quest.withPinned(!quest.pinned()));
    }

    public QuestTrackerView setObjectiveProgress(String questId, String objectiveId, int current) {
        return updateObjective(questId, objectiveId, objective -> objective.withProgress(current));
    }

    public QuestTrackerView setObjectiveCompleted(
            String questId, String objectiveId, boolean completed) {
        return updateObjective(
                questId, objectiveId, objective -> objective.withCompleted(completed));
    }

    public List<QuestEntry> trackedQuests() {
        return quests.stream().filter(QuestEntry::tracked).sorted(TRACKER_ORDER).toList();
    }

    public List<QuestEntry> visibleQuests() {
        List<QuestEntry> tracked = trackedQuests();
        if (tracked.size() <= maxVisible) {
            return tracked;
        }
        return tracked.subList(0, maxVisible);
    }

    public int hiddenTrackedCount() {
        return Math.max(0, trackedQuests().size() - maxVisible);
    }

    public boolean hasVisibleQuests() {
        return !visibleQuests().isEmpty();
    }

    public void appendTo(UICommandBuilder commands) {
        commands.append("OrbHud/QuestTracker.ui");
        apply(commands, false);
    }

    public void apply(UICommandBuilder commands, boolean clearExisting) {
        if (clearExisting) {
            commands.clear("#QuestRows");
        }

        List<QuestEntry> visible = visibleQuests();
        int rowIndex = 0;
        for (int q = 0; q < visible.size(); q++) {
            QuestEntry quest = visible.get(q);
            commands.append("#QuestRows", "OrbHud/QuestTrackerHeader.ui");
            String header = "#QuestRows[" + rowIndex++ + "]";
            commands.set(header + " #Divider.Visible", q > 0);
            commands.set(header + " #Icon.AssetPath", quest.resolvedIconPath());
            commands.set(
                    header + " #Title.TextSpans",
                    Message.raw(quest.title()).color(quest.type().accentColor()));
            commands.set(header + " #PinnedTag.Visible", quest.pinned());

            boolean hasSubtitle = !quest.subtitle().isEmpty();
            commands.set(header + " #Subtitle.Visible", hasSubtitle);
            commands.set(header + " #Subtitle.Text", hasSubtitle ? quest.subtitle() : "");

            for (QuestObjective objective : quest.objectives()) {
                commands.append("#QuestRows", "OrbHud/QuestObjectiveRow.ui");
                String row = "#QuestRows[" + rowIndex++ + "]";
                applyObjectiveRow(commands, row, objective);
            }
        }

        int hidden = hiddenTrackedCount();
        int untracked = quests.size() - trackedQuests().size();
        int extra = hidden + untracked;
        commands.set("#MoreLabel.Visible", extra > 0);
        commands.set("#MoreLabel.Text", extra > 0 ? formatMoreLabel(hidden, extra) : "");
    }

    static void applyJournalHeaderVisuals(
            UICommandBuilder commands, String selector, QuestEntry quest) {
        QuestType.JournalGroup group = quest.type().journalGroup();
        commands.set(selector + " #AccentMain.Visible", group == QuestType.JournalGroup.MAIN);
        commands.set(selector + " #AccentSide.Visible", group == QuestType.JournalGroup.SIDE);
        commands.set(selector + " #AccentBounty.Visible", group == QuestType.JournalGroup.BOUNTY);
        commands.set(selector + " #AccentEvent.Visible", group == QuestType.JournalGroup.EVENT);
        commands.set(selector + " #Icon.AssetPath", quest.resolvedIconPath());
    }

    static void applyObjectiveRow(
            UICommandBuilder commands, String selector, QuestObjective objective) {
        boolean done = objective.completed();
        commands.set(selector + " #IconOpen.Visible", !done);

        commands.set(selector + " #TextActive.Visible", !done);
        commands.set(selector + " #TextActive.Text", done ? "" : objective.text());
        commands.set(selector + " #TextDone.Visible", done);
        commands.set(
                selector + " #TextDone.TextSpans",
                Message.raw(done ? objective.text() : "").strikethrough(true));

        String progress = objective.progressText();
        boolean showProgress = !progress.isEmpty();
        commands.set(selector + " #ProgressActive.Visible", showProgress && !done);
        commands.set(selector + " #ProgressActive.Text", showProgress && !done ? progress : "");
        commands.set(selector + " #ProgressDone.Visible", showProgress && done);
        commands.set(selector + " #ProgressDone.Text", showProgress && done ? progress : "");
    }

    private QuestTrackerView updateQuest(
            String questId, java.util.function.UnaryOperator<QuestEntry> transform) {
        if (questId == null) {
            return this;
        }
        String id = questId.trim();
        List<QuestEntry> updated = new ArrayList<>(quests.size());
        boolean changed = false;
        for (QuestEntry existing : quests) {
            if (existing.id().equals(id)) {
                QuestEntry next = transform.apply(existing);
                updated.add(next);
                if (!next.equals(existing)) {
                    changed = true;
                }
            } else {
                updated.add(existing);
            }
        }
        return changed ? new QuestTrackerView(updated, maxVisible) : this;
    }

    private QuestTrackerView updateObjective(
            String questId,
            String objectiveId,
            java.util.function.UnaryOperator<QuestObjective> transform) {
        if (questId == null || objectiveId == null) {
            return this;
        }
        String targetObjId = objectiveId.trim();
        return updateQuest(
                questId,
                quest -> {
                    List<QuestObjective> updated = new ArrayList<>(quest.objectives().size());
                    boolean changed = false;
                    for (QuestObjective obj : quest.objectives()) {
                        if (obj.id().equals(targetObjId)) {
                            QuestObjective next = transform.apply(obj);
                            updated.add(next);
                            if (!next.equals(obj)) {
                                changed = true;
                            }
                        } else {
                            updated.add(obj);
                        }
                    }
                    return changed ? quest.withObjectives(updated) : quest;
                });
    }

    private static List<QuestEntry> sanitizeQuests(List<QuestEntry> source) {
        if (source == null || source.isEmpty()) {
            return List.of();
        }
        Map<String, QuestEntry> deduplicated = new LinkedHashMap<>();
        for (QuestEntry quest : source) {
            if (quest != null) {
                deduplicated.put(quest.id(), quest);
            }
        }
        return List.copyOf(deduplicated.values());
    }

    private static String formatMoreLabel(int hiddenTracked, int totalExtra) {
        if (hiddenTracked > 0) {
            return "+" + hiddenTracked + " more tracked (J)";
        }
        return "+" + totalExtra + " in journal (J)";
    }
}
