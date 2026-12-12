package com.kesifbirligi;

public enum Job {
    SCOUT_COMMANDER("§6Keşif Birliği Komutanı", Regiment.SCOUT),
    SCOUT("§2Keşif Birliği Askeri", Regiment.SCOUT),
    GARRISON_COMMANDER("§cGarnizon Komutanı", Regiment.GARRISON),
    GARRISON("§eGarnizon Askeri", Regiment.GARRISON),
    MILITARY_POLICE_COMMANDER("§aAskeri İnzibat Komutanı", Regiment.MILITARY_POLICE),
    MILITARY_POLICE("§fAskeri İnzibat Subayı", Regiment.MILITARY_POLICE),
    CITIZEN("§7Sivil", Regiment.NONE);

    public enum Regiment {
        SCOUT("Keşif Birliği"), GARRISON("Garnizon"), MILITARY_POLICE("Askeri İnzibat"), NONE("Siviller");

        public final String label;

        Regiment(String label) {
            this.label = label;
        }
    }

    public final String label;
    public final Regiment regiment;

    Job(String label, Regiment regiment) {
        this.label = label;
        this.regiment = regiment;
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public static Job byId(String id) {
        for (Job job : values()) {
            if (job.id().equalsIgnoreCase(id)) return job;
        }
        return null;
    }
}
