package com.kesifbirligi;

import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class Net {
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(KesifBirligi.MODID, "main"), () -> "1", "1"::equals, "1"::equals);

    /** İstemcideki kimlik kopyası. */
    public static final Map<UUID, IdentityData.Identity> CLIENT = new HashMap<>();

    public record Sync(Map<UUID, IdentityData.Identity> map) {}

    public record Open(boolean readOnly) {}

    public record Submit(String first, String surname, int height) {}

    public record OpenSurname() {}

    public record Choose(String surname) {}

    /** -1: çarkı iste, diğerleri: çarktan seçilen emir. */
    public record Action(int id) {}

    public record Wheel(int mask, int[] cooldowns, boolean awake, boolean following, int titanState) {}

    /** Titana isim verme ekranını aç (sunucu -> istemci) ve girilen ismi gönder (istemci -> sunucu). */
    public record NameOpen(int id, String name) {}

    public record NameSet(int id, String name) {}

    /** Seçili titan (istemcide hafifçe parlar), -1 seçim yok. */
    /** Seçili titanların varlık numaraları; exclude: "Seçililer hariç" modu. */
    public record Selected(int[] ids, boolean exclude) {}

    public record ListRequest() {}

    /** flags: 1 nöbette, 2 seni avucunda taşıyor, 4 seni omzunda taşıyor. */
    public record TitanEntry(int id, String name, String kind, String state, int x, int y, int z, String dim, boolean selected, boolean here, int flags) {}

    /** Titanlarım menüsündeki buton: 0 seç, 2 beni koru, 3 omzuna al, 4 nöbet. id -1: seçimi kaldır. */
    public record TitanAction(int id, int action) {}

    public record TitanList(List<TitanEntry> entries, boolean exclude) {}

    public record SelectTitan(int id) {}

    /** Kurucu emir ekranı açık mı, seçili titan sayısı ve menzil (sunucu -> istemci). */
    public record KurucuHud(boolean open, int selected, int range, int flags, int summonCooldown) {}

    /** İnsan halindeki Kurucu'nun emir tuşu: 1-5 emir, 9 kapat (istemci -> sunucu). */
    public record KurucuCmd(int slot) {}

    /** Kurucu'nun Titanlar menüsü: bütün titanlar (sunucu -> istemci). flags: 1 titan kullanıcısı. */
    public record KurucuList(List<TitanEntry> entries, int range, boolean exclude) {}

    /** Titanlar menüsündeki buton: 0 seç/bırak; id -1: seçimi kaldır (istemci -> sunucu). */
    public record KurucuAction(int id, int action) {}

    /** Dönüşüm denemesi: X tuşu (istemci -> sunucu) ve efekt aşamaları (sunucu -> istemci). */
    public record ShiftRequest() {}

    /** Titan halindeyken girdi: 0 saldırı, 1 zıplama, 2/3 koşma başla/bitti, 4/5 sağ tık basıldı/bırakıldı, 6/7 eğilme. */
    public record ShifterInput(int action) {}

    /** Kaçınma efekti (sunucu -> istemci): ses, toz ve binicinin kamerasında savrulma. */
    public record ShifterDodgeFx(int titanId, float dirX, float dirZ) {}

    /** Şifter yüz izi durumu (sunucu -> istemci); type boşsa iz silinir. */
    public record ShifterMarkSync(UUID player, String type, long dismountedAt, long fadeStart) {}
    /** DAoT ShiftLightningPayload: bu şimşek dönüşüm şimşeği, sarı çizilsin. */
    public record ShiftBolt(int boltId) {}
    /** DAoT HammerBoneSyncPayload: Savaş Çekici'nin çekiç başının yeri (istemci modelden). */
    public record HammerSync(int titanId, double x, double y, double z) {}

    /** Titan yeteneği (1-9); target: kilitlenilen varlık (Çene atılması), -1 yok. */
    /** Yetenek tuşu: slot 1-9, page 0/1 (0 tuşuyla değişen sayfa). */
    public record ShifterAbility(int slot, int target, int page) {}

    /** Yetenek yerleşimi (sunucu -> istemci): 18 yuva, güçler (alındığı sırayla), Kurucu bedeni. */
    public record LoadoutSync(int[] slots, int[] powers, int kurucuForm, int body, boolean bodySelect, boolean involuntary) {}

    /** Kraliyet Emirleri listesi açık/kapalı (istemci) ve emir (sunucu). */
    public record RoyalHud(boolean open) {}

    public record RoyalCmd(int slot) {}

    /** Dişi Titan telleri kopardı: bu kadar tick Manevra kullanılamaz. */
    public record OdmJam(int ticks) {}

    /** Köylü Mührü: paneli aç (S→C) ve kısıtları kaydet (C→S). */
    public record SealOpen(int entityId, String name, int flags) {}

    public record SealSet(int entityId, int flags) {}

    /** Büyük günlük ekranını aç. kind 0 hazır kitap (key), 1 yazılabilir (id + metin). lectern: kürsüden açıldıysa yeri. */
    public record JournalOpen(int kind, String key, java.util.UUID id, String text, boolean signed, String title,
                              boolean editable, net.minecraft.core.BlockPos lectern) {}

    /** Yazılabilir günlüğün metni, parça parça (istemciden sunucuya paket sınırı yüzünden). */
    public record JournalSave(java.util.UUID id, int index, int total, String part) {}

    public record JournalSign(java.util.UUID id, String title) {}

    public record JournalTake(net.minecraft.core.BlockPos pos) {}
    /** Kurucu: menzildeki insan halindeki titan gücü taşıyanlar (oyuncu ve köylü). */
    public record KurucuGlow(int[] ids) {}

    /** Sunucu ayarları (KbConfig) istemciye. */
    public record ConfigSync(double[] values) {}

    /** Güç devralma sahnesi (istemci): kararma ve Yollar anı. */
    public record InheritVision(String names) {}

    /** K ekranı: istemsiz dönüşümü aç/kapa. */
    public record InvoluntaryToggle() {}

    /** Admin titan paneli: her güç bir satır; awake -1 yok, 0 uyumadı, 1 uyandı, 2 kraliyet kanı; crystal -1 yok. */
    /** nape: -1 yok, 0 koza (otomatik), 1 ense (otomatik), 2 koza (seçili), 3 ense (seçili). */
    public record PanelRow(int power, String holder, boolean villager, boolean online, int order, String variant, int awake, int crystal, int nape) {}

    /** hardening: 0 kapalı, 1 açık (iksir), 2 doğuştan. */
    public record PanelPlayer(java.util.UUID id, String name, int[] powers, boolean sealed, int hardening, int stamina, boolean injected) {}

    /** Kontrol: gücü olan köylü (yer: koordinat ya da yüklü değil). */
    public record PanelVillager(java.util.UUID id, int power, String where, String name, int mode, int side, boolean autoRevert,
                                int stamina, boolean shifted, String status, int difficulty, int hardening) {}

    /** Kontrol: dokunulmaz biri. */
    public record PanelProtected(java.util.UUID id, String name, String by) {}

    /** Kontrol: omurilik sıvısı enjekte edilmiş biri. */
    public record PanelInjected(java.util.UUID id, String name, String source, boolean owner, boolean transforming) {}

    public record PanelData(List<PanelRow> rows, List<PanelPlayer> players, int crystalSeconds, List<PanelVillager> villagers,
                            List<PanelInjected> injected, List<PanelProtected> protectedList) {}

    public record PanelAction(int action, int power, java.util.UUID target, java.util.UUID extra) {}

    /** Başka gücün yeteneklerinin ekran bilgisi: dörtlüler halinde ref, kalan, toplam, açık. */
    public record CrossHud(int[] data) {}

    /** Uyanmış Kurucu'nun K menüsünden seçtiği beden (güç sırası). */
    public record KurucuBody(int power) {}

    /** Yollar'a götür listesi: oyuncu, Yollar'da mı, seçili (hareket edip konuşabilir) mi. */
    public record PathsEntry(java.util.UUID id, String name, boolean member, boolean allowed) {}

    public record PathsList(List<PathsEntry> entries, boolean inside) {}

    /** Konak ekranı butonu: 0 Gir/Çık, 1 Herkesi Götür. */
    public record PathsAction(int action) {}

    public record PathsBring(List<java.util.UUID> ids) {}

    /** Yetenek ekranından kaydet (istemci -> sunucu); boş dizi: varsayılana dön. */
    public record LoadoutSet(int[] slots) {}

    /** Titan mankeninin ense/göz kemik konumları (istemci -> sunucu). */
    public record DummySync(int id, double nx, double ny, double nz, double ex, double ey, double ez) {}

    public record ShiftBite(int entityId) {}
    /** Bıçakla el kesme animasyonu. */
    public record KnifeCut(int entityId) {}

    /** quiet: kesik elle anında dönüşüm (ses ve ön dönüşüm efekti yok, sadece kamera). */
    public record ShiftPreshift(int entityId, boolean nuke, boolean quiet) {}

    public record ShiftBoom(int entityId, double x, double y, double z, int type) {}

    /** Şifter dayanıklılığı (stamina < 0: bar gizlenir). */
    public record StaminaSync(float stamina, float max, boolean beast) {}

    /** Ense sayaçları (herkesinki). */
    public record NapeSync(Map<UUID, Integer> map) {}

    public record Power(int percent, boolean active) {}

    public record Shake(int ticks, float intensity) {}

    public record HoodSync(UUID id, boolean up) {}

    public record Dark(int ticks, float strength) {}

    public record CuffSync(UUID id, boolean cuffed) {}

    public record OpenCard(UUID owner) {}

    /** R tuşu: bıçak tak / çıkar. */
    public record Reload() {}

    /** ODM: istemcinin kanca durumu (sunucu diğer oyunculara iletir). */
    public record HookUpdate(boolean leftActive, boolean leftExtending, boolean leftRetracting, double lx, double ly, double lz,
                             double lsx, double lsy, double lsz, boolean rightActive, boolean rightExtending, boolean rightRetracting,
                             double rx, double ry, double rz, double rsx, double rsy, double rsz, boolean boosting,
                             int leftEntity, int rightEntity) {
        void write(net.minecraft.network.FriendlyByteBuf b) {
            b.writeBoolean(leftActive); b.writeBoolean(leftExtending); b.writeBoolean(leftRetracting);
            b.writeDouble(lx); b.writeDouble(ly); b.writeDouble(lz); b.writeDouble(lsx); b.writeDouble(lsy); b.writeDouble(lsz);
            b.writeBoolean(rightActive); b.writeBoolean(rightExtending); b.writeBoolean(rightRetracting);
            b.writeDouble(rx); b.writeDouble(ry); b.writeDouble(rz); b.writeDouble(rsx); b.writeDouble(rsy); b.writeDouble(rsz);
            b.writeBoolean(boosting); b.writeInt(leftEntity); b.writeInt(rightEntity);
        }

        static HookUpdate read(net.minecraft.network.FriendlyByteBuf b) {
            return new HookUpdate(b.readBoolean(), b.readBoolean(), b.readBoolean(),
                    b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(),
                    b.readBoolean(), b.readBoolean(), b.readBoolean(),
                    b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(),
                    b.readBoolean(), b.readInt(), b.readInt());
        }
    }

    /** ODM: bir oyuncunun kanca durumu (diğer oyuncuların ekranında tel çizmek için). */
    public record HookSync(int playerId, HookUpdate data) {}

    /** ODM: istemcide harcanan gaz. */
    public record GasSync(int gas) {}

    /** Manevra dayanıklılığı (istemci aşındırır). */
    public record OdmWear(int durability) {}

    /** Manevrayla çarpılan camlar. */
    public record GlassBreak(long[] positions) {}

    /** Zeke'nin Gözlüğü: parlayacak varlık kimlikleri. */
    public record ZekeGlow(int[] ids) {}

    /** Kelepçeli oyuncular (istemci tarafı). */
    public static final java.util.Set<UUID> CUFFED = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());

    /** Kapüşonu takılı olan oyuncular (istemci tarafı). */
    public static final java.util.Set<UUID> HOODED = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());

    public static void register() {
        CHANNEL.registerMessage(14, HookUpdate.class, HookUpdate::write, HookUpdate::read, (m, ctx) -> {
            ctx.get().enqueueWork(() -> Odm.onHookUpdate(ctx.get().getSender(), m));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(15, HookSync.class, (m, buf) -> {
            buf.writeInt(m.playerId());
            m.data().write(buf);
        }, buf -> new HookSync(buf.readInt(), HookUpdate.read(buf)), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> OdmClient.remoteSync(m)));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(16, GasSync.class, (m, buf) -> buf.writeInt(m.gas()), buf -> new GasSync(buf.readInt()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> Odm.onGasSync(ctx.get().getSender(), m.gas()));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(17, ZekeGlow.class, (m, buf) -> buf.writeVarIntArray(m.ids()), buf -> new ZekeGlow(buf.readVarIntArray()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ZekeGlowClient.receive(m.ids())));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(18, NameOpen.class, (m, buf) -> {
            buf.writeVarInt(m.id());
            buf.writeUtf(m.name());
        }, buf -> new NameOpen(buf.readVarInt(), buf.readUtf()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> TitanScreens.openName(m)));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(19, NameSet.class, (m, buf) -> {
            buf.writeVarInt(m.id());
            buf.writeUtf(m.name(), 64);
        }, buf -> new NameSet(buf.readVarInt(), buf.readUtf(64)), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> TitanControl.setName(p, m.id(), m.name()));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(20, Selected.class, (m, buf) -> {
            buf.writeVarIntArray(m.ids());
            buf.writeBoolean(m.exclude());
        }, buf -> new Selected(buf.readVarIntArray(), buf.readBoolean()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ZekeGlowClient.selected(m.ids(), m.exclude())));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(21, ListRequest.class, (m, buf) -> {
        }, buf -> new ListRequest(), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> TitanControl.sendList(p));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(22, TitanList.class, (m, buf) -> {
            buf.writeBoolean(m.exclude());
            buf.writeCollection(m.entries(), (b, e) -> {
            b.writeVarInt(e.id());
            b.writeUtf(e.name());
            b.writeUtf(e.kind());
            b.writeUtf(e.state());
            b.writeVarInt(e.x());
            b.writeVarInt(e.y());
            b.writeVarInt(e.z());
            b.writeUtf(e.dim());
            b.writeBoolean(e.selected());
            b.writeBoolean(e.here());
            b.writeVarInt(e.flags());
            });
        }, buf -> {
            boolean exclude = buf.readBoolean();
            return new TitanList(buf.readList(b -> new TitanEntry(b.readVarInt(), b.readUtf(), b.readUtf(), b.readUtf(),
                    b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readUtf(), b.readBoolean(), b.readBoolean(), b.readVarInt())), exclude);
        }, (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> TitanScreens.openList(m)));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(23, SelectTitan.class, (m, buf) -> buf.writeVarInt(m.id()), buf -> new SelectTitan(buf.readVarInt()), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> TitanControl.selectById(p, m.id()));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(24, TitanAction.class, (m, buf) -> {
            buf.writeVarInt(m.id());
            buf.writeVarInt(m.action());
        }, buf -> new TitanAction(buf.readVarInt(), buf.readVarInt()), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> TitanControl.action(p, m.id(), m.action()));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(25, NapeSync.class, (m, buf) -> buf.writeMap(m.map(), (b, id) -> b.writeUUID(id), (b, n) -> b.writeVarInt(n)),
                buf -> new NapeSync(buf.readMap(b -> b.readUUID(), b -> b.readVarInt())), (m, ctx) -> {
                    ctx.get().enqueueWork(() -> {
                        NapeStats.CLIENT.clear();
                        NapeStats.CLIENT.putAll(m.map());
                    });
                    ctx.get().setPacketHandled(true);
                });
        CHANNEL.registerMessage(26, StaminaSync.class, (m, buf) -> {
            buf.writeFloat(m.stamina());
            buf.writeFloat(m.max());
            buf.writeBoolean(m.beast());
        }, buf -> new StaminaSync(buf.readFloat(), buf.readFloat(), buf.readBoolean()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> StaminaHud.receive(m)));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(27, ShiftRequest.class, (m, buf) -> {
        }, buf -> new ShiftRequest(), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> ShiftEffect.request(p));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(28, ShiftBite.class, (m, buf) -> buf.writeVarInt(m.entityId()), buf -> new ShiftBite(buf.readVarInt()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ShiftClient.bite(m.entityId())));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(29, ShiftPreshift.class, (m, buf) -> {
            buf.writeVarInt(m.entityId());
            buf.writeBoolean(m.nuke());
            buf.writeBoolean(m.quiet());
        }, buf -> new ShiftPreshift(buf.readVarInt(), buf.readBoolean(), buf.readBoolean()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ShiftClient.preshift(m.entityId(), m.nuke(), m.quiet())));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(30, ShiftBoom.class, (m, buf) -> {
            buf.writeVarInt(m.entityId());
            buf.writeDouble(m.x());
            buf.writeDouble(m.y());
            buf.writeDouble(m.z());
            buf.writeVarInt(m.type());
        }, buf -> new ShiftBoom(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readVarInt()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ShiftClient.boom(m.entityId(), m.x(), m.y(), m.z(), m.type())));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(32, ShifterInput.class, (m, buf) -> buf.writeVarInt(m.action()), buf -> new ShifterInput(buf.readVarInt()), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (p != null && p.getVehicle() instanceof ShifterTitan titan) titan.input(p, m.action());
            });
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(33, ShifterAbility.class, (m, buf) -> {
            buf.writeVarInt(m.slot());
            buf.writeVarInt(m.target());
            buf.writeVarInt(m.page());
        }, buf -> new ShifterAbility(buf.readVarInt(), buf.readVarInt(), buf.readVarInt()), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (p != null && p.getVehicle() instanceof ShifterTitan titan && titan.isShifter(p) && titan.getControllingPassenger() == p
                        && m.slot() >= 1 && m.slot() <= 9 && !titan.founderLocked()) {
                    AbilityLoadout.use(p, titan, m.page(), m.slot(), m.target());
                }
            });
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(34, ShifterDodgeFx.class, (m, buf) -> {
            buf.writeVarInt(m.titanId());
            buf.writeFloat(m.dirX());
            buf.writeFloat(m.dirZ());
        }, buf -> new ShifterDodgeFx(buf.readVarInt(), buf.readFloat(), buf.readFloat()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ShifterDodgeClient.effect(m)));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(35, ShifterMarkSync.class, (m, buf) -> {
            buf.writeUUID(m.player());
            buf.writeUtf(m.type());
            buf.writeLong(m.dismountedAt());
            buf.writeLong(m.fadeStart());
        }, buf -> new ShifterMarkSync(buf.readUUID(), buf.readUtf(), buf.readLong(), buf.readLong()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ShifterMarks.receive(m)));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(36, ShiftBolt.class, (m, buf) -> buf.writeVarInt(m.boltId()),
                buf -> new ShiftBolt(buf.readVarInt()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ShiftBoltClient.mark(m.boltId())));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(37, HammerSync.class, (m, buf) -> {
            buf.writeVarInt(m.titanId());
            buf.writeDouble(m.x());
            buf.writeDouble(m.y());
            buf.writeDouble(m.z());
        }, buf -> new HammerSync(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble()), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (p != null && p.level().getEntity(m.titanId()) instanceof SavasCekiciTitan titan && titan.distanceToSqr(p) <= 4096.0) {
                    titan.syncHammer(new net.minecraft.world.phys.Vec3(m.x(), m.y(), m.z()));
                }
            });
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(42, LoadoutSync.class, (m, buf) -> {
            buf.writeVarIntArray(m.slots());
            buf.writeVarIntArray(m.powers());
            buf.writeVarInt(m.kurucuForm());
            buf.writeVarInt(m.body());
            buf.writeBoolean(m.bodySelect());
            buf.writeBoolean(m.involuntary());
        }, buf -> new LoadoutSync(buf.readVarIntArray(), buf.readVarIntArray(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readBoolean()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> AbilityLoadoutClient.sync(m)));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(54, RoyalHud.class, (m, buf) -> buf.writeBoolean(m.open()), buf -> new RoyalHud(buf.readBoolean()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> KraliyetClient.hud(m.open())));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(55, RoyalCmd.class, (m, buf) -> buf.writeVarInt(m.slot()), buf -> new RoyalCmd(buf.readVarInt()), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (p != null && m.slot() >= 1 && m.slot() <= 9) KraliyetEmir.command(p, m.slot());
            });
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(57, OdmWear.class, (m, buf) -> buf.writeVarInt(m.durability()), buf -> new OdmWear(buf.readVarInt()), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> Odm.onWearSync(p, m.durability()));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(58, GlassBreak.class, (m, buf) -> buf.writeLongArray(m.positions()), buf -> new GlassBreak(buf.readLongArray(new long[8])), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> Odm.onGlassBreak(p, m.positions()));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(60, SealOpen.class, (m, buf) -> {
            buf.writeVarInt(m.entityId());
            buf.writeUtf(m.name(), 256);
            buf.writeVarInt(m.flags());
        }, buf -> new SealOpen(buf.readVarInt(), buf.readUtf(256), buf.readVarInt()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> VillagerSealClient.open(m.entityId(), m.name(), m.flags())));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(61, SealSet.class, (m, buf) -> {
            buf.writeVarInt(m.entityId());
            buf.writeVarInt(m.flags());
        }, buf -> new SealSet(buf.readVarInt(), buf.readVarInt()), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> VillagerSeal.apply(p, m.entityId(), m.flags()));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(62, JournalOpen.class, (m, buf) -> {
            buf.writeVarInt(m.kind());
            buf.writeUtf(m.key(), 64);
            buf.writeBoolean(m.id() != null);
            if (m.id() != null) buf.writeUUID(m.id());
            buf.writeUtf(m.text(), Journal.MAX_TEXT);
            buf.writeBoolean(m.signed());
            buf.writeUtf(m.title(), 64);
            buf.writeBoolean(m.editable());
            buf.writeBoolean(m.lectern() != null);
            if (m.lectern() != null) buf.writeBlockPos(m.lectern());
        }, buf -> {
            int kind = buf.readVarInt();
            String key = buf.readUtf(64);
            java.util.UUID id = buf.readBoolean() ? buf.readUUID() : null;
            String text = buf.readUtf(Journal.MAX_TEXT);
            boolean signed = buf.readBoolean();
            String title = buf.readUtf(64);
            boolean editable = buf.readBoolean();
            net.minecraft.core.BlockPos pos = buf.readBoolean() ? buf.readBlockPos() : null;
            return new JournalOpen(kind, key, id, text, signed, title, editable, pos);
        }, (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> JournalClient.open(m)));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(63, JournalSave.class, (m, buf) -> {
            buf.writeUUID(m.id());
            buf.writeVarInt(m.index());
            buf.writeVarInt(m.total());
            buf.writeUtf(m.part(), Journal.CHUNK);
        }, buf -> new JournalSave(buf.readUUID(), buf.readVarInt(), buf.readVarInt(), buf.readUtf(Journal.CHUNK)), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> Journal.receiveChunk(p, m.id(), m.index(), m.total(), m.part()));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(64, JournalSign.class, (m, buf) -> {
            buf.writeUUID(m.id());
            buf.writeUtf(m.title(), 64);
        }, buf -> new JournalSign(buf.readUUID(), buf.readUtf(64)), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> Journal.sign(p, m.id(), m.title()));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(65, JournalTake.class, (m, buf) -> buf.writeBlockPos(m.pos()), buf -> new JournalTake(buf.readBlockPos()), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> Journal.take(p, m.pos()));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(66, KurucuGlow.class, (m, buf) -> buf.writeVarIntArray(m.ids()), buf -> new KurucuGlow(buf.readVarIntArray()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ZekeGlowClient.founder(m.ids())));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(59, ConfigSync.class, (m, buf) -> {
            buf.writeVarInt(m.values().length);
            for (double v : m.values()) buf.writeDouble(v);
        }, buf -> {
            int n = Math.min(4096, buf.readVarInt());
            double[] v = new double[n];
            for (int k = 0; k < n; k++) v[k] = buf.readDouble();
            return new ConfigSync(v);
        }, (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> KbConfig.applySynced(m.values())));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(56, OdmJam.class, (m, buf) -> buf.writeVarInt(m.ticks()), buf -> new OdmJam(buf.readVarInt()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> OdmClient.jam(m.ticks())));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(53, InheritVision.class, (m, buf) -> buf.writeUtf(m.names()), buf -> new InheritVision(buf.readUtf()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> InheritClient.start(m.names())));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(52, InvoluntaryToggle.class, (m, buf) -> {
        }, buf -> new InvoluntaryToggle(), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (p != null) AbilityLoadout.toggleInvoluntary(p);
            });
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(43, LoadoutSet.class, (m, buf) -> buf.writeVarIntArray(m.slots()),
                buf -> new LoadoutSet(buf.readVarIntArray(64)), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (p != null) AbilityLoadout.set(p, m.slots());
            });
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(48, PanelData.class, (m, buf) -> {
            buf.writeCollection(m.rows(), (b, r) -> {
                b.writeVarInt(r.power());
                b.writeUtf(r.holder());
                b.writeBoolean(r.villager());
                b.writeBoolean(r.online());
                b.writeVarInt(r.order());
                b.writeUtf(r.variant());
                b.writeVarInt(r.awake() + 1);
                b.writeVarInt(r.crystal() + 1);
                b.writeVarInt(r.nape() + 1);
            });
            buf.writeCollection(m.players(), (b, pl) -> {
                b.writeUUID(pl.id());
                b.writeUtf(pl.name());
                b.writeVarIntArray(pl.powers());
                b.writeBoolean(pl.sealed());
                b.writeVarInt(pl.hardening());
                b.writeVarInt(pl.stamina() + 1);
                b.writeBoolean(pl.injected());
            });
            buf.writeVarInt(m.crystalSeconds());
            buf.writeCollection(m.villagers(), (b, v) -> {
                b.writeUUID(v.id());
                b.writeVarInt(v.power());
                b.writeUtf(v.where());
                b.writeUtf(v.name());
                b.writeVarInt(v.mode());
                b.writeVarInt(v.side());
                b.writeBoolean(v.autoRevert());
                b.writeVarInt(v.stamina());
                b.writeBoolean(v.shifted());
                b.writeUtf(v.status());
                b.writeVarInt(v.difficulty());
                b.writeVarInt(v.hardening());
            });
            buf.writeCollection(m.injected(), (b, in) -> {
                b.writeUUID(in.id());
                b.writeUtf(in.name());
                b.writeUtf(in.source());
                b.writeBoolean(in.owner());
                b.writeBoolean(in.transforming());
            });
            buf.writeCollection(m.protectedList(), (b, pr) -> {
                b.writeUUID(pr.id());
                b.writeUtf(pr.name());
                b.writeUtf(pr.by());
            });
        }, buf -> new PanelData(
                buf.readList(b -> new PanelRow(b.readVarInt(), b.readUtf(), b.readBoolean(), b.readBoolean(), b.readVarInt(), b.readUtf(),
                        b.readVarInt() - 1, b.readVarInt() - 1, b.readVarInt() - 1)),
                buf.readList(b -> new PanelPlayer(b.readUUID(), b.readUtf(), b.readVarIntArray(32), b.readBoolean(), b.readVarInt(),
                        b.readVarInt() - 1, b.readBoolean())),
                buf.readVarInt(),
                buf.readList(b -> new PanelVillager(b.readUUID(), b.readVarInt(), b.readUtf(), b.readUtf(), b.readVarInt(), b.readVarInt(),
                        b.readBoolean(), b.readVarInt(), b.readBoolean(), b.readUtf(), b.readVarInt(), b.readVarInt())),
                buf.readList(b -> new PanelInjected(b.readUUID(), b.readUtf(), b.readUtf(), b.readBoolean(), b.readBoolean())),
                buf.readList(b -> new PanelProtected(b.readUUID(), b.readUtf(), b.readUtf()))), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> AdminPanelClient.open(m)));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(49, PanelAction.class, (m, buf) -> {
            buf.writeVarInt(m.action());
            buf.writeVarInt(m.power());
            buf.writeUUID(m.target());
            buf.writeUUID(m.extra());
        }, buf -> new PanelAction(buf.readVarInt(), buf.readVarInt(), buf.readUUID(), buf.readUUID()), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (p != null) AdminPanel.action(p, m.action(), m.power(), m.target(), m.extra());
            });
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(50, KnifeCut.class, (m, buf) -> buf.writeVarInt(m.entityId()), buf -> new KnifeCut(buf.readVarInt()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ShiftClient.knifeCut(m.entityId())));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(47, CrossHud.class, (m, buf) -> buf.writeVarIntArray(m.data()), buf -> new CrossHud(buf.readVarIntArray(512)), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> AbilityLoadoutClient.crossHud(m.data())));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(46, KurucuBody.class, (m, buf) -> buf.writeVarInt(m.power()), buf -> new KurucuBody(buf.readVarInt()), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (p != null) AbilityLoadout.setBody(p, m.power());
            });
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(44, PathsList.class, (m, buf) -> {
            buf.writeCollection(m.entries(), (b, e) -> {
                b.writeUUID(e.id());
                b.writeUtf(e.name());
                b.writeBoolean(e.member());
                b.writeBoolean(e.allowed());
            });
            buf.writeBoolean(m.inside());
        }, buf -> new PathsList(buf.readList(b -> new PathsEntry(b.readUUID(), b.readUtf(), b.readBoolean(), b.readBoolean())), buf.readBoolean()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> PathsClient.openList(m)));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(45, PathsBring.class, (m, buf) -> buf.writeCollection(m.ids(), (b, id) -> b.writeUUID(id)),
                buf -> new PathsBring(buf.readList(b -> b.readUUID())), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> Paths.bringSelected(p, m.ids().size() > 500 ? m.ids().subList(0, 500) : m.ids()));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(51, PathsAction.class, (m, buf) -> buf.writeVarInt(m.action()), buf -> new PathsAction(buf.readVarInt()), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> Paths.screenAction(p, m.action()));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(38, KurucuHud.class, (m, buf) -> {
            buf.writeBoolean(m.open());
            buf.writeVarInt(m.selected());
            buf.writeVarInt(m.range());
            buf.writeVarInt(m.flags());
            buf.writeVarInt(m.summonCooldown());
        }, buf -> new KurucuHud(buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> KurucuClient.hud(m)));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(39, KurucuCmd.class, (m, buf) -> buf.writeVarInt(m.slot()), buf -> new KurucuCmd(buf.readVarInt()), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                // Titanın içindeyken emirler yetenek tuşlarıyla gelir
                if (p != null && !(p.getVehicle() instanceof ShifterTitan)) KurucuEmir.command(p, m.slot());
            });
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(40, KurucuList.class, (m, buf) -> {
            buf.writeVarInt(m.range());
            buf.writeBoolean(m.exclude());
            buf.writeCollection(m.entries(), (b, e) -> {
                b.writeVarInt(e.id());
                b.writeUtf(e.name());
                b.writeUtf(e.kind());
                b.writeUtf(e.state());
                b.writeVarInt(e.x());
                b.writeVarInt(e.y());
                b.writeVarInt(e.z());
                b.writeUtf(e.dim());
                b.writeBoolean(e.selected());
                b.writeBoolean(e.here());
                b.writeVarInt(e.flags());
            });
        }, buf -> {
            int range = buf.readVarInt();
            boolean exclude = buf.readBoolean();
            return new KurucuList(buf.readList(b -> new TitanEntry(b.readVarInt(), b.readUtf(), b.readUtf(), b.readUtf(),
                    b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readUtf(), b.readBoolean(), b.readBoolean(), b.readVarInt())), range, exclude);
        }, (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> KurucuClient.openList(m)));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(41, KurucuAction.class, (m, buf) -> {
            buf.writeVarInt(m.id());
            buf.writeVarInt(m.action());
        }, buf -> new KurucuAction(buf.readVarInt(), buf.readVarInt()), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> KurucuEmir.action(p, m.id(), m.action()));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(31, DummySync.class, (m, buf) -> {
            buf.writeVarInt(m.id());
            buf.writeDouble(m.nx());
            buf.writeDouble(m.ny());
            buf.writeDouble(m.nz());
            buf.writeDouble(m.ex());
            buf.writeDouble(m.ey());
            buf.writeDouble(m.ez());
        }, buf -> new DummySync(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble()), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                net.minecraft.world.phys.Vec3 napePos = new net.minecraft.world.phys.Vec3(m.nx(), m.ny(), m.nz());
                net.minecraft.world.phys.Vec3 eyePos = new net.minecraft.world.phys.Vec3(m.ex(), m.ey(), m.ez());
                // Hem titan mankeni hem şifter titanlar aynı bildirimi kullanır
                if (p != null && p.level().getEntity(m.id()) instanceof ShifterTitan titan) {
                    double near = Math.max(64.0, titan.partSyncRange());
                    if (titan.distanceToSqr(p) <= near * near) titan.sync(napePos, eyePos);
                } else {
                    TitanDummy.handleSync(p, m.id(), napePos, eyePos);
                }
            });
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(13, Reload.class, (m, buf) -> {}, buf -> new Reload(), (m, ctx) -> {
            ctx.get().enqueueWork(() -> BladeItem.handleReload(ctx.get().getSender()));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(3, OpenSurname.class, (m, buf) -> {}, buf -> new OpenSurname(), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientIdentity.openSurname()));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(4, Choose.class, (m, buf) -> buf.writeUtf(m.surname()), buf -> new Choose(buf.readUtf(32)), (m, ctx) -> {
            ctx.get().enqueueWork(() -> choose(ctx.get().getSender(), m.surname()));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(5, Action.class, (m, buf) -> buf.writeInt(m.id()), buf -> new Action(buf.readInt()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> Orders.handle(ctx.get().getSender(), m.id()));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(11, CuffSync.class, (m, buf) -> {
            buf.writeUUID(m.id());
            buf.writeBoolean(m.cuffed());
        }, buf -> new CuffSync(buf.readUUID(), buf.readBoolean()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> {
                if (m.cuffed()) CUFFED.add(m.id());
                else CUFFED.remove(m.id());
            });
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(12, OpenCard.class, (m, buf) -> buf.writeUUID(m.owner()), buf -> new OpenCard(buf.readUUID()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientIdentity.openCard(m.owner())));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(10, Dark.class, (m, buf) -> {
            buf.writeInt(m.ticks());
            buf.writeFloat(m.strength());
        }, buf -> new Dark(buf.readInt(), buf.readFloat()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> DarkClient.start(m.ticks(), m.strength())));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(9, HoodSync.class, (m, buf) -> {
            buf.writeUUID(m.id());
            buf.writeBoolean(m.up());
        }, buf -> new HoodSync(buf.readUUID(), buf.readBoolean()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> {
                if (m.up()) HOODED.add(m.id());
                else HOODED.remove(m.id());
            });
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(8, Shake.class, (m, buf) -> {
            buf.writeInt(m.ticks());
            buf.writeFloat(m.intensity());
        }, buf -> new Shake(buf.readInt(), buf.readFloat()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ShakeClient.start(m.ticks(), m.intensity())));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(7, Power.class, (m, buf) -> {
            buf.writeInt(m.percent());
            buf.writeBoolean(m.active());
        }, buf -> new Power(buf.readInt(), buf.readBoolean()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientIdentity.power(m)));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(6, Wheel.class, (m, buf) -> {
            buf.writeInt(m.mask());
            buf.writeVarIntArray(m.cooldowns());
            buf.writeBoolean(m.awake());
            buf.writeBoolean(m.following());
            buf.writeVarInt(m.titanState());
        }, buf -> new Wheel(buf.readInt(), buf.readVarIntArray(), buf.readBoolean(), buf.readBoolean(), buf.readVarInt()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientIdentity.openWheel(m)));
            ctx.get().setPacketHandled(true);
        });
        CHANNEL.registerMessage(0, Sync.class,
                (m, buf) -> buf.writeMap(m.map(), (b, id) -> b.writeUUID(id), (b, i) -> {
                    b.writeUtf(i.first());
                    b.writeUtf(i.surname());
                    b.writeInt(i.height());
                    b.writeEnum(i.blood());
                }),
                buf -> new Sync(buf.readMap(b -> b.readUUID(), b -> new IdentityData.Identity(
                        b.readUtf(), b.readUtf(), b.readInt(), b.readEnum(Bloodline.class)))),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> {
                        CLIENT.clear();
                        CLIENT.putAll(m.map());
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientIdentity.refresh());
                    });
                    ctx.get().setPacketHandled(true);
                });
        CHANNEL.registerMessage(1, Open.class,
                (m, buf) -> buf.writeBoolean(m.readOnly()),
                buf -> new Open(buf.readBoolean()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() ->
                            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientIdentity.open(m.readOnly())));
                    ctx.get().setPacketHandled(true);
                });
        CHANNEL.registerMessage(2, Submit.class,
                (m, buf) -> {
                    buf.writeUtf(m.first());
                    buf.writeUtf(m.surname());
                    buf.writeInt(m.height());
                },
                buf -> new Submit(buf.readUtf(32), buf.readUtf(32), buf.readInt()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> submit(ctx.get().getSender(), m));
                    ctx.get().setPacketHandled(true);
                });
    }

    public static IdentityData.Identity own(UUID id) {
        return CLIENT.getOrDefault(id, IdentityData.Identity.NONE);
    }

    public static Bloodline ownBlood(UUID id) {
        return own(id).blood();
    }

    public static boolean isTaken(String first, UUID self) {
        return CLIENT.entrySet().stream()
                .anyMatch(e -> !e.getKey().equals(self) && e.getValue().first().equalsIgnoreCase(first));
    }

    private static void submit(ServerPlayer player, Submit m) {
        if (player == null) return;
        IdentityData data = IdentityData.get(player.server);
        IdentityData.Identity old = data.of(player.getUUID());
        String first = m.first().trim();
        boolean taken = data.map.entrySet().stream()
                .anyMatch(e -> !e.getKey().equals(player.getUUID()) && e.getValue().first().equalsIgnoreCase(first));
        if (old.registered() || !first.matches("\\p{L}{2,16}") || taken
                || !AoTSurnames.canSelect(m.surname(), player.getGameProfile().getName(), old.blood())) {
            player.sendSystemMessage(Component.literal("§c✖ Kayıt yapılamadı: isim 2-16 harf olmalı ve alınmamış olmalı."));
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Open(old.registered()));
            return;
        }
        String name = first.substring(0, 1).toUpperCase() + first.substring(1);
        int height = Math.max(160, Math.min(200, m.height()));
        data.put(player.getUUID(), new IdentityData.Identity(name, m.surname(), height, old.blood()));
        IdentityCardItem.give(player);
        syncAll(player.server);
        player.server.getPlayerList().broadcastSystemMessage(Component.literal(
                "§2⚔ §e" + name + " " + m.surname() + " §7Paradis kayıtlarına eklendi."), false);
    }

    private static void choose(ServerPlayer player, String surname) {
        if (player == null) return;
        IdentityData data = IdentityData.get(player.server);
        IdentityData.Identity old = data.of(player.getUUID());
        if (!old.registered() || !old.surname().isEmpty() || !AoTSurnames.forcedChoices(old.blood()).contains(surname)) return;
        data.put(player.getUUID(), new IdentityData.Identity(old.first(), surname, old.height(), old.blood()));
        syncAll(player.server);
        player.sendSystemMessage(Component.literal("§6✦ §aYeni adın: §e§l" + old.first() + " " + surname));
    }

    public static void syncAll(MinecraftServer server) {
        CHANNEL.send(PacketDistributor.ALL.noArg(), new Sync(new HashMap<>(IdentityData.get(server).map)));
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.refreshDimensions();
            p.refreshDisplayName();
            p.refreshTabListName();
            server.getPlayerList().broadcastAll(new ClientboundPlayerInfoUpdatePacket(
                    ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME, p));
        }
    }
}
