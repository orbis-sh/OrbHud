package sh.orbis.orbhud.api;

import com.hypixel.hytale.server.core.universe.PlayerRef;
import java.util.List;
import java.util.Objects;
import sh.orbis.orbhud.quest.QuestService;

public final class OrbQuestTracker {
    private OrbQuestTracker() {}

    public static List<QuestEntry> getQuests(PlayerRef player) {
        return QuestService.getQuests(player);
    }

    public static void setQuests(PlayerRef player, List<QuestEntry> quests) {
        QuestService.update(player, view -> view.withQuests(quests));
    }

    public static void upsertQuest(PlayerRef player, QuestEntry quest) {
        Objects.requireNonNull(quest, "quest");
        QuestService.update(player, view -> view.upsertQuest(quest));
    }

    public static void removeQuest(PlayerRef player, String questId) {
        QuestService.update(player, view -> view.removeQuest(questId));
    }

    public static void clearQuests(PlayerRef player) {
        QuestService.update(player, view -> view.withQuests(List.of()));
    }

    public static void setQuestTracked(PlayerRef player, String questId, boolean tracked) {
        QuestService.update(player, view -> view.setTracked(questId, tracked));
    }

    public static void setQuestPinned(PlayerRef player, String questId, boolean pinned) {
        QuestService.update(player, view -> view.setPinned(questId, pinned));
    }

    public static void setObjectiveProgress(
            PlayerRef player, String questId, String objectiveId, int current) {
        QuestService.update(
                player, view -> view.setObjectiveProgress(questId, objectiveId, current));
    }

    public static void setObjectiveCompleted(
            PlayerRef player, String questId, String objectiveId, boolean completed) {
        QuestService.update(
                player, view -> view.setObjectiveCompleted(questId, objectiveId, completed));
    }

    public static void setMaxVisibleQuests(PlayerRef player, int maxVisible) {
        if (maxVisible <= 0) {
            throw new IllegalArgumentException("Max visible quests must be positive");
        }
        QuestService.update(player, view -> view.withMaxVisible(maxVisible));
    }

    public static void setHudVisible(PlayerRef player, boolean visible) {
        QuestService.setHudVisible(player, visible);
    }

    public static boolean isHudVisible(PlayerRef player) {
        return QuestService.isHudVisible(player);
    }

    public static boolean toggleHud(PlayerRef player) {
        return QuestService.toggleHud(player);
    }

    public static boolean openJournal(PlayerRef player) {
        return QuestService.openJournal(player);
    }

    public static void closeJournal(PlayerRef player) {
        QuestService.closeJournal(player);
    }

    public static boolean toggleJournal(PlayerRef player) {
        return QuestService.toggleJournal(player);
    }
}
