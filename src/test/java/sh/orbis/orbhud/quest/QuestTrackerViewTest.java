package sh.orbis.orbhud.quest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.codec.util.RawJsonReader;
import com.hypixel.hytale.protocol.InputKey;
import com.hypixel.hytale.server.core.asset.type.inputaction.InputActionDefinition;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import org.bson.BsonDocument;
import org.bson.BsonValue;
import org.junit.jupiter.api.Test;
import sh.orbis.orbhud.OrbHudPlugin;
import sh.orbis.orbhud.api.QuestEntry;
import sh.orbis.orbhud.api.QuestObjective;
import sh.orbis.orbhud.api.QuestType;

class QuestTrackerViewTest {
    @Test
    void validatesObjectivesAndTracksProgressCompletion() {
        assertThrows(IllegalArgumentException.class, () -> QuestObjective.of("  ", "Talk"));
        assertThrows(IllegalArgumentException.class, () -> QuestObjective.progress("o1", "Ore", 0, 0));

        QuestObjective gather = QuestObjective.progress("ore", "Collect Iron Ore", 3, 8);
        assertEquals("3/8", gather.progressText());
        assertFalse(gather.completed());

        QuestObjective done = gather.withProgress(10);
        assertEquals(8, done.current());
        assertEquals("8/8", done.progressText());
        assertTrue(done.completed());

        QuestObjective talk = QuestObjective.of("talk", "Speak with the Harbor Master");
        assertEquals("", talk.progressText());
        assertFalse(talk.completed());
        assertTrue(talk.withCompleted(true).completed());
    }

    @Test
    void sortsPinnedThenTypePriorityAndRespectsMaxVisible() {
        QuestEntry side =
                QuestEntry.side("q-side", "Lost Lantern", List.of(QuestObjective.of("o1", "Search the dock")));
        QuestEntry main =
                QuestEntry.main("q-main", "The Iron Tide", List.of(QuestObjective.of("o1", "Report to the Captain")));
        QuestEntry bounty =
                QuestEntry.bounty("q-bounty", "Harbor Rats", List.of(QuestObjective.progress("o1", "Clear crates", 2, 5)))
                        .withPinned(true);
        QuestEntry event =
                QuestEntry.event("q-event", "Storm Surge", List.of(QuestObjective.progress("o1", "Secure moorings", 1, 3)));

        QuestTrackerView view =
                QuestTrackerView.EMPTY
                        .withQuests(List.of(side, main, bounty, event))
                        .withMaxVisible(3);

        assertEquals(
                List.of("q-bounty", "q-main", "q-event"),
                view.visibleQuests().stream().map(QuestEntry::id).toList());
        assertEquals(1, view.hiddenTrackedCount());

        QuestTrackerView untracked = view.setTracked("q-main", false);
        assertEquals(
                List.of("q-bounty", "q-event", "q-side"),
                untracked.visibleQuests().stream().map(QuestEntry::id).toList());
        assertEquals(0, untracked.hiddenTrackedCount());
    }

    @Test
    void rendersFloatingTrackerWithAllQuestTypeIconsAndNoSolidBackground() throws Exception {
        for (String asset :
                List.of(
                        "QuestTracker.ui",
                        "QuestTrackerHeader.ui",
                        "QuestObjectiveRow.ui",
                        "QuestJournal.ui",
                        "QuestJournalHeader.ui",
                        "QuestJournalObjective.ui",
                        "IconObjOpen.png",
                        "IconObjDone.png",
                        "QuestRule.png")) {
            assertNotNull(
                    getClass().getResource("/Common/UI/Custom/OrbHud/" + asset),
                    "Missing quest UI asset: " + asset);
        }

        for (QuestType type : QuestType.values()) {
            assertNotNull(
                    getClass().getResource("/Common/" + type.iconAssetPath()),
                    "Missing default icon for " + type + ": " + type.iconAssetPath());
        }

        try (var stream =
                getClass().getResourceAsStream("/Common/UI/Custom/OrbHud/QuestTracker.ui")) {
            assertNotNull(stream);
            String uiText = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            assertFalse(uiText.contains("CardBackground.png"));
            assertFalse(uiText.contains("QuestScrim.png"));
        }

        QuestEntry main =
                QuestEntry.main(
                                "main-1",
                                "The Harbor Charter",
                                List.of(
                                        QuestObjective.of("o1", "Meet the Harbor Master", true),
                                        QuestObjective.progress("o2", "Gather Oak Timber", 4, 10)))
                        .withSubtitle("Old Quay")
                        .withPinned(true);

        QuestEntry combat =
                QuestEntry.combat(
                                "combat-1",
                                "Clear the Sea Caves",
                                List.of(QuestObjective.progress("o1", "Defeat Raiders", 3, 3)))
                        .withIcon("UI/Custom/OrbHud/IconQuestExplore.png");

        QuestTrackerView view = QuestTrackerView.EMPTY.withQuests(List.of(main, combat));
        var commands = new UICommandBuilder();
        view.appendTo(commands);

        assertEquals("OrbHud/QuestTracker.ui", commands.getCommands()[0].text);

        assertFalse(valueAt(commands, "#QuestRows[0] #Divider.Visible").asBoolean().getValue());
        assertEquals(
                QuestType.MAIN.iconAssetPath(),
                valueAt(commands, "#QuestRows[0] #Icon.AssetPath").asString().getValue());
        assertTrue(valueAt(commands, "#QuestRows[0] #PinnedTag.Visible").asBoolean().getValue());
        assertEquals(
                "Old Quay",
                valueAt(commands, "#QuestRows[0] #Subtitle.Text").asString().getValue());

        assertTrue(valueAt(commands, "#QuestRows[1] #IconDone.Visible").asBoolean().getValue());
        assertEquals(
                "Meet the Harbor Master",
                valueAt(commands, "#QuestRows[1] #TextDone.Text").asString().getValue());

        assertTrue(valueAt(commands, "#QuestRows[2] #IconOpen.Visible").asBoolean().getValue());
        assertEquals(
                "Gather Oak Timber",
                valueAt(commands, "#QuestRows[2] #TextActive.Text").asString().getValue());
        assertEquals(
                "4/10",
                valueAt(commands, "#QuestRows[2] #ProgressActive.Text").asString().getValue());

        assertTrue(valueAt(commands, "#QuestRows[3] #Divider.Visible").asBoolean().getValue());
        assertEquals(
                "UI/Custom/OrbHud/IconQuestExplore.png",
                valueAt(commands, "#QuestRows[3] #Icon.AssetPath").asString().getValue());

        assertTrue(valueAt(commands, "#QuestRows[4] #IconDone.Visible").asBoolean().getValue());
        assertEquals(
                "3/3",
                valueAt(commands, "#QuestRows[4] #ProgressDone.Text").asString().getValue());
    }

    @Test
    void mutatesSingleQuestObjectivesInPlace() {
        QuestEntry quest =
                QuestEntry.gather(
                        "q1",
                        "Blacksmith's Favor",
                        List.of(QuestObjective.progress("ore", "Mine Iron", 1, 5)));

        QuestTrackerView view = QuestTrackerView.EMPTY.upsertQuest(quest);
        QuestTrackerView progressed = view.setObjectiveProgress("q1", "ore", 5);
        assertTrue(progressed.quests().getFirst().isCompleted());
        assertEquals(QuestType.GATHER, progressed.quests().getFirst().type());

        QuestTrackerView removed = progressed.removeQuest("q1");
        assertFalse(removed.hasVisibleQuests());
    }

    @Test
    void registersQuestHudCommandWithSubcommands() {
        QuestHudCommand command = new QuestHudCommand();
        assertEquals("quests", command.getName());
        assertNotNull(command.getSubCommand("show"));
        assertNotNull(command.getSubCommand("hide"));
        assertNotNull(command.getSubCommand("journal"));
    }

    @Test
    void questJournalInputActionAndTranslationsAreValid() throws Exception {
        String assetPath = "/Server/InputActions/" + OrbHudPlugin.ACTION_TOGGLE_QUESTS + ".json";
        try (var stream = getClass().getResourceAsStream(assetPath)) {
            assertNotNull(stream, "Missing input action asset: " + assetPath);
            String json = new String(stream.readAllBytes(), StandardCharsets.UTF_8);

            ExtraInfo extraInfo = new ExtraInfo();
            InputActionDefinition def =
                    InputActionDefinition.CODEC.decodeJson(
                            new RawJsonReader(json.toCharArray()), extraInfo);
            assertNotNull(def);
            assertFalse(extraInfo.getValidationResults().hasFailed());
            assertEquals("server.orbhud.toggleQuests.name", def.getName());
            assertEquals("server.orbhud.toggleQuests.description", def.getDescription());
            assertEquals(InputKey.J, def.getKeycode());
            assertNull(def.getScancode());
        }

        try (var langStream = getClass().getResourceAsStream("/Server/Languages/en-US/server.lang")) {
            assertNotNull(langStream);
            String lang =
                    new String(
                            new InputStreamReader(langStream, StandardCharsets.UTF_8)
                                    .readAllAsString()
                                    .getBytes(StandardCharsets.UTF_8),
                            StandardCharsets.UTF_8);
            assertTrue(lang.contains("orbhud.toggleQuests.name ="));
            assertTrue(lang.contains("orbhud.toggleQuests.description ="));
        }
    }

    private static BsonValue valueAt(UICommandBuilder commands, String selector) {
        return Arrays.stream(commands.getCommands())
                .filter(command -> selector.equals(command.selector))
                .map(command -> BsonDocument.parse(command.data).get("0"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing selector: " + selector));
    }
}
