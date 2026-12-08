package sh.orbis.orbhud.quest;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.List;
import sh.orbis.orbhud.api.QuestEntry;
import sh.orbis.orbhud.api.QuestObjective;
import sh.orbis.orbhud.api.QuestType.JournalGroup;

public final class QuestJournalPage extends InteractiveCustomUIPage<QuestJournalPage.Action> {
    enum Filter {
        ALL(null),
        MAIN(JournalGroup.MAIN),
        SIDE(JournalGroup.SIDE),
        BOUNTY(JournalGroup.BOUNTY),
        EVENT(JournalGroup.EVENT);

        final JournalGroup group;

        Filter(JournalGroup group) {
            this.group = group;
        }
    }

    private QuestTrackerView view;
    private Filter filter = Filter.ALL;
    private boolean dismissed;
    private Ref<EntityStore> activeRef;

    public QuestJournalPage(PlayerRef playerRef, QuestTrackerView initialView) {
        super(playerRef, CustomPageLifetime.CanDismiss, Action.CODEC);
        this.view = initialView == null ? QuestTrackerView.EMPTY : initialView;
    }

    @Override
    public void build(
            Ref<EntityStore> ref,
            UICommandBuilder commands,
            UIEventBuilder events,
            Store<EntityStore> store) {
        this.activeRef = ref;
        this.dismissed = false;

        commands.append("OrbHud/QuestJournal.ui");

        bind(events, "#CloseButton", "close", null);
        bind(events, "#TabAll", "tab", "all");
        bind(events, "#TabAllActive", "tab", "all");
        bind(events, "#TabMain", "tab", "main");
        bind(events, "#TabMainActive", "tab", "main");
        bind(events, "#TabSide", "tab", "side");
        bind(events, "#TabSideActive", "tab", "side");
        bind(events, "#TabBounty", "tab", "bounty");
        bind(events, "#TabBountyActive", "tab", "bounty");
        bind(events, "#TabEvent", "tab", "event");
        bind(events, "#TabEventActive", "tab", "event");

        renderJournal(commands, events, false);
    }

    @Override
    public void handleDataEvent(Ref<EntityStore> ref, Store<EntityStore> store, Action data) {
        if (dismissed || data == null || data.action == null) {
            return;
        }

        switch (data.action) {
            case "close" -> close();
            case "tab" -> {
                Filter next = parseFilter(data.value);
                if (next != null && next != filter) {
                    filter = next;
                    sendContentRefresh();
                }
            }
            case "pin" -> QuestService.togglePinned(playerRef, data.value);
            case "track" -> QuestService.toggleTracked(playerRef, data.value);
            default -> {}
        }
    }

    @Override
    public void onDismiss(Ref<EntityStore> ref, Store<EntityStore> store) {
        dismissed = true;
        QuestService.onJournalDismissed(playerRef);
    }

    void refresh(QuestTrackerView nextView) {
        if (dismissed || activeRef == null || !activeRef.isValid()) {
            return;
        }
        this.view = nextView == null ? QuestTrackerView.EMPTY : nextView;
        sendContentRefresh();
    }

    private void sendContentRefresh() {
        UICommandBuilder commands = new UICommandBuilder();
        UIEventBuilder events = new UIEventBuilder();
        renderJournal(commands, events, true);
        sendUpdate(commands, events, false);
    }

    private void renderJournal(
            UICommandBuilder commands, UIEventBuilder events, boolean clearExisting) {
        List<QuestEntry> all = view.quests();
        long mainCount = countGroup(all, JournalGroup.MAIN);
        long sideCount = countGroup(all, JournalGroup.SIDE);
        long bountyCount = countGroup(all, JournalGroup.BOUNTY);
        long eventCount = countGroup(all, JournalGroup.EVENT);
        int trackedCount = view.trackedQuests().size();

        commands.set("#TrackedCount.Text", trackedCount + " tracked");
        setTab(commands, "#TabAll", "#TabAllActive", formatTab("ALL", all.size()), filter == Filter.ALL);
        setTab(commands, "#TabMain", "#TabMainActive", formatTab("MAIN", mainCount), filter == Filter.MAIN);
        setTab(commands, "#TabSide", "#TabSideActive", formatTab("SIDE", sideCount), filter == Filter.SIDE);
        setTab(commands, "#TabBounty", "#TabBountyActive", formatTab("BOUNTY", bountyCount), filter == Filter.BOUNTY);
        setTab(commands, "#TabEvent", "#TabEventActive", formatTab("EVENTS", eventCount), filter == Filter.EVENT);

        List<QuestEntry> visible = filteredQuests();
        commands.set("#EmptyState.Visible", visible.isEmpty());
        commands.set("#EmptyState.Text", emptyMessage(filter));
        commands.set("#SummaryLabel.Text", summaryText(visible.size(), trackedCount));

        if (clearExisting) {
            commands.clear("#JournalRows");
        }

        int rowIndex = 0;
        for (QuestEntry quest : visible) {
            commands.append("#JournalRows", "OrbHud/QuestJournalHeader.ui");
            String header = "#JournalRows[" + rowIndex++ + "]";

            QuestTrackerView.applyJournalHeaderVisuals(commands, header, quest);
            commands.set(header + " #Title.Text", quest.title());
            commands.set(header + " #Meta.Text", formatMeta(quest));

            commands.set(header + " #PinButton.Visible", !quest.pinned());
            commands.set(header + " #PinButtonActive.Visible", quest.pinned());
            commands.set(header + " #TrackButton.Visible", !quest.tracked());
            commands.set(header + " #TrackButtonActive.Visible", quest.tracked());

            bind(events, header + " #PinButton", "pin", quest.id());
            bind(events, header + " #PinButtonActive", "pin", quest.id());
            bind(events, header + " #TrackButton", "track", quest.id());
            bind(events, header + " #TrackButtonActive", "track", quest.id());

            for (QuestObjective objective : quest.objectives()) {
                commands.append("#JournalRows", "OrbHud/QuestJournalObjective.ui");
                String row = "#JournalRows[" + rowIndex++ + "]";
                QuestTrackerView.applyObjectiveRow(commands, row, objective);
            }
        }
    }

    private List<QuestEntry> filteredQuests() {
        if (filter.group == null) {
            return view.quests();
        }
        return view.quests().stream().filter(q -> q.type().journalGroup() == filter.group).toList();
    }

    private static long countGroup(List<QuestEntry> quests, JournalGroup group) {
        return quests.stream().filter(q -> q.type().journalGroup() == group).count();
    }

    private static void setTab(
            UICommandBuilder commands,
            String inactiveSelector,
            String activeSelector,
            String label,
            boolean active) {
        commands.set(inactiveSelector + ".Text", label);
        commands.set(activeSelector + ".Text", label);
        commands.set(inactiveSelector + ".Visible", !active);
        commands.set(activeSelector + ".Visible", active);
    }

    private static String formatTab(String name, long count) {
        return count > 0 ? name + " (" + count + ")" : name;
    }

    private static String formatMeta(QuestEntry quest) {
        String prefix = quest.type().displayName();
        if (!quest.subtitle().isEmpty()) {
            return prefix + " · " + quest.subtitle();
        }
        long done = quest.objectives().stream().filter(QuestObjective::completed).count();
        int total = quest.objectives().size();
        return total > 0 ? prefix + " · " + done + "/" + total + " objectives" : prefix;
    }

    private static String emptyMessage(Filter filter) {
        return switch (filter) {
            case ALL -> "No active quests.";
            case MAIN -> "No main quests.";
            case SIDE -> "No side quests.";
            case BOUNTY -> "No active bounties.";
            case EVENT -> "No active world events.";
        };
    }

    private static String summaryText(int shown, int tracked) {
        if (shown == 0) {
            return "No quests in this view";
        }
        String countLabel = shown == 1 ? "1 quest" : shown + " quests";
        return countLabel + " · " + tracked + " on HUD";
    }

    private static Filter parseFilter(String value) {
        if (value == null) return null;
        return switch (value) {
            case "all" -> Filter.ALL;
            case "main" -> Filter.MAIN;
            case "side" -> Filter.SIDE;
            case "bounty" -> Filter.BOUNTY;
            case "event" -> Filter.EVENT;
            default -> null;
        };
    }

    private static void bind(UIEventBuilder events, String selector, String action, String value) {
        EventData data = EventData.of("Action", action);
        if (value != null) {
            data.append("Value", value);
        }
        events.addEventBinding(CustomUIEventBindingType.Activating, selector, data, false);
    }

    public static final class Action {
        public static final BuilderCodec<Action> CODEC =
                BuilderCodec.builder(Action.class, Action::new)
                        .append(
                                new KeyedCodec<>("Action", Codec.STRING),
                                (d, v) -> d.action = v,
                                d -> d.action)
                        .add()
                        .append(
                                new KeyedCodec<>("Value", Codec.STRING),
                                (d, v) -> d.value = v,
                                d -> d.value)
                        .add()
                        .build();

        private String action;
        private String value;
    }
}
