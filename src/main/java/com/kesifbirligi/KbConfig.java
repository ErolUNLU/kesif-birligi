package com.kesifbirligi;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Sunucu ayar dosyası: config/kesif_birligi-common.toml.
 * Bütün değerler girişte istemciye gönderilir (Net.ConfigSync), böylece Manevra fiziği ve yetenek
 * çubukları sunucunun değerleriyle çalışır. Değiştirmek için dosyayı düzenleyip sunucuyu yeniden başlat.
 */
public final class KbConfig {
    private KbConfig() {}

    public enum BlastMode { KURAL, HER_ZAMAN, ASLA }

    public static final ForgeConfigSpec SPEC;

    private static final List<ForgeConfigSpec.ConfigValue<?>> ALL = new ArrayList<>();
    private static final Map<ForgeConfigSpec.ConfigValue<?>, Integer> INDEX = new IdentityHashMap<>();
    /** İstemcide sunucudan gelen değerler; bağlı değilken null. */
    private static volatile double[] synced;

    // ---------- Titan kullanıcıları ----------
    static ForgeConfigSpec.DoubleValue HP_SALDIRI, HP_ZIRHLI, HP_KURUCU, HP_SAVAS, HP_DISI, HP_CENE, HP_YUK, HP_KURUCU_DEV, HP_YMIR;
    static ForgeConfigSpec.DoubleValue HP_EXTRA_POWER, REGEN_PER_SEC;
    static ForgeConfigSpec.DoubleValue ST_SALDIRI, ST_ZIRHLI, ST_SAVAS, ST_CENE, ST_YUK, ST_KURUCU, ST_DISI, ST_CANAVAR;
    static ForgeConfigSpec.DoubleValue ST_DRAIN, ST_HIT, ST_ABILITY, ST_REGEN, ST_REGEN_CANAVAR;
    static ForgeConfigSpec.DoubleValue HIT_DAMAGE, HIT_RANGE, PLAYER_CAP, ZIRHLI_RANGE;
    static ForgeConfigSpec.DoubleValue KICK_SALDIRI, KICK_ZIRHLI, KICK_CENE, KICK_DISI, HEAVY_ZIRHLI, EAT_SALDIRI, EAT_ZIRHLI;
    static ForgeConfigSpec.DoubleValue SAVAS_DAMAGE, DISI_KICK_RANGE;
    static ForgeConfigSpec.DoubleValue CD_SIPER, SIPER_STAMINA, CD_NAPE, CD_THORNS, CD_FIELD, CD_IMPALE, CD_BLOCK;
    static ForgeConfigSpec.DoubleValue CD_POUNCE, CD_KICKBACK, CD_BARRAGE, CD_CHOMP, CD_STOMP, CD_ZKICK, CD_HEAVY, CD_WIRE;
    static ForgeConfigSpec.DoubleValue CD_STEAM, CD_FKICK, CD_BLAST;
    static ForgeConfigSpec.DoubleValue ROAR_RANGE, ROAR_TIME, CD_ROAR, DISI_ROAR_RANGE;
    static ForgeConfigSpec.DoubleValue DEFEAT_TIME, BODY_DESPAWN, SHIFT_BLAST, FOUNDER_BLAST;
    static ForgeConfigSpec.EnumValue<BlastMode> SHIFT_BLAST_MODE;

    // ---------- Saf titanlar ----------
    static ForgeConfigSpec.DoubleValue PT_SIGHT, PT_LOSE, PT_HOLD, PT_GRAB_CD, PT_BLIND, PT_VS_SHIFTER, PT_TOSS;
    static ForgeConfigSpec.IntValue PT_BITES, PT_HITS_1, PT_HITS_2, PT_HITS_3, PT_HITS_4, PT_HITS_5;

    // ---------- Manevra ----------
    static ForgeConfigSpec.IntValue ODM_DURABILITY, GAS_CAPACITY, GAS_NORMAL, GAS_BOOST, ICE_GAS, BLADE_WEAR;
    static ForgeConfigSpec.DoubleValue TANGLE_CHANCE, UNTANGLE_MIN, UNTANGLE_MAX, RAIN_SLIP, GAS_INTERVAL, BLADE_DAMAGE, HOOK_RANGE, BOOT_FALL;

    // ---------- Kurucu ----------
    static ForgeConfigSpec.DoubleValue CMD_RANGE, CMD_RANGE_YMIR, STEAM_PUSH;

    // ---------- Kelepçe ----------
    static ForgeConfigSpec.DoubleValue CUFF_TIME, CUFF_BREAK;
    static ForgeConfigSpec.BooleanValue CUFF_HIT_RESET;

    // ---------- Emirler ----------
    static ForgeConfigSpec.DoubleValue ROYAL_SCREAM_RANGE, CD_SASAGEYO, CD_HUCUM, CD_ERWIN, CD_ROYAL_SCREAM, CD_ADRENALINE;
    static ForgeConfigSpec.DoubleValue ERWIN_RANGE, ERWIN_TIME, ADRENALINE_TIME;

    // ---------- Diğer ----------
    static ForgeConfigSpec.DoubleValue BLEED_TIME, HEIR_RANGE, OATH_OFFER, OATH_RITUAL, FLARE_CD, FLARE_DAMAGE;
    static ForgeConfigSpec.DoubleValue VILLAGER_EXHAUST, VILLAGER_SCAN;
    static ForgeConfigSpec.IntValue REROLL_ROYAL, REROLL_ACKERMAN;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();

        b.comment("Keşif Birliği ayarları. Bir değeri değiştirdikten sonra sunucuyu yeniden başlat.",
                "Süreler saniye, menziller blok cinsindendir. Oranlar 0 ile 1 arasıdır (0.25 = %25).").push("titan_kullanicilari");
        HP_SALDIRI = dbl(b, "can_saldiri", "Saldırı titanının canı.", 600, 1, 100000);
        HP_ZIRHLI = dbl(b, "can_zirhli", "Zırhlı titanın canı.", 600, 1, 100000);
        HP_KURUCU = dbl(b, "can_kurucu", "Kurucu titanın canı.", 600, 1, 100000);
        HP_SAVAS = dbl(b, "can_savas_cekici", "Savaş Çekici titanının canı.", 550, 1, 100000);
        HP_DISI = dbl(b, "can_disi", "Dişi titanın canı.", 400, 1, 100000);
        HP_CENE = dbl(b, "can_cene", "Çene titanının canı.", 250, 1, 100000);
        HP_YUK = dbl(b, "can_yuk", "Yük titanının canı.", 300, 1, 100000);
        HP_KURUCU_DEV = dbl(b, "can_kurucu_dev", "Kurucu II (dev Kurucu) titanının canı.", 1500, 1, 100000);
        HP_YMIR = dbl(b, "can_ymir", "Ymir titanının canı.", 1500, 1, 100000);
        HP_EXTRA_POWER = dbl(b, "ek_guc_can_bonusu", "Her ek titan gücünün titana kattığı can oranı (0.1 = %10).", 0.1, 0, 10);
        REGEN_PER_SEC = dbl(b, "can_yenileme", "Titanın saniyede yenilediği can.", 1.0, 0, 1000);
        ST_SALDIRI = dbl(b, "stamina_saldiri", "Saldırı titanının en fazla staminası.", 2000, 1, 1000000);
        ST_ZIRHLI = dbl(b, "stamina_zirhli", "Zırhlı titanın en fazla staminası.", 4000, 1, 1000000);
        ST_SAVAS = dbl(b, "stamina_savas_cekici", "Savaş Çekici titanının en fazla staminası.", 3000, 1, 1000000);
        ST_CENE = dbl(b, "stamina_cene", "Çene titanının en fazla staminası.", 1500, 1, 1000000);
        ST_YUK = dbl(b, "stamina_yuk", "Yük titanının en fazla staminası (Yük uzun süre titan kalabilir).", 5000, 1, 1000000);
        ST_KURUCU = dbl(b, "stamina_kurucu", "Kurucu titanının en fazla staminası.", 2000, 1, 1000000);
        ST_DISI = dbl(b, "stamina_disi", "Dişi ve Muazzam titanının en fazla staminası.", 2000, 1, 1000000);
        ST_CANAVAR = dbl(b, "stamina_canavar", "Canavar gücü taşıyanın en fazla staminası.", 6000, 1, 1000000);
        ST_DRAIN = dbl(b, "stamina_erime", "Titandayken saniyede eriyen stamina (eğilince yarısı).", 2.38, 0, 100000);
        ST_HIT = dbl(b, "stamina_vurus", "Normal vuruş başına harcanan stamina.", 5, 0, 100000);
        ST_ABILITY = dbl(b, "stamina_yetenek", "Yetenek vuruşu başına harcanan stamina.", 15, 0, 100000);
        ST_REGEN = dbl(b, "stamina_dolum", "Titan dışında saniyede dolan stamina (köylüler dahil).", 4.76, 0, 100000);
        ST_REGEN_CANAVAR = dbl(b, "stamina_dolum_canavar", "Canavar gücüyle saniyede dolan stamina.", 14.28, 0, 100000);
        HIT_DAMAGE = dbl(b, "vurus_hasari", "Titan kullanıcısının vuruş hasarı.", 15, 0, 100000);
        HIT_RANGE = dbl(b, "vurus_menzili", "Titan kullanıcısının vuruş menzili.", 8, 1, 100);
        PLAYER_CAP = dbl(b, "oyuncuya_en_fazla_hasar", "Titan kullanıcısının bir vuruşta oyuncuya verebileceği en fazla hasar.", 8, 0, 100000);
        ZIRHLI_RANGE = dbl(b, "zirhli_agir_vurus_menzili", "Zırhlı titanın ağır vuruş menzili.", 14, 1, 100);
        KICK_SALDIRI = dbl(b, "tekme_saldiri", "Saldırı titanının tekme hasarı.", 20, 0, 100000);
        KICK_ZIRHLI = dbl(b, "tekme_zirhli", "Zırhlı titanın tekme hasarı.", 20, 0, 100000);
        KICK_CENE = dbl(b, "hasar_cene", "Çene titanının hasar tabanı (atılma bunun 6 katı, geri tekme 4 katı).", 20, 0, 100000);
        KICK_DISI = dbl(b, "tekme_disi", "Dişi titanın tekme hasarı.", 27, 0, 100000);
        HEAVY_ZIRHLI = dbl(b, "agir_vurus_zirhli", "Zırhlı titanın ağır vuruş hasarı.", 80, 0, 100000);
        EAT_SALDIRI = dbl(b, "yeme_saldiri", "Saldırı titanının yeme hasarı.", 30, 0, 100000);
        EAT_ZIRHLI = dbl(b, "yeme_zirhli", "Zırhlı titanın yeme hasarı.", 30, 0, 100000);
        SAVAS_DAMAGE = dbl(b, "savas_cekici_hasari", "Savaş Çekici titanının temel hasarı.", 15, 0, 100000);
        DISI_KICK_RANGE = dbl(b, "disi_tekme_menzili", "Dişi titanın tekme menzili.", 10, 1, 100);
        CD_SIPER = dbl(b, "bekleme_siper", "Siper bekleme süresi.", 20, 0, 3600);
        SIPER_STAMINA = dbl(b, "siper_stamina", "Siperin stamina bedeli.", 300, 0, 100000);
        CD_NAPE = dbl(b, "bekleme_ense_koruma", "Ense koruma bekleme süresi.", 30, 0, 3600);
        CD_THORNS = dbl(b, "bekleme_savas_diken", "Savaş Çekici diken bekleme süresi.", 12, 0, 3600);
        CD_FIELD = dbl(b, "bekleme_savas_alan", "Savaş Çekici diken alanı bekleme süresi.", 12, 0, 3600);
        CD_IMPALE = dbl(b, "bekleme_savas_saplama", "Savaş Çekici saplama bekleme süresi.", 30, 0, 3600);
        CD_BLOCK = dbl(b, "bekleme_savas_kalkan", "Savaş Çekici kristal kalkan bekleme süresi.", 20, 0, 3600);
        CD_POUNCE = dbl(b, "bekleme_cene_atilma", "Çene atılma bekleme süresi.", 2, 0, 3600);
        CD_KICKBACK = dbl(b, "bekleme_cene_geri_tekme", "Çene geri tekme bekleme süresi.", 2, 0, 3600);
        CD_BARRAGE = dbl(b, "bekleme_cene_yaylim", "Çene yaylım bekleme süresi.", 7, 0, 3600);
        CD_CHOMP = dbl(b, "bekleme_cene_isirma", "Çene ısırma bekleme süresi.", 1.5, 0, 3600);
        CD_STOMP = dbl(b, "bekleme_zirhli_ezme", "Zırhlı yere vurma bekleme süresi.", 3, 0, 3600);
        CD_ZKICK = dbl(b, "bekleme_zirhli_tekme", "Zırhlı tekme bekleme süresi.", 3, 0, 3600);
        CD_HEAVY = dbl(b, "bekleme_zirhli_agir_vurus", "Zırhlı ağır vuruş bekleme süresi.", 11, 0, 3600);
        CD_WIRE = dbl(b, "bekleme_disi_tel_koparma", "Dişi tel koparma bekleme süresi.", 2, 0, 3600);
        CD_STEAM = dbl(b, "bekleme_kurucu_buhar", "Kurucu buhar bekleme süresi.", 35, 0, 3600);
        CD_FKICK = dbl(b, "bekleme_kurucu_tekme", "Kurucu tekme bekleme süresi.", 6.5, 0, 3600);
        CD_BLAST = dbl(b, "bekleme_kurucu_patlama", "Kurucu patlama bekleme süresi.", 35, 0, 3600);
        ROAR_RANGE = dbl(b, "kukreme_menzili", "Kükremenin dondurma menzili.", 40, 1, 1000);
        ROAR_TIME = dbl(b, "kukreme_suresi", "Kükremenin dondurma süresi.", 2, 0, 600);
        CD_ROAR = dbl(b, "bekleme_kukreme", "Kükreme bekleme süresi.", 30, 0, 3600);
        DISI_ROAR_RANGE = dbl(b, "disi_kukreme_menzili", "Dişi kükremesinin saf titan çağırma menzili.", 200, 1, 2000);
        DEFEAT_TIME = dbl(b, "yenilme_yorgunlugu", "Titanı yenilince yorgun kalma süresi (bu sürede dönüşemezsin).", 45, 0, 3600);
        BODY_DESPAWN = dbl(b, "bos_beden_kaybolma", "Boş kalan titan bedeninin kaybolma süresi.", 60, 1, 3600);
        SHIFT_BLAST = dbl(b, "donusum_patlamasi_buyuklugu", "Dönüşüm patlamasının büyüklük çarpanı (1 = şimdiki boyut).", 1.0, 0, 5);
        SHIFT_BLAST_MODE = b.comment("Dönüşüm patlaması blok kırsın mı? KURAL = mobGriefing kuralına uyar, HER_ZAMAN = her zaman kırar, ASLA = hiç kırmaz.")
                .defineEnum("donusum_patlamasi_blok_kirma", BlastMode.KURAL);
        add(SHIFT_BLAST_MODE);
        FOUNDER_BLAST = dbl(b, "kurucu_patlamasi_buyuklugu", "Kurucu patlamasının büyüklük çarpanı (1 = şimdiki boyut).", 1.0, 0, 5);
        b.pop();

        b.push("saf_titanlar");
        PT_SIGHT = dbl(b, "gorme_menzili", "Saf titanların hedef görme menzili.", 64, 1, 512);
        PT_LOSE = dbl(b, "hedef_birakma_mesafesi", "Saf titanın hedefi bıraktığı mesafe.", 160, 1, 2000);
        PT_HOLD = dbl(b, "tutma_suresi", "Yakaladığını ısırmadan önce tutma süresi.", 4, 0, 600);
        PT_BITES = intv(b, "isirik_sayisi", "Yakalananın kaç ısırıkta öldüğü.", 7, 1, 100);
        PT_GRAB_CD = dbl(b, "yakalama_bekleme", "Yakalama bekleme süresi.", 3, 0, 600);
        PT_BLIND = dbl(b, "kor_kalma_suresi", "Gözleri kesilen saf titanın göremediği süre.", 12, 0, 600);
        PT_HITS_1 = intv(b, "olum_puani_1", "Titan kullanıcısının saf titanı vurarak öldürmesi için gereken puan (gövde vuruşu 2, ense vuruşu 4 puan). Sürüngen, Connie'nin Babası.", 2, 1, 1000);
        PT_HITS_2 = intv(b, "olum_puani_2", "Küçük, Sawney, Bıyıklı, Sarı titanlar için gereken puan.", 3, 1, 1000);
        PT_HITS_3 = intv(b, "olum_puani_3", "Hüzünlü titan ve benzerleri için gereken puan.", 4, 1, 1000);
        PT_HITS_4 = intv(b, "olum_puani_4", "Şişko, Anormal, Tropikal, Sakallı titanlar için gereken puan.", 6, 1, 1000);
        PT_HITS_5 = intv(b, "olum_puani_5", "Saf Titan ve Fritz Titanı için gereken puan.", 8, 1, 1000);
        PT_VS_SHIFTER = dbl(b, "kullaniciya_hasar", "Saf titanın titan kullanıcısına verdiği taban hasar (üstüne titanın boyu eklenir).", 8, 0, 100000);
        PT_TOSS = dbl(b, "firlatma_hasari", "Fırlatılan saf titanın çarptığına verdiği hasar.", 15, 0, 100000);
        b.pop();

        b.push("manevra");
        ODM_DURABILITY = intv(b, "dayaniklilik", "Manevra teçhizatının dayanıklılığı.", 2000, 1, 1000000);
        TANGLE_CHANCE = dbl(b, "takilma_ihtimali", "Dayanıklılık %50 altındayken en fazla takılma ihtimali.", 0.25, 0, 1);
        UNTANGLE_MIN = dbl(b, "cozme_suresi_en_az", "Takılmayı çözme süresi (en az).", 1, 0, 60);
        UNTANGLE_MAX = dbl(b, "cozme_suresi_en_fazla", "Takılmayı çözme süresi (en fazla).", 5, 0, 60);
        RAIN_SLIP = dbl(b, "yagmur_kayma_ihtimali", "Yağmurda kancanın kayma ihtimali.", 0.25, 0, 1);
        GAS_CAPACITY = intv(b, "gaz_kapasitesi", "Gaz tüpü kapasitesi.", 500, 1, 100000);
        GAS_NORMAL = intv(b, "gaz_normal", "Normal çekişte harcanan gaz.", 1, 0, 1000);
        GAS_BOOST = intv(b, "gaz_boost", "Boost'ta harcanan gaz.", 3, 0, 1000);
        GAS_INTERVAL = dbl(b, "gaz_harcama_sikligi", "Gazın kaç saniyede bir harcandığı.", 0.5, 0.05, 60);
        ICE_GAS = intv(b, "buz_tasi_gazi", "Bir buz patlama taşının doldurduğu gaz.", 25, 0, 100000);
        BLADE_DAMAGE = dbl(b, "kilic_hasari", "Kılıç hasarı.", 7, 0, 1000);
        BLADE_WEAR = intv(b, "kilic_asinmasi", "Kılıcın kaç vuruşta köreldiği.", 40, 1, 100000);
        HOOK_RANGE = dbl(b, "kanca_menzili", "Kancanın en uzak menzili.", 250, 1, 1000);
        BOOT_FALL = dbl(b, "bot_dusme_azaltma", "Manevra botlarının düşme hasarını azaltma oranı.", 0.9, 0, 1);
        b.pop();

        b.push("kurucu");
        CMD_RANGE = dbl(b, "emir_menzili", "Kurucu emirlerinin menzili.", 250, 1, 2000);
        CMD_RANGE_YMIR = dbl(b, "emir_menzili_ymir", "Ymir'in emir menzili.", 300, 1, 2000);
        STEAM_PUSH = dbl(b, "buhar_itme_menzili", "Koordinat kükremesi ve buharın itme menzili.", 100, 1, 1000);
        b.pop();

        b.push("kelepce");
        CUFF_TIME = dbl(b, "kelepceleme_suresi", "Kelepçeleme süresi.", 2.5, 0.05, 60);
        CUFF_BREAK = dbl(b, "kirma_suresi", "Kelepçeyi eğilerek kırma süresi.", 30, 1, 3600);
        CUFF_HIT_RESET = b.comment("Kelepçe kırılırken vurulunca kırma sayacı sıfırlansın mı?").define("vurulunca_sifirla", true);
        add(CUFF_HIT_RESET);
        b.pop();

        b.push("emirler");
        ROYAL_SCREAM_RANGE = dbl(b, "kraliyet_cigligi_menzili", "Kraliyet Çığlığı menzili.", 96, 1, 1000);
        CD_SASAGEYO = dbl(b, "bekleme_sasageyo", "Sasageyo bekleme süresi.", 8, 0, 3600);
        CD_HUCUM = dbl(b, "bekleme_hucum", "Hücum bekleme süresi.", 8, 0, 3600);
        CD_ERWIN = dbl(b, "bekleme_erwin", "Erwin'in Konuşması bekleme süresi.", 60, 0, 36000);
        CD_ROYAL_SCREAM = dbl(b, "bekleme_kraliyet_cigligi", "Kraliyet Çığlığı bekleme süresi.", 8, 0, 3600);
        ERWIN_RANGE = dbl(b, "erwin_menzili", "Erwin'in Konuşmasının hız verdiği menzil.", 100, 1, 1000);
        ERWIN_TIME = dbl(b, "erwin_suresi", "Erwin'in Konuşmasının hız etkisi süresi.", 60, 0, 3600);
        CD_ADRENALINE = dbl(b, "bekleme_adrenalin", "Adrenalin Patlaması bekleme süresi.", 600, 0, 36000);
        ADRENALINE_TIME = dbl(b, "savas_icgudusu_suresi", "Ackerman Savaş İçgüdüsü gücünün en uzun süresi (Adrenalin Patlaması bunu doldurur).", 30, 1, 3600);
        b.pop();

        b.push("diger");
        BLEED_TIME = dbl(b, "kanama_suresi", "Kanama süresi.", 180, 1, 36000);
        HEIR_RANGE = dbl(b, "varis_menzili", "Güç aktarımında varis arama menzili.", 300, 1, 10000);
        REROLL_ROYAL = intv(b, "kan_kraliyet_ihtimali", "Kan yeniden belirlemede Kraliyet çıkma ihtimali (yüzde).", 20, 0, 100);
        REROLL_ACKERMAN = intv(b, "kan_ackerman_ihtimali", "Kan yeniden belirlemede Ackerman çıkma ihtimali (yüzde).", 20, 0, 100);
        OATH_OFFER = dbl(b, "kan_yemini_teklif_suresi", "Kan yemini teklifinin geçerli kaldığı süre.", 60, 1, 3600);
        OATH_RITUAL = dbl(b, "kan_yemini_rituel_suresi", "Kan yemini ritüelinin süresi.", 10, 1, 600);
        FLARE_CD = dbl(b, "fisek_bekleme", "İşaret fişeği bekleme süresi.", 1.25, 0, 600);
        FLARE_DAMAGE = dbl(b, "fisek_hasari", "İşaret fişeğinin çarptığına verdiği hasar.", 6, 0, 1000);
        VILLAGER_EXHAUST = dbl(b, "koylu_yorgunlugu", "Köylü titanının yenildikten sonraki yorgunluk süresi.", 45, 0, 3600);
        VILLAGER_SCAN = dbl(b, "koylu_tehdit_menzili", "Köylü titanlarının tehdit tarama menzili.", 34, 1, 256);
        b.pop();

        SPEC = b.build();
    }

    private static ForgeConfigSpec.DoubleValue dbl(ForgeConfigSpec.Builder b, String key, String comment, double def, double min, double max) {
        ForgeConfigSpec.DoubleValue v = b.comment(comment).defineInRange(key, def, min, max);
        add(v);
        return v;
    }

    private static ForgeConfigSpec.IntValue intv(ForgeConfigSpec.Builder b, String key, String comment, int def, int min, int max) {
        ForgeConfigSpec.IntValue v = b.comment(comment).defineInRange(key, def, min, max);
        add(v);
        return v;
    }

    private static void add(ForgeConfigSpec.ConfigValue<?> v) {
        INDEX.put(v, ALL.size());
        ALL.add(v);
    }

    // ---------- Okuma ----------

    private static double raw(ForgeConfigSpec.ConfigValue<?> v) {
        Object o;
        try {
            o = v.get();
        } catch (IllegalStateException e) {
            o = v.getDefault();
        }
        if (o instanceof Number n) return n.doubleValue();
        if (o instanceof Boolean bo) return bo ? 1.0 : 0.0;
        if (o instanceof Enum<?> en) return en.ordinal();
        return 0.0;
    }

    private static double num(ForgeConfigSpec.ConfigValue<?> v) {
        double[] s = synced;
        if (s != null) {
            Integer i = INDEX.get(v);
            if (i != null && i < s.length) return s[i];
        }
        return raw(v);
    }

    public static double d(ForgeConfigSpec.DoubleValue v) {
        return num(v);
    }

    public static float f(ForgeConfigSpec.DoubleValue v) {
        return (float) num(v);
    }

    public static int i(ForgeConfigSpec.IntValue v) {
        return (int) Math.round(num(v));
    }

    /** Saniye cinsinden değeri tick'e çevirir. */
    public static int ticks(ForgeConfigSpec.DoubleValue v) {
        return Math.max(0, (int) Math.round(num(v) * 20.0));
    }

    public static boolean bool(ForgeConfigSpec.BooleanValue v) {
        return num(v) != 0.0;
    }

    public static BlastMode blastMode() {
        int o = (int) Math.round(num(SHIFT_BLAST_MODE));
        BlastMode[] all = BlastMode.values();
        return all[Math.max(0, Math.min(all.length - 1, o))];
    }

    // ---------- Senkron ----------

    /** Sunucu: bütün değerler (istemciye gönderilir). */
    public static double[] snapshot() {
        double[] out = new double[ALL.size()];
        for (int k = 0; k < out.length; k++) out[k] = raw(ALL.get(k));
        return out;
    }

    /** İstemci: sunucudan gelen değerler. */
    public static void applySynced(double[] values) {
        synced = values;
    }

    /** İstemci: sunucudan çıkınca yerel dosyaya dön. */
    public static void clearSynced() {
        synced = null;
    }
}
