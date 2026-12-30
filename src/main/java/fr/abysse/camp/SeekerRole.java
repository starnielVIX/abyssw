package fr.abysse.camp;

/** The ten Seekers who keep the camp of the inverted forest, with the place of work the plan of the camp names. */
public enum SeekerRole {
    CHIEF("chief"),
    DOCTOR("doctor"),
    QUARTERMASTER("quartermaster"),
    ARTISAN("artisan"),
    CARTOGRAPHER("cartographer"),
    COOK("cook"),
    LOOKOUT_EAST("lookout_east"),
    LOOKOUT_WEST("lookout_west"),
    FERRYMAN("ferryman"),
    APPRENTICE("apprentice");

    private final String id;

    SeekerRole(String id) {
        this.id = id;
    }

    /** Id of the role, as {@code SeekersCamp.Spot} names it. */
    public String id() {
        return id;
    }

    public static SeekerRole byIndex(int index) {
        SeekerRole[] all = values();
        return all[Math.max(0, Math.min(all.length - 1, index))];
    }

    public static SeekerRole byId(String id) {
        for (SeekerRole role : values()) {
            if (role.id.equals(id)) {
                return role;
            }
        }
        throw new IllegalArgumentException("No Seeker called " + id);
    }
}
