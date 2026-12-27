package com.kesifbirligi;

/**
 * DAoT'taki saf titan türleri. Hepsi aynı canlıyı kullanır, model, doku ve boyutları türe göre değişir.
 * Ense ve göz değerleri modeldeki nape_hitbox / eye_hitbox kemiklerinin konumudur (piksel).
 */
public enum TitanKind {
    CRAWLER("Sürüngen Titan", "crawler", "crawler", new String[]{"crawler"}, 1.3F, 3.0F,
            "Idle", "walk", "walk", "eat", null, 46.9F, 22.3F, 17.9F, 61.3F),
    CONNIE_FATHER("Connie'nin Babası", "conniefather", "connie_father", new String[]{"conniefather"}, 0.5F, 3.0F,
            "idle", "walk", "run", "eat", "death", 42.3F, 3.3F, 46.5F, 4.3F),
    SMALL("Küçük Titan", "small_titan", "small_titan", new String[]{"small_titan", "small_titan_brown", "small_titan_blonde"}, 0.7F, 4.0F,
            "idle", "walk", "run", "eat", "death", 41.7F, 7.9F, 57.7F, 9.1F),
    SAWNEY("Sawney", "sawney", "sawney", new String[]{"sawney"}, 0.8F, 4.0F,
            "idle", "walk", "walk", "eat", "death", 53.1F, 1.2F, 58.1F, 7.8F),
    MARIO("Bıyıklı Titan", "mario_titan", "mario_titan", new String[]{"mario_titan"}, 1.0F, 4.5F,
            "idle", "walk", "walk", "grab", "die", 57.2F, 6.9F, 68.2F, 10.1F),
    YELLOW("Sarı Titan", "yellowtitan", "yellowtitan", new String[]{"yellowtitan", "yellowtitan2"}, 0.9F, 5.0F,
            "idle", "walk", "run", "eat", "death", 68.5F, 6.5F, 75.5F, 7.5F),
    SMALL_2("Küçük Titan II", "small_titan2", "small_titan2",
            new String[]{"small_titan_two", "small_titan_two_brown", "small_titan_two_blonde", "small_titan_two_black"}, 1.2F, 6.0F,
            "idle", "walk", "run", "eat", null, 102.5F, 6.6F, 120.5F, 24.4F),
    SAD("Hüzünlü Titan", "sadtitan", "sadtitan", new String[]{"sadtitan", "sadtitan2", "sadtitan3"}, 0.8F, 6.0F,
            "idle", "walk", "run", "eat", "death", 74.8F, 4.5F, 85.8F, 15.5F),
    FATAHH("Şişko Titan", "fatahh", "fatahh", new String[]{"fatahh", "fatahh_blackhair"}, 2.2F, 9.0F,
            "idle", "walk", "walk", "eat", null, 118.2F, 9.2F, 125.2F, 24.8F),
    ABNORMAL("Anormal Titan", "abnormal", "abnormal", new String[]{"abnormal"}, 1.5F, 11.0F,
            "idle", "walk", "run", "eat", "death", 169.3F, 9.5F, 180.3F, 9.5F),
    TROPICAL("Tropikal Titan", "tropical", "tropical", new String[]{"tropical"}, 2.0F, 12.0F,
            "idle", "walk", "run", "eat", "death", 170.8F, 7.5F, 179.8F, 16.6F),
    BEARD("Sakallı Titan", "titan_beard", "titan_beard", new String[]{"titan_beard", "titan_beard2", "titan_beard3"}, 2.0F, 13.0F,
            "idle", "walk", "run", "eat", "death", 189.8F, 8.3F, 199.7F, 18.4F),
    TITAN("Saf Titan", "puretitan", "puretitan", new String[]{"puretitan"}, 2.0F, 15.0F,
            "idle", "walk1", "run", "eat", "death", 204.7F, 22.0F, 221.7F, 11.0F),
    FRITZ("Fritz Titanı", "titanfritz", "titanfritz", new String[]{"titanfritz"}, 2.0F, 15.0F,
            "idle", "walk", "run", "eat", "death", 203.1F, 8.9F, 224.1F, 25.1F);

    /** DAoT'taki dolaşma hızı (hareket hızı özelliği). */
    public double wanderSpeed() {
        return switch (this) {
            case CRAWLER -> 0.024;
            case CONNIE_FATHER -> 0.08;
            case SMALL, SAWNEY, MARIO -> 0.12;
            case YELLOW, SMALL_2 -> 0.15;
            case SAD -> 0.096;
            default -> 0.09;
        };
    }

    /** DAoT'taki kovalama hızı. */
    public double chaseSpeed() {
        return switch (this) {
            case CRAWLER -> 0.024;
            case CONNIE_FATHER -> 0.18;
            case SMALL, SAWNEY, MARIO -> 0.27;
            case YELLOW -> 0.32;
            case SMALL_2 -> 0.34;
            case SAD -> 0.3375;
            case FATAHH -> 0.405;
            case ABNORMAL -> 0.54;
            default -> 0.27;
        };
    }

    /** Sakallı ve Tropikal arada bir anormal koşuya geçer (DAoT). */
    public boolean canAbnormalRun() {
        return this == BEARD || this == TROPICAL;
    }

    /** Uyurken oynayan animasyon (yoksa yavaşlatılmış boşta animasyonu). */
    public String sleepAnim() {
        return switch (this) {
            case CONNIE_FATHER, TITAN, SAD, SMALL, BEARD, FRITZ, TROPICAL -> "sleep";
            case FATAHH, SMALL_2 -> "sit";
            default -> null;
        };
    }

    /** Birini avucunda taşırken oynayan animasyon. */
    public String holdAnim() {
        return switch (this) {
            case ABNORMAL, CONNIE_FATHER, TITAN, SAD, BEARD, FRITZ, TROPICAL, YELLOW -> "hold";
            default -> null;
        };
    }

    /** Komutlarda kullanılan kısa ad. */
    public String id() {
        return switch (this) {
            case CRAWLER -> "sürüngen";
            case CONNIE_FATHER -> "connie";
            case SMALL -> "küçük";
            case SAWNEY -> "sawney";
            case MARIO -> "bıyıklı";
            case YELLOW -> "sarı";
            case SMALL_2 -> "küçük2";
            case SAD -> "hüzünlü";
            case FATAHH -> "şişko";
            case ABNORMAL -> "anormal";
            case TROPICAL -> "tropikal";
            case BEARD -> "sakallı";
            case TITAN -> "saf";
            case FRITZ -> "fritz";
        };
    }

    @javax.annotation.Nullable
    public static TitanKind byName(String id) {
        for (TitanKind k : values()) if (k.id().equals(id)) return k;
        return null;
    }

    /** DAoT'ta Sürüngen ve Anormal titanların "elleri gözünde" animasyonu yok. */
    public boolean hasEyeHurt() {
        return this != CRAWLER && this != ABNORMAL;
    }

    public final String display;
    public final String geo, animation;
    public final String[] textures;
    public final float width, height;
    public final String idle, walk, run, eat;
    /** Ölüm animasyonu yoksa null. */
    public final String death;
    public final float napeY, napeZ, eyeY, eyeZ;

    TitanKind(String display, String geo, String animation, String[] textures, float width, float height,
              String idle, String walk, String run, String eat, String death,
              float napeY, float napeZ, float eyeY, float eyeZ) {
        this.display = display;
        this.geo = geo;
        this.animation = animation;
        this.textures = textures;
        this.width = width;
        this.height = height;
        this.idle = idle;
        this.walk = walk;
        this.run = run;
        this.eat = eat;
        this.death = death;
        this.napeY = napeY;
        this.napeZ = napeZ;
        this.eyeY = eyeY;
        this.eyeZ = eyeZ;
    }

    /** Güç kademesi: 1 cüce, 2 küçük, 3 orta, 4 büyük, 5 dev. */
    public int tier() {
        return switch (this) {
            case CRAWLER, CONNIE_FATHER -> 1;
            case SMALL, SAWNEY, MARIO, YELLOW -> 2;
            case SMALL_2, SAD -> 3;
            case FATAHH, ABNORMAL, TROPICAL, BEARD -> 4;
            case TITAN, FRITZ -> 5;
        };
    }

    /** Titan dövüşünde öldürmek için gereken toplam yumruk gücü. */
    public int toughness() {
        return switch (tier()) {
            case 1 -> KbConfig.i(KbConfig.PT_HITS_1);
            case 2 -> KbConfig.i(KbConfig.PT_HITS_2);
            case 3 -> KbConfig.i(KbConfig.PT_HITS_3);
            case 4 -> KbConfig.i(KbConfig.PT_HITS_4);
            default -> KbConfig.i(KbConfig.PT_HITS_5);
        };
    }

    /** Bir yumruğunun gücü. */
    public int punch() {
        return new int[]{1, 1, 2, 2, 3}[tier() - 1];
    }

    /** Saniyede çiğneme hasarı (2 = 1 kalp). */
    public float chew() {
        return new float[]{1.0F, 2.0F, 2.0F, 3.0F, 4.0F}[tier() - 1];
    }

    public static TitanKind byId(int id) {
        TitanKind[] all = values();
        return id >= 0 && id < all.length ? all[id] : TITAN;
    }
}
