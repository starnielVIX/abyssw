package fr.abysse.town;

/** The citizens of Orth who keep a trade, each with its place in the town (the building of its kind). */
public enum OrthRole {
    GUILD_MASTER("guild_master"),
    APPRAISER("appraiser"),
    CURATOR("curator"),
    SMITH("smith"),
    INNKEEPER("innkeeper"),
    MATRON("matron"),
    MILLER("miller"),
    HARBOUR_MASTER("harbour_master");

    private final String id;

    OrthRole(String id) {
        this.id = id;
    }

    /** Id of the role, as the plan of the town ({@code OrthBuildings.Kind}) names it. */
    public String id() {
        return id;
    }

    public static OrthRole byIndex(int index) {
        OrthRole[] all = values();
        return all[Math.max(0, Math.min(all.length - 1, index))];
    }

    public static OrthRole byId(String id) {
        for (OrthRole role : values()) {
            if (role.id.equals(id)) {
                return role;
            }
        }
        throw new IllegalArgumentException("No citizen of Orth called " + id);
    }
}
