package sh.orbis.orbhud.api;

public enum QuestType {
    MAIN("Main", "UI/Custom/OrbHud/IconQuestMain.png", "#f6d27a", JournalGroup.MAIN),
    EVENT("Event", "UI/Custom/OrbHud/IconQuestEvent.png", "#dfcdee", JournalGroup.EVENT),
    BOUNTY("Bounty", "UI/Custom/OrbHud/IconQuestBounty.png", "#efc5ae", JournalGroup.BOUNTY),
    COMBAT("Combat", "UI/Custom/OrbHud/IconQuestCombat.png", "#f09a93", JournalGroup.BOUNTY),
    GATHER("Gather", "UI/Custom/OrbHud/IconQuestGather.png", "#8de0b5", JournalGroup.SIDE),
    DELIVERY("Delivery", "UI/Custom/OrbHud/IconQuestDelivery.png", "#efc88b", JournalGroup.SIDE),
    TALK("Talk", "UI/Custom/OrbHud/IconQuestTalk.png", "#dce7f5", JournalGroup.SIDE),
    EXPLORE("Explore", "UI/Custom/OrbHud/IconQuestExplore.png", "#8cccf0", JournalGroup.SIDE),
    DAILY("Daily", "UI/Custom/OrbHud/IconQuestDaily.png", "#f4dfaa", JournalGroup.SIDE),
    SIDE("Side", "UI/Custom/OrbHud/IconQuestSide.png", "#c2dcf3", JournalGroup.SIDE);

    public enum JournalGroup {
        MAIN,
        SIDE,
        BOUNTY,
        EVENT
    }

    private final String displayName;
    private final String iconAssetPath;
    private final String accentColor;
    private final JournalGroup journalGroup;

    QuestType(
            String displayName,
            String iconAssetPath,
            String accentColor,
            JournalGroup journalGroup) {
        this.displayName = displayName;
        this.iconAssetPath = iconAssetPath;
        this.accentColor = accentColor;
        this.journalGroup = journalGroup;
    }

    public String displayName() {
        return displayName;
    }

    public String iconAssetPath() {
        return iconAssetPath;
    }

    public String accentColor() {
        return accentColor;
    }

    public JournalGroup journalGroup() {
        return journalGroup;
    }
}
