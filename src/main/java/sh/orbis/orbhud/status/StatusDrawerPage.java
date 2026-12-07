package sh.orbis.orbhud.status;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.ui.Anchor;
import com.hypixel.hytale.server.core.ui.Value;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.List;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import sh.orbis.orbhud.api.InboxEntry;
import sh.orbis.orbhud.api.StatusField;
import sh.orbis.orbhud.status.StatusBarView.ResolvedField;

public final class StatusDrawerPage extends InteractiveCustomUIPage<StatusDrawerPage.Action> {
    static final int TOP_MARGIN = 8;
    static final int RIGHT_MARGIN = 8;
    static final int COLLAPSED_WIDTH = 256;
    static final int EXPANDED_WIDTH = 368;
    static final int CUSTOM_FIELD_WIDTH_STEP = 90;
    static final int COLLAPSED_HEIGHT = 64;
    static final int EXPANDED_HEIGHT = 404;
    static final int ANIMATION_STEPS = 5;
    static final long ANIMATION_INTERVAL_MS = 24L;

    enum Filter {
        ALL(null),
        MAIL(InboxEntry.Kind.MAIL),
        NOTICES(InboxEntry.Kind.NOTICE);

        final InboxEntry.Kind kind;

        Filter(InboxEntry.Kind kind) {
            this.kind = kind;
        }
    }

    private StatusBarView view;
    private List<StatusField> definitions;
    private List<ResolvedField> renderedFields;
    private Filter filter = Filter.ALL;
    private boolean expanded;
    private boolean dismissed;
    private ScheduledFuture<?> animationTask;
    private Ref<EntityStore> activeRef;

    public StatusDrawerPage(PlayerRef playerRef, StatusBarView initialView) {
        this(playerRef, initialView, List.of());
    }

    public StatusDrawerPage(
            PlayerRef playerRef, StatusBarView initialView, List<StatusField> initialDefinitions) {
        super(playerRef, CustomPageLifetime.CanDismiss, Action.CODEC);
        this.view = initialView == null ? StatusBarView.EMPTY : initialView;
        this.definitions = initialDefinitions == null ? List.of() : List.copyOf(initialDefinitions);
        this.renderedFields = this.view.resolveFields(this.definitions);
    }

    @Override
    public void build(
            Ref<EntityStore> ref,
            UICommandBuilder commands,
            UIEventBuilder events,
            Store<EntityStore> store) {
        this.activeRef = ref;
        this.dismissed = false;
        this.expanded = false;
        this.renderedFields = view.resolveFields(definitions);

        commands.append("OrbHud/StatusDrawer.ui");
        commands.setObject("#OrbStatusDrawer.Anchor", frameAnchor(0, renderedFields.size()));
        commands.set("#DrawerBody.Visible", false);
        view.apply(commands, definitions, null);

        bind(events, "#CloseButton", "close", null);
        bind(events, "#TabAll", "tab", "all");
        bind(events, "#TabAllActive", "tab", "all");
        bind(events, "#TabMail", "tab", "mail");
        bind(events, "#TabMailActive", "tab", "mail");
        bind(events, "#TabNotices", "tab", "notices");
        bind(events, "#TabNoticesActive", "tab", "notices");
        bind(events, "#MarkAllRead", "mark_all_read", null);

        renderDrawerContent(commands, events, false);
        startExpandAnimation(ref, store);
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
            case "read" -> StatusBarService.markRead(playerRef, data.value);
            case "dismiss" -> StatusBarService.dismissEntry(playerRef, data.value);
            case "mark_all_read" -> StatusBarService.markAllRead(playerRef, filter.kind);
            default -> {}
        }
    }

    @Override
    public void onDismiss(Ref<EntityStore> ref, Store<EntityStore> store) {
        dismissed = true;
        cancelAnimation();
        StatusBarService.onDrawerDismissed(playerRef, this);
    }

    void refresh(StatusBarView nextView, List<StatusField> nextDefinitions) {
        if (dismissed || activeRef == null || !activeRef.isValid()) {
            return;
        }
        this.view = nextView == null ? StatusBarView.EMPTY : nextView;
        this.definitions = nextDefinitions == null ? List.of() : List.copyOf(nextDefinitions);
        sendContentRefresh();
    }

    void cancelAnimation() {
        ScheduledFuture<?> task = animationTask;
        if (task != null) {
            task.cancel(false);
            animationTask = null;
        }
    }

    static Anchor frameAnchor(int step) {
        return frameAnchor(step, 0);
    }

    static Anchor frameAnchor(int step, int customFieldCount) {
        int extra = Math.max(0, customFieldCount);
        int collapsedWidth = COLLAPSED_WIDTH + extra * CUSTOM_FIELD_WIDTH_STEP;
        int expandedWidth =
                extra == 0
                        ? EXPANDED_WIDTH
                        : Math.max(EXPANDED_WIDTH, 290 + extra * CUSTOM_FIELD_WIDTH_STEP);

        int clamped = Math.max(0, Math.min(ANIMATION_STEPS, step));
        double t = (double) clamped / ANIMATION_STEPS;
        double eased = 1.0 - Math.pow(1.0 - t, 3);
        int width = (int) Math.round(collapsedWidth + (expandedWidth - collapsedWidth) * eased);
        int height =
                (int) Math.round(COLLAPSED_HEIGHT + (EXPANDED_HEIGHT - COLLAPSED_HEIGHT) * eased);

        Anchor anchor = new Anchor();
        anchor.setTop(Value.of(TOP_MARGIN));
        anchor.setRight(Value.of(RIGHT_MARGIN));
        anchor.setWidth(Value.of(width));
        anchor.setHeight(Value.of(height));
        return anchor;
    }

    private void startExpandAnimation(Ref<EntityStore> ref, Store<EntityStore> store) {
        cancelAnimation();

        World world = store.getExternalData().getWorld();
        HytaleServer server = HytaleServer.get();
        if (world == null || server == null) {
            expanded = true;
            UICommandBuilder commands = new UICommandBuilder();
            commands.setObject(
                    "#OrbStatusDrawer.Anchor", frameAnchor(ANIMATION_STEPS, renderedFields.size()));
            commands.set("#DrawerBody.Visible", true);
            sendUpdate(commands);
            return;
        }

        AtomicInteger step = new AtomicInteger(0);
        animationTask =
                server.getTaskScheduler()
                        .scheduleAtFixedRate(
                                () -> {
                                    int current = step.incrementAndGet();
                                    world.execute(() -> advanceAnimation(ref, store, current));
                                },
                                ANIMATION_INTERVAL_MS,
                                ANIMATION_INTERVAL_MS,
                                TimeUnit.MILLISECONDS);
    }

    private void advanceAnimation(Ref<EntityStore> ref, Store<EntityStore> store, int step) {
        if (dismissed || !ref.isValid()) {
            cancelAnimation();
            return;
        }

        Player player = store.getComponent(ref, Player.getComponentType());
        if (player == null || player.getPageManager().getCustomPage() != this) {
            cancelAnimation();
            return;
        }

        UICommandBuilder commands = new UICommandBuilder();
        commands.setObject("#OrbStatusDrawer.Anchor", frameAnchor(step, renderedFields.size()));
        if (step >= ANIMATION_STEPS) {
            expanded = true;
            commands.set("#DrawerBody.Visible", true);
            cancelAnimation();
        }
        sendUpdate(commands);
    }

    private void sendContentRefresh() {
        UICommandBuilder commands = new UICommandBuilder();
        UIEventBuilder events = new UIEventBuilder();
        List<ResolvedField> previousResolved = renderedFields;
        List<ResolvedField> nextResolved = view.resolveFields(definitions);
        this.renderedFields = nextResolved;

        view.apply(commands, definitions, previousResolved);
        if (expanded) {
            if (nextResolved.size() != previousResolved.size()) {
                commands.setObject(
                        "#OrbStatusDrawer.Anchor",
                        frameAnchor(ANIMATION_STEPS, nextResolved.size()));
            }
            commands.set("#DrawerBody.Visible", true);
        }
        renderDrawerContent(commands, events, true);
        sendUpdate(commands, events, false);
    }

    private void renderDrawerContent(
            UICommandBuilder commands, UIEventBuilder events, boolean clearExisting) {
        long unreadAll = view.entries().stream().filter(entry -> !entry.read()).count();
        long unreadMail =
                view.entries().stream()
                        .filter(entry -> entry.kind() == InboxEntry.Kind.MAIL && !entry.read())
                        .count();
        long unreadNotices =
                view.entries().stream()
                        .filter(entry -> entry.kind() == InboxEntry.Kind.NOTICE && !entry.read())
                        .count();

        String allLabel = formatTabLabel("ALL", unreadAll);
        String mailLabel = formatTabLabel("MAIL", unreadMail);
        String noticesLabel = formatTabLabel("NOTICES", unreadNotices);

        commands.set("#TabAll.Text", allLabel);
        commands.set("#TabAllActive.Text", allLabel);
        commands.set("#TabMail.Text", mailLabel);
        commands.set("#TabMailActive.Text", mailLabel);
        commands.set("#TabNotices.Text", noticesLabel);
        commands.set("#TabNoticesActive.Text", noticesLabel);

        commands.set("#TabAll.Visible", filter != Filter.ALL);
        commands.set("#TabAllActive.Visible", filter == Filter.ALL);
        commands.set("#TabMail.Visible", filter != Filter.MAIL);
        commands.set("#TabMailActive.Visible", filter == Filter.MAIL);
        commands.set("#TabNotices.Visible", filter != Filter.NOTICES);
        commands.set("#TabNoticesActive.Visible", filter == Filter.NOTICES);

        List<InboxEntry> visible = filteredEntries();
        long unreadInTab = visible.stream().filter(entry -> !entry.read()).count();

        commands.set("#MarkAllRead.Visible", unreadInTab > 0);
        commands.set("#EmptyState.Visible", visible.isEmpty());
        commands.set("#EmptyState.Text", emptyMessage(filter));
        commands.set("#SummaryLabel.Text", summaryText(visible.size(), unreadInTab));

        if (clearExisting) {
            commands.clear("#InboxList");
        }

        for (int i = 0; i < visible.size(); i++) {
            InboxEntry entry = visible.get(i);
            commands.append("#InboxList", "OrbHud/InboxRow.ui");
            String row = "#InboxList[" + i + "]";

            boolean isMail = entry.kind() == InboxEntry.Kind.MAIL;
            boolean unread = !entry.read();

            commands.set(row + " #ReadButtonUnread.Visible", unread);
            commands.set(row + " #ReadButtonRead.Visible", !unread);
            commands.set(row + " #MailIcon.Visible", isMail);
            commands.set(row + " #NoticeIcon.Visible", !isMail);

            commands.set(row + " #TitleUnread.Visible", unread);
            commands.set(row + " #TitleUnread.Text", entry.title());
            commands.set(row + " #TitleRead.Visible", !unread);
            commands.set(row + " #TitleRead.Text", entry.title());

            commands.set(row + " #Timestamp.Text", entry.timestamp());
            commands.set(row + " #Sender.Visible", !entry.sender().isBlank());
            commands.set(row + " #Sender.Text", entry.sender());
            commands.set(row + " #Body.Text", entry.body());

            bind(events, row + " #ReadButtonUnread", "read", entry.id());
            bind(events, row + " #ReadButtonRead", "read", entry.id());
            bind(events, row + " #DismissButton", "dismiss", entry.id());
        }
    }

    private static String formatTabLabel(String label, long unread) {
        return unread > 0 ? label + " (" + unread + ")" : label;
    }

    private List<InboxEntry> filteredEntries() {
        if (filter.kind == null) {
            return view.entries();
        }
        return view.entries().stream().filter(entry -> entry.kind() == filter.kind).toList();
    }

    private static String emptyMessage(Filter filter) {
        return switch (filter) {
            case ALL -> "No mail or notifications.";
            case MAIL -> "No mail messages.";
            case NOTICES -> "No notifications.";
        };
    }

    private static String summaryText(int total, long unread) {
        if (total == 0) {
            return "All caught up";
        }
        if (unread == 0) {
            return total == 1 ? "1 item" : total + " items";
        }
        return unread + " unread of " + total;
    }

    private static Filter parseFilter(String value) {
        if (value == null) return null;
        return switch (value) {
            case "all" -> Filter.ALL;
            case "mail" -> Filter.MAIL;
            case "notices" -> Filter.NOTICES;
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
