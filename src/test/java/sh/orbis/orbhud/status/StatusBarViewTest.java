package sh.orbis.orbhud.status;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.codec.util.RawJsonReader;
import com.hypixel.hytale.protocol.InputKey;
import com.hypixel.hytale.protocol.packets.interface_.CustomUICommandType;
import com.hypixel.hytale.server.core.asset.type.inputaction.InputActionDefinition;
import com.hypixel.hytale.server.core.ui.Anchor;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.bson.BsonDocument;
import org.bson.BsonValue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import sh.orbis.orbhud.OrbHudPlugin;
import sh.orbis.orbhud.api.InboxEntry;
import sh.orbis.orbhud.api.OrbStatusBar;
import sh.orbis.orbhud.api.StatusField;
import sh.orbis.orbhud.api.StatusFieldRegistration;
import sh.orbis.orbhud.status.StatusBarView.Balances;
import sh.orbis.orbhud.status.StatusBarView.ResolvedField;

class StatusBarViewTest {
    @AfterEach
    void resetRegisteredFields() {
        StatusBarService.clearRegisteredFields();
    }
    @Test
    void clearingBalancesPreservesMailAndNotices() {
        var view = StatusBarView.EMPTY.withBalances(new Balances(120, 450)).withMail(2).withNotices(1);
        var updated = view.withBalances(null).withMail(0);

        assertEquals(new Balances(120, 450), view.balances());
        assertEquals(new StatusBarView(null, 0, 1), updated);
        assertTrue(updated.withMail(null).withNotices(null).isEmpty());
    }

    @Test
    void formatsAmountsAndTogglesUnreadBadges() {
        var commands = new UICommandBuilder();
        StatusBarView.EMPTY
                .withBalances(new Balances(248, 3600))
                .withMail(0)
                .withNotices(125)
                .appendTo(commands);

        String assetPath = commands.getCommands()[0].text;
        assertEquals("OrbHud/StatusBar.ui", assetPath);
        assertNotNull(getClass().getResource("/Common/UI/Custom/" + assetPath));
        assertTrue(valueAt(commands, "#OrbCash.Visible").asBoolean().getValue());
        assertEquals("248", valueAt(commands, "#OrbCash #Value.Text").asString().getValue());
        assertTrue(valueAt(commands, "#OrbBank.Visible").asBoolean().getValue());
        assertEquals("3,600", valueAt(commands, "#OrbBank #Value.Text").asString().getValue());

        assertTrue(valueAt(commands, "#OrbMail.Visible").asBoolean().getValue());
        assertFalse(valueAt(commands, "#OrbMail #Badge.Visible").asBoolean().getValue());
        assertEquals("", valueAt(commands, "#OrbMail #Badge #Value.Text").asString().getValue());

        assertTrue(valueAt(commands, "#OrbNotices.Visible").asBoolean().getValue());
        assertTrue(valueAt(commands, "#OrbNotices #Badge.Visible").asBoolean().getValue());
        assertEquals("99+", valueAt(commands, "#OrbNotices #Badge #Value.Text").asString().getValue());
    }

    @Test
    void defaultViewShowsCleanEmptyInboxWithoutSampleData() {
        var view = StatusBarView.DEFAULT;
        assertNull(view.balances());
        assertEquals(0, view.mail());
        assertEquals(0, view.notices());
        assertTrue(view.entries().isEmpty());

        var commands = new UICommandBuilder();
        view.appendTo(commands);
        assertFalse(valueAt(commands, "#OrbCash.Visible").asBoolean().getValue());
        assertFalse(valueAt(commands, "#OrbBank.Visible").asBoolean().getValue());
        assertTrue(valueAt(commands, "#OrbMail.Visible").asBoolean().getValue());
        assertFalse(valueAt(commands, "#OrbMail #Badge.Visible").asBoolean().getValue());
        assertTrue(valueAt(commands, "#OrbNotices.Visible").asBoolean().getValue());
        assertFalse(valueAt(commands, "#OrbNotices #Badge.Visible").asBoolean().getValue());
    }

    @Test
    void inboxMutationsKeepUnreadCountsInSync() {
        InboxEntry m1 = InboxEntry.mail("m1", "Contract", "Sign at the quay.", "Dockmaster", "2m");
        InboxEntry m2 = InboxEntry.mail("m2", "Parcel", "Delivered.", "Post", "10m");
        InboxEntry n1 = InboxEntry.notice("n1", "Storm", "Seek shelter.", "Harbor", "now");

        var view = StatusBarView.EMPTY.withEntries(List.of(m1, m2, n1));
        assertEquals(2, view.mail());
        assertEquals(1, view.notices());

        view = view.markRead("m1");
        assertEquals(1, view.mail());
        assertEquals(1, view.notices());

        view = view.markAllRead(InboxEntry.Kind.MAIL);
        assertEquals(0, view.mail());
        assertEquals(1, view.notices());

        view = view.removeEntry("n1");
        assertEquals(0, view.mail());
        assertNull(view.notices());

        InboxEntry n2 = InboxEntry.notice("n2", "Market", "Open now.", "Guild", "1m");
        view = view.addEntry(n2);
        assertEquals(1, view.notices());
        assertEquals("n2", view.entries().getFirst().id());
    }

    @Test
    void drawerExpandAnimationScalesWidthAndHeightSmoothly() {
        assertNotNull(getClass().getResource("/Common/UI/Custom/OrbHud/StatusDrawer.ui"));
        assertNotNull(getClass().getResource("/Common/UI/Custom/OrbHud/InboxRow.ui"));
        for (String texture :
                List.of(
                        "TabDefault.png",
                        "TabHover.png",
                        "TabActive.png",
                        "ListWell.png",
                        "InboxRowRead.png",
                        "InboxRowReadHover.png",
                        "InboxRowUnread.png",
                        "InboxRowUnreadHover.png",
                        "PillButton.png",
                        "PillButtonHover.png")) {
            assertNotNull(
                    getClass().getResource("/Common/UI/Custom/OrbHud/" + texture),
                    "Missing texture: " + texture);
        }

        Anchor start = StatusDrawerPage.frameAnchor(0);
        Anchor mid = StatusDrawerPage.frameAnchor(2);
        Anchor end = StatusDrawerPage.frameAnchor(StatusDrawerPage.ANIMATION_STEPS);

        var commands = new UICommandBuilder();
        commands.setObject("#Start.Anchor", start);
        commands.setObject("#Mid.Anchor", mid);
        commands.setObject("#End.Anchor", end);

        BsonDocument startDoc = valueAt(commands, "#Start.Anchor").asDocument();
        BsonDocument midDoc = valueAt(commands, "#Mid.Anchor").asDocument();
        BsonDocument endDoc = valueAt(commands, "#End.Anchor").asDocument();

        assertEquals(StatusDrawerPage.COLLAPSED_WIDTH, startDoc.getInt32("Width").getValue());
        assertEquals(StatusDrawerPage.COLLAPSED_HEIGHT, startDoc.getInt32("Height").getValue());
        assertEquals(StatusDrawerPage.EXPANDED_WIDTH, endDoc.getInt32("Width").getValue());
        assertEquals(StatusDrawerPage.EXPANDED_HEIGHT, endDoc.getInt32("Height").getValue());

        assertTrue(midDoc.getInt32("Width").getValue() > StatusDrawerPage.COLLAPSED_WIDTH);
        assertTrue(midDoc.getInt32("Width").getValue() < StatusDrawerPage.EXPANDED_WIDTH);
        assertTrue(midDoc.getInt32("Height").getValue() > StatusDrawerPage.COLLAPSED_HEIGHT);
        assertTrue(midDoc.getInt32("Height").getValue() < StatusDrawerPage.EXPANDED_HEIGHT);
    }

    @Test
    void inputActionAssetAndTranslationsAreValid() throws Exception {
        String assetPath = "/Server/InputActions/" + OrbHudPlugin.ACTION_TOGGLE_NOTIFICATIONS + ".json";
        try (var stream = getClass().getResourceAsStream(assetPath)) {
            assertNotNull(stream, "Missing input action asset: " + assetPath);
            String json = new String(stream.readAllBytes(), StandardCharsets.UTF_8);

            ExtraInfo extraInfo = new ExtraInfo();
            InputActionDefinition def =
                    InputActionDefinition.CODEC.decodeJson(
                            new RawJsonReader(json.toCharArray()), extraInfo);
            assertNotNull(def);
            assertFalse(extraInfo.getValidationResults().hasFailed());
            assertEquals("server.orbhud.toggleNotifications.name", def.getName());
            assertEquals("server.orbhud.toggleNotifications.description", def.getDescription());
            assertEquals(InputKey.N, def.getKeycode());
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
            assertTrue(lang.contains("orbhud.toggleNotifications.name ="));
            assertTrue(lang.contains("orbhud.toggleNotifications.description ="));
        }
    }

    @Test
    void statusFieldValidatesAndNormalizesInputs() {
        assertThrows(IllegalArgumentException.class, () -> StatusField.of("   ", "Karma"));
        assertThrows(NullPointerException.class, () -> StatusField.of(null, "Karma"));
        assertThrows(NullPointerException.class, () -> StatusField.of("karma", null));

        StatusField field =
                StatusField.of(" orbeconomy:karma ", " Karma ", " /UI/Custom/OrbEconomy/IconKarma.png ")
                        .withOrder(10)
                        .withValueColor(" #d8a4ff ");

        assertEquals("orbeconomy:karma", field.id());
        assertEquals("Karma", field.label());
        assertEquals("UI/Custom/OrbEconomy/IconKarma.png", field.iconAssetPath());
        assertEquals(10, field.order());
        assertEquals("#d8a4ff", field.valueColor());

        StatusField minimal = StatusField.of("black_money", "Black Money").withIcon("  ").withValueColor("");
        assertNull(minimal.iconAssetPath());
        assertNull(minimal.valueColor());
    }

    @Test
    void fieldRegistryOrdersByOrderThenRegistrationAndGuardsReloadClose() {
        StatusFieldRegistry registry = new StatusFieldRegistry();
        AtomicInteger notifications = new AtomicInteger();

        StatusFieldRegistration blackMoney =
                registry.register(StatusField.of("black_money", "Black Money").withOrder(20), notifications::incrementAndGet);
        StatusFieldRegistration karma =
                registry.register(StatusField.of("karma", "Karma").withOrder(10), notifications::incrementAndGet);
        StatusFieldRegistration tokens =
                registry.register(StatusField.of("tokens", "Tokens").withOrder(10), notifications::incrementAndGet);

        assertEquals(List.of("karma", "tokens", "black_money"), registry.snapshot().stream().map(StatusField::id).toList());
        assertEquals(3, notifications.get());

        StatusFieldRegistration karmaV2 =
                registry.register(
                        StatusField.of("karma", "GW2 Karma", "UI/Custom/OrbEconomy/IconKarma.png").withOrder(10),
                        notifications::incrementAndGet);
        assertEquals("GW2 Karma", registry.snapshot().getFirst().label());

        karma.close();
        assertEquals(List.of("karma", "tokens", "black_money"), registry.snapshot().stream().map(StatusField::id).toList());

        karmaV2.close();
        assertEquals(List.of("tokens", "black_money"), registry.snapshot().stream().map(StatusField::id).toList());

        assertTrue(registry.unregister("black_money"));
        assertFalse(registry.unregister("black_money"));
        assertEquals(List.of("tokens"), registry.snapshot().stream().map(StatusField::id).toList());
        blackMoney.close();
        tokens.close();
        assertTrue(registry.snapshot().isEmpty());
    }

    @Test
    void rendersCustomFieldsWithIconsColorsAndIncrementalValueUpdates() {
        assertNotNull(getClass().getResource("/Common/UI/Custom/OrbHud/StatusField.ui"));

        StatusField karma =
                StatusField.of("orbeconomy:karma", "Karma", "UI/Custom/OrbEconomy/IconKarma.png")
                        .withOrder(10)
                        .withValueColor("#d8a4ff");
        StatusField blackMoney =
                StatusField.of("crime:black_money", "Black Money").withOrder(20);
        List<StatusField> definitions = List.of(karma, blackMoney);

        StatusBarView view =
                StatusBarView.EMPTY
                        .withFieldAmount("orbeconomy:karma", 12500)
                        .withFieldValue("crime:black_money", "$4,200")
                        .withFieldAmount("unregistered:hidden", 99);

        assertFalse(view.isEmpty(definitions));
        assertTrue(StatusBarView.EMPTY.withFieldAmount("unregistered:hidden", 99).isEmpty(definitions));

        var initialCommands = new UICommandBuilder();
        view.appendTo(initialCommands, definitions);

        assertTrue(valueAt(initialCommands, "#OrbCustomFields.Visible").asBoolean().getValue());
        assertEquals("Karma", valueAt(initialCommands, "#OrbCustomFields[0] #Label.Text").asString().getValue());
        assertTrue(valueAt(initialCommands, "#OrbCustomFields[0] #IconWrap.Visible").asBoolean().getValue());
        assertEquals(
                "UI/Custom/OrbEconomy/IconKarma.png",
                valueAt(initialCommands, "#OrbCustomFields[0] #Icon.AssetPath").asString().getValue());
        BsonDocument karmaSpan =
                valueAt(initialCommands, "#OrbCustomFields[0] #Value.TextSpans").asDocument();
        assertEquals("12,500", karmaSpan.getString("RawText").getValue());
        assertEquals("#d8a4ff", karmaSpan.getString("Color").getValue());

        assertEquals(
                "Black Money",
                valueAt(initialCommands, "#OrbCustomFields[1] #Label.Text").asString().getValue());
        assertFalse(valueAt(initialCommands, "#OrbCustomFields[1] #IconWrap.Visible").asBoolean().getValue());
        assertEquals(
                "$4,200",
                valueAt(initialCommands, "#OrbCustomFields[1] #Value.Text").asString().getValue());

        List<ResolvedField> previousResolved = view.resolveFields(definitions);
        StatusBarView updatedView = view.withFieldAmount("orbeconomy:karma", 13000);
        var incrementalCommands = new UICommandBuilder();
        updatedView.apply(incrementalCommands, definitions, previousResolved);

        boolean cleared =
                Arrays.stream(incrementalCommands.getCommands())
                        .anyMatch(
                                cmd ->
                                        cmd.type == CustomUICommandType.Clear
                                                && "#OrbCustomFields".equals(cmd.selector));
        assertFalse(cleared, "Value-only updates should patch in place without clearing");
        BsonDocument updatedKarmaSpan =
                valueAt(incrementalCommands, "#OrbCustomFields[0] #Value.TextSpans").asDocument();
        assertEquals("13,000", updatedKarmaSpan.getString("RawText").getValue());

        var clearedCommands = new UICommandBuilder();
        StatusBarView.EMPTY.apply(clearedCommands, definitions, updatedView.resolveFields(definitions));
        boolean didClear =
                Arrays.stream(clearedCommands.getCommands())
                        .anyMatch(
                                cmd ->
                                        cmd.type == CustomUICommandType.Clear
                                                && "#OrbCustomFields".equals(cmd.selector));
        assertTrue(didClear);
        assertFalse(valueAt(clearedCommands, "#OrbCustomFields.Visible").asBoolean().getValue());
    }

    @Test
    void drawerWidthExpandsForCustomFields() {
        Anchor zeroExpanded = StatusDrawerPage.frameAnchor(StatusDrawerPage.ANIMATION_STEPS, 0);
        Anchor twoExpanded = StatusDrawerPage.frameAnchor(StatusDrawerPage.ANIMATION_STEPS, 2);

        var commands = new UICommandBuilder();
        commands.setObject("#Zero.Anchor", zeroExpanded);
        commands.setObject("#Two.Anchor", twoExpanded);

        int zeroWidth = valueAt(commands, "#Zero.Anchor").asDocument().getInt32("Width").getValue();
        int twoWidth = valueAt(commands, "#Two.Anchor").asDocument().getInt32("Width").getValue();

        assertEquals(StatusDrawerPage.EXPANDED_WIDTH, zeroWidth);
        assertTrue(twoWidth > zeroWidth);
    }

    @Test
    void publicApiRegistersAndUnregistersFieldsWithoutRunningServer() {
        StatusField karma = StatusField.of("orbeconomy:karma", "Karma");
        try (StatusFieldRegistration reg = OrbStatusBar.registerField(karma)) {
            assertEquals("orbeconomy:karma", reg.fieldId());
            assertEquals(List.of(karma), OrbStatusBar.getRegisteredFields());
        }
        assertTrue(OrbStatusBar.getRegisteredFields().isEmpty());
    }

    private static BsonValue valueAt(UICommandBuilder commands, String selector) {
        return Arrays.stream(commands.getCommands())
                .filter(command -> selector.equals(command.selector))
                .map(command -> BsonDocument.parse(command.data).get("0"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing selector: " + selector));
    }
}
