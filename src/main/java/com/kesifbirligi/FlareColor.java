package com.kesifbirligi;

public enum FlareColor {
    RED("§cKırmızı", "Titan görüldü", 1.0F, 0.12F, 0.12F),
    BLACK("§8Siyah", "Anormal titan", 0.05F, 0.05F, 0.05F),
    PURPLE("§5Mor", "Acil destek gerekli", 0.72F, 0.15F, 0.95F),
    BLUE("§9Mavi", "Geri çekilin", 0.12F, 0.55F, 1.0F),
    GREEN("§aYeşil", "Yol temiz", 0.12F, 0.92F, 0.28F),
    YELLOW("§eSarı", "Görev başarılı", 1.0F, 0.9F, 0.08F);

    public final String label;
    public final String meaning;
    public final float r, g, b;

    FlareColor(String label, String meaning, float r, float g, float b) {
        this.label = label;
        this.meaning = meaning;
        this.r = r;
        this.g = g;
        this.b = b;
    }

    public static FlareColor byId(int id) {
        return values()[Math.floorMod(id, values().length)];
    }
}
