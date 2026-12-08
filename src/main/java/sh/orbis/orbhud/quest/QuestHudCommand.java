package sh.orbis.orbhud.quest;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import javax.annotation.Nonnull;
import sh.orbis.orbhud.api.OrbQuestTracker;

public final class QuestHudCommand extends AbstractPlayerCommand {
    public QuestHudCommand() {
        super("quests", "Toggle, show, or hide the quest HUD.");
        requireNoPermission();
        addSubCommand(new ShowSubCommand());
        addSubCommand(new HideSubCommand());
        addSubCommand(new JournalSubCommand());
    }

    @Override
    protected void execute(
            @Nonnull CommandContext context,
            @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref,
            @Nonnull PlayerRef playerRef,
            @Nonnull World world) {
        if (OrbQuestTracker.isHudVisible(playerRef)) {
            OrbQuestTracker.setHudVisible(playerRef, false);
            context.sendMessage(Message.raw("Quest HUD hidden."));
            return;
        }
        ensureSampleQuestsIfEmpty(playerRef);
        OrbQuestTracker.setHudVisible(playerRef, true);
        context.sendMessage(Message.raw("Quest HUD shown."));
    }

    private static void ensureSampleQuestsIfEmpty(PlayerRef playerRef) {
        if (OrbQuestTracker.getQuests(playerRef).isEmpty()) {
            OrbQuestTracker.setQuests(playerRef, QuestService.sampleQuests());
        }
    }

    private static final class ShowSubCommand extends AbstractPlayerCommand {
        private ShowSubCommand() {
            super("show", "Show the quest HUD.");
            requireNoPermission();
        }

        @Override
        protected void execute(
                @Nonnull CommandContext context,
                @Nonnull Store<EntityStore> store,
                @Nonnull Ref<EntityStore> ref,
                @Nonnull PlayerRef playerRef,
                @Nonnull World world) {
            ensureSampleQuestsIfEmpty(playerRef);
            OrbQuestTracker.setHudVisible(playerRef, true);
            context.sendMessage(Message.raw("Quest HUD shown."));
        }
    }

    private static final class HideSubCommand extends AbstractPlayerCommand {
        private HideSubCommand() {
            super("hide", "Hide the quest HUD.");
            requireNoPermission();
        }

        @Override
        protected void execute(
                @Nonnull CommandContext context,
                @Nonnull Store<EntityStore> store,
                @Nonnull Ref<EntityStore> ref,
                @Nonnull PlayerRef playerRef,
                @Nonnull World world) {
            OrbQuestTracker.setHudVisible(playerRef, false);
            context.sendMessage(Message.raw("Quest HUD hidden."));
        }
    }

    private static final class JournalSubCommand extends AbstractPlayerCommand {
        private JournalSubCommand() {
            super("journal", "Open or close the quest journal.");
            requireNoPermission();
        }

        @Override
        protected void execute(
                @Nonnull CommandContext context,
                @Nonnull Store<EntityStore> store,
                @Nonnull Ref<EntityStore> ref,
                @Nonnull PlayerRef playerRef,
                @Nonnull World world) {
            QuestService.toggleJournal(ref, store, playerRef);
        }
    }
}
