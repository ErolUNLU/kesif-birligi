package com.kesifbirligi;

import javax.annotation.Nullable;

/**
 * Bütün güçlerin yetenekleri (yetenek ekranı ve başka bedende kullanım için). Yetenek numarası: güç sırası * 10 + yuva.
 * cross: başka bir titanın bedeninde de çalışır; royal: sadece kraliyet kanıyla.
 */
public final class AbilityCatalog {
    public record Info(String name, @Nullable String icon, @Nullable String label, boolean cross, boolean royal) {}

    /** Kurucu bedeni: 0 Kurucu Titan II (Eren), 1 Ymir, 2 Eldian Kurucu (15 blok). */
    public static final int FORM_EREN = 0, FORM_YMIR = 1, FORM_ELDIAN = 2;

    private AbilityCatalog() {
    }

    /** Genel yetenek (bütün titanlarda): Kristal Uyku. Bir güce bağlı değil. */
    public static final int CRYSTAL = 990;
    public static final Info CRYSTAL_INFO = new Info("Kristal Uyku", "ability_titan_crystal_cocoon", null, true, false);
    /** Kurucu (Eren bedeni): titanın etrafında dev kristal kale. Eskiden Kurucu emirlerindeydi. */
    public static final int FORTRESS = 991;
    public static final Info FORTRESS_INFO = new Info("Kristal Kale", "ability_titan_hardened_block", null, true, true);

    /** Herhangi bir yuva değerinin bilgisi (genel yetenekler dahil). */
    @Nullable
    public static Info info(int ref, int form) {
        if (ref == CRYSTAL) return CRYSTAL_INFO;
        if (ref == FORTRESS) return FORTRESS_INFO;
        TitanPowers.Power pw = power(ref);
        return pw == null ? null : get(pw, slot(ref), form);
    }

    public static int ref(TitanPowers.Power p, int slot) {
        return p.ordinal() * 10 + slot;
    }

    @Nullable
    public static TitanPowers.Power power(int ref) {
        int i = ref / 10;
        TitanPowers.Power[] all = TitanPowers.Power.values();
        return ref <= 0 || i < 0 || i >= all.length ? null : all[i];
    }

    public static int slot(int ref) {
        return ref % 10;
    }

    /** Titan bedeninin gücü. */
    @Nullable
    public static TitanPowers.Power bodyOf(@Nullable ShifterTitan t) {
        if (t instanceof KurucuTitan || t instanceof YmirTitan) return TitanPowers.Power.KURUCU;
        if (t instanceof DisiTitan) return TitanPowers.Power.DISI;
        if (t instanceof SaldiriTitan) return TitanPowers.Power.SALDIRI;
        if (t instanceof ZirhliTitan) return TitanPowers.Power.ZIRHLI;
        if (t instanceof JawTitan) return TitanPowers.Power.CENE;
        if (t instanceof YukTitan) return TitanPowers.Power.YUK;
        if (t instanceof SavasCekiciTitan) return TitanPowers.Power.SAVAS_CEKICI;
        return null;
    }

    private static Info body(String name, @Nullable String icon, @Nullable String label) {
        return new Info(name, icon, label, false, false);
    }

    private static Info cross(String name, @Nullable String icon, @Nullable String label, boolean royal) {
        return new Info(name, icon, label, true, royal);
    }

    /** Yeteneğin bilgisi; o yuvada yetenek yoksa null. form: Kurucu bedeni (diğer güçlerde önemsiz). */
    @Nullable
    public static Info get(TitanPowers.Power p, int slot, int form) {
        return switch (p) {
            case SALDIRI -> switch (slot) {
                case 1 -> body("Yere Vurma", "ability_titan_ground_stomp", null);
                case 2 -> body("Tekme", null, "T");
                case 3 -> body("Korunma", null, "K");
                case 4 -> body("Ağır Yumruk", "ability_titan_heavy_punch", null);
                case 6 -> body("Sertleşme", null, "Sertleş");
                case 7 -> body("Tutma", "ability_titan_grab_female", null);
                case 8 -> cross("Kristal Kale", "ability_titan_hardened_block", null, false);
                default -> null; // 9: Çılgınlık kaldırıldı (işlevsizdi)
            };
            case ZIRHLI -> switch (slot) {
                case 1 -> body("Sert Yere Vurma", "ability_titan_hardened_stomp", null);
                case 2 -> body("Zırhlı Tekme", "ability_armored_kick", null);
                case 3 -> body("Ağır Saldırı", "ability_titan_armored_heavy", null);
                case 4 -> cross("Hücum", "ability_titan_breach", null, false);
                case 5 -> body("Zırh Kırma", "ability_titan_armor_shatter", null);
                case 6 -> body("Titan Fırlatma", "ability_titan_toss", null);
                case 7 -> body("Sert Tutma", "ability_titan_titan_hardened_grab", null);
                case 8 -> cross("Tırmanma", "ability_titan_hardened_fists_tier_1", null, false);
                case 9 -> cross("Bilinç Aktarımı", "ability_titan_consciousness_transfer", null, false);
                default -> null;
            };
            case DISI -> switch (slot) {
                case 1 -> body("Yere Vurma", "female_ability_titan_ground_stomp", null);
                case 2 -> body("Tekme", "female_ability_titan_head_kick", null);
                case 3 -> body("Çağrı Kükremesi", "female_ability_titan_summoning_roar", null);
                case 4 -> body("Tel Koparma", "female_ability_titan_wire_swing", null);
                case 5 -> body("Korunma", "female_abilitiy_titan_nape_covering", null);
                case 6 -> body("Sertleşme", "female_abilitiy_titan_nape_hardening", null);
                case 7 -> body("Tutma", "ability_titan_grab_female", null);
                default -> null; // 8 DAoT'ta da işlevsiz, 9 Kristal Uyku (genel)
            };
            case CENE -> switch (slot) {
                case 1 -> body("Atılma", "ability_titan_pounce", null);
                case 2 -> body("Geri Tekme", "ability_titan_kickback", null);
                case 3 -> body("Kesik Yağmuru", "ability_titan_slash_barrage", null);
                case 4 -> cross("Ense Sertleştirme", "ability_titan_jaw_nape_hardening", null, false);
                case 5 -> body("Isırma", "ability_titan_chomp", null);
                default -> null;
            };
            case YUK -> switch (slot) {
                case 1 -> body("Isırma", "ability_titan_cart_chomp", null);
                case 2 -> body("Kaya Toplama", "ability_titan_collect_boulder", null);
                case 3 -> body("Fırlayarak Çıkma", "ability_titan_eject", null);
                case 4 -> body("Duman Perdesi", "ability_titan_smoke_screen", null);
                case 7 -> body("Yük Sandığı", "ability_titan_cargo", null);
                case 8 -> body("Yükü Aç", null, "Aç");
                case 9 -> body("Yük Kilidi", "ability_titan_lock", null);
                default -> null; // DAoT 6 taret ve 8 top yok; 5 ense çılgınlığı DAoT'ta da işlevsiz
            };
            case SAVAS_CEKICI -> switch (slot) {
                case 1 -> body("Çekiç Vuruşu", "ability_titan_hammer_attack", null);
                case 2 -> body("Yere Vurma", "ability_titan_ground_stomp_warhammer", null);
                case 3 -> body("Döndürme", "ability_titan_ground_smash_warhammer", null);
                case 4 -> cross("Delici Dikenler", "ability_titan_piercing_thorns", null, false);
                case 5 -> cross("Diken Tarlası", "ability_titan_spike_field", null, false);
                case 6 -> cross("Sert Blok", "ability_titan_hardened_block", null, false);
                case 7 -> body("Kristal Pençe", "ability_titan_grab_female", null);
                case 8 -> cross("Dev Diken", "abilities_titan_giant_spike", null, false);
                case 9 -> body("Çekiç Çağır", "abilities_titan_summon_hammer", null);
                default -> null;
            };
            case KURUCU -> kurucu(slot, form);
            default -> null;
        };
    }

    @Nullable
    private static Info kurucu(int slot, int form) {
        if (form == FORM_ELDIAN) {
            return switch (slot) {
                case 1 -> body("Yere Vurma", "ability_titan_ground_stomp", null);
                case 2 -> body("Tekme", null, "T");
                case 3 -> body("Korunma", null, "K");
                case 4 -> body("Tutma", "ability_titan_grab_female", null);
                default -> null;
            };
        }
        return switch (slot) {
            case 1 -> form == FORM_YMIR ? body("Çığlık", null, "Çığlık") : body("Yere Vurma", "ability_titan_ground_stomp", null);
            case 2 -> form == FORM_YMIR ? body("Ezme", null, "Ezme") : body("Tekme", null, "T");
            case 3 -> form == FORM_YMIR ? body("Yumruk", null, "Yumruk") : body("Korunma", null, "K");
            case 4 -> cross("Buhar", "ability_titan_colossal_steam", null, true);
            case 5 -> cross("Dev Tekme", "ability_titan_colossal_kick", null, true);
            case 6 -> cross("Patlama", null, "Patla", true);
            case 7 -> form == FORM_YMIR ? null : body("Tutma", "ability_titan_grab_female", null);
            case 8 -> cross("Cehennem Sıcağı", "ability_titan_infernal_heat", null, true);
            case 9 -> cross("Kurucu Emirleri", null, "Emir", true);
            default -> null;
        };
    }
}
