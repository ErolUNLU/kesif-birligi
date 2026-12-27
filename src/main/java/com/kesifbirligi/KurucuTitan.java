package com.kesifbirligi;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Spring DAoT eklentisi FoundingTitanEntity: Saldırı Titanı iskeletinde, 15 blokluk turuncu derili Kurucu Titan.
 * Kraliyet kanı olmayan Kurucu'nun formu: 1 yere vurma, 2 tekme, 3 korunma, 7 tutma. Can 1000.
 */
public class KurucuTitan extends SaldiriTitan {
    public KurucuTitan(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createFoundingAttributes() {
        return createAttackAttributes().add(Attributes.MAX_HEALTH, 1000.0);
    }

    @Override
    public String titanName() {
        return "Kurucu Titan";
    }

    /** Uyanmamış Kurucu varyantı: Frieda'nın Titanı (Spring DAoT modeli, morumsu saç; sadece görünüş). */
    public static final String FRIEDA_TAG = "founding_variant_frieda";

    @Override
    public String modelName() {
        return attackVariant() == 1 ? "friedatitan" : "foundingtitan";
    }

    /** Sertleşince elleri ve bilekleri kristal (Kurucu Titan ve Frieda'nın kendi sertleşmiş el dokusu). */
    @Override
    public String textureName() {
        return displayedHardening() == 0 ? modelName() : modelName() + "_hardened_hands";
    }

    /** Frieda modeli Kurucu Titan'ın animasyonlarını kullanır. */
    @Override
    public String animationName() {
        return attackVariant() == 1 ? "foundingtitan" : modelName();
    }

    public static int friedaOf(net.minecraft.world.entity.Entity e) {
        return e.getTags().contains(FRIEDA_TAG) ? 1 : 0;
    }

    @Override
    protected double configHealth() {
        return KbConfig.d(KbConfig.HP_KURUCU);
    }

    @Override
    protected double runSpeed() {
        // Uyanmış Kurucu'nun bedenleri daha hızlı koşar
        return bonus(B_AWAKE) ? 1.0 : super.runSpeed();
    }

    /** Eklentinin foundingtitan modeli: ense ve göz 1 piksel aşağıda. */
    @Override
    protected Vec3 napeModel() {
        return new Vec3(0.0, 206.32163 / 16.0, 15.43737 / 16.0);
    }

    @Override
    protected Vec3 eyeModel() {
        return new Vec3(0.0, 224.32163 / 16.0, -14.56263 / 16.0);
    }

    /** Bu formda kullanılabilen yuva: 1 yere vurma, 2 tekme, 3 korunma, 4 tutma. */
    protected boolean slotAllowed(int slot) {
        return slot >= 1 && slot <= 4;
    }

    /** Eldian Kurucu: tutma 4. tuşta (Saldırı Titanı'nda 7). */
    protected int mapSlot(int slot) {
        return slot == 4 ? 7 : slot;
    }

    @Override
    public void ability(ServerPlayer player, int slot, int target) {
        if (!slotAllowed(slot)) return;
        super.ability(player, mapSlot(slot), target);
    }

    /** Kurucu'nun yüz izi (Saldırı izinden farklı). */
    @Override
    public String markType() {
        return "founding";
    }
}
