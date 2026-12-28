package com.kesifbirligi;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Günlük sistemi (sunucu): yazılabilir Günlük'ün metni eşyada değil, dünyanın kayıt dosyasında tutulur
 * (eşya sadece kimliğini taşır). Hazır kitaplar (Ada, Denek, Varis) jar'ın içinden okunur, düzenlenemez.
 * Kürsüye konan kitaplar vanilla ekranı yerine büyük günlük ekranında açılır.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public final class Journal {
    public static final String TAG_ID = "JournalId", TAG_SIGNED = "Signed", TAG_TITLE = "Title";
    /** Bir günlüğe yazılabilecek en uzun metin (karakter). */
    public static final int MAX_TEXT = 300_000;
    /** İstemciden sunucuya tek pakette giden en uzun parça (karakter): 32 KB paket sınırının altında kalır. */
    public static final int CHUNK = 6_000;
    public static final int KIND_PRESET = 0, KIND_WRITABLE = 1;

    private Journal() {}

    // ---------- Kayıt ----------

    public static final class Data extends SavedData {
        static final class Entry {
            String text = "";
            boolean signed;
            String title = "";
        }

        final Map<UUID, Entry> entries = new HashMap<>();

        static Data load(CompoundTag tag) {
            Data d = new Data();
            ListTag list = tag.getList("Journals", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag c = list.getCompound(i);
                if (!c.hasUUID("Id")) continue;
                Entry e = new Entry();
                e.text = c.getString("Text");
                e.signed = c.getBoolean("Signed");
                e.title = c.getString("Title");
                d.entries.put(c.getUUID("Id"), e);
            }
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            ListTag list = new ListTag();
            entries.forEach((id, e) -> {
                CompoundTag c = new CompoundTag();
                c.putUUID("Id", id);
                c.putString("Text", e.text);
                c.putBoolean("Signed", e.signed);
                c.putString("Title", e.title);
                list.add(c);
            });
            tag.put("Journals", list);
            return tag;
        }

        static Data get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(Data::load, Data::new, "kesif_birligi_journals");
        }

        Entry entry(UUID id) {
            return entries.computeIfAbsent(id, k -> new Entry());
        }
    }

    // ---------- Eşya yardımcıları ----------

    static boolean isOurs(ItemStack stack) {
        return stack.getItem() instanceof JournalItem || stack.getItem() instanceof PresetBookItem;
    }

    /** Yazılabilir günlüğün kimliği; yoksa verilir. */
    static UUID ensureId(ItemStack stack) {
        CompoundTag tag = stack.getOrCreateTag();
        if (!tag.hasUUID(TAG_ID)) tag.putUUID(TAG_ID, UUID.randomUUID());
        return tag.getUUID(TAG_ID);
    }

    static UUID idOf(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.hasUUID(TAG_ID) ? tag.getUUID(TAG_ID) : null;
    }

    static boolean signed(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.getBoolean(TAG_SIGNED);
    }

    /** Oyuncunun iki elinden birinde bu kimlikli yazılabilir günlük. */
    private static ItemStack held(ServerPlayer p, UUID id) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack s = p.getItemInHand(hand);
            if (s.getItem() instanceof JournalItem && id.equals(idOf(s))) return s;
        }
        return ItemStack.EMPTY;
    }

    // ---------- Açma ----------

    /** Elden ya da kürsüden: istemciye büyük günlük ekranını açtırır. */
    public static void open(ServerPlayer p, ItemStack stack, BlockPos lectern) {
        if (stack.getItem() instanceof PresetBookItem preset) {
            send(p, new Net.JournalOpen(KIND_PRESET, preset.key(), null, "", true, "", false, lectern));
            return;
        }
        if (!(stack.getItem() instanceof JournalItem)) return;
        UUID id = ensureId(stack);
        Data.Entry e = Data.get(p.server).entry(id);
        boolean editable = lectern == null && !e.signed;
        send(p, new Net.JournalOpen(KIND_WRITABLE, "", id, e.text, e.signed, e.title, editable, lectern));
    }

    private static void send(ServerPlayer p, Net.JournalOpen m) {
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), m);
    }

    // ---------- Kaydetme (parça parça) ----------

    private record Pending(UUID id, int total, String[] parts) {}

    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    public static void receiveChunk(ServerPlayer p, UUID id, int index, int total, String part) {
        if (p == null || total <= 0 || total > MAX_TEXT / CHUNK + 1 || index < 0 || index >= total) return;
        if (held(p, id).isEmpty()) return;
        Pending pending = PENDING.get(p.getUUID());
        if (pending == null || !pending.id().equals(id) || pending.total() != total || index == 0) {
            pending = new Pending(id, total, new String[total]);
            PENDING.put(p.getUUID(), pending);
        }
        pending.parts()[index] = part;
        for (String s : pending.parts()) if (s == null) return;
        PENDING.remove(p.getUUID());
        String text = String.join("", pending.parts());
        if (text.length() > MAX_TEXT) text = text.substring(0, MAX_TEXT);
        Data data = Data.get(p.server);
        Data.Entry e = data.entry(id);
        if (e.signed) return;
        e.text = text;
        data.setDirty();
    }

    // ---------- İmzalama ----------

    public static void sign(ServerPlayer p, UUID id, String title) {
        if (p == null) return;
        ItemStack stack = held(p, id);
        if (stack.isEmpty()) return;
        title = title == null ? "" : title.strip();
        if (title.isEmpty()) return;
        if (title.length() > 50) title = title.substring(0, 50);
        Data data = Data.get(p.server);
        Data.Entry e = data.entry(id);
        if (e.signed) return;
        e.signed = true;
        e.title = title;
        data.setDirty();
        CompoundTag tag = stack.getOrCreateTag();
        tag.putBoolean(TAG_SIGNED, true);
        tag.putString(TAG_TITLE, title);
        p.displayClientMessage(Component.literal("§7Günlük imzalandı: §f" + title), true);
    }

    // ---------- Kürsü ----------

    /** Kürsüdeki kitabımıza sağ tık: vanilla kitap ekranı yerine bizimkisi. */
    @SubscribeEvent
    public static void lectern(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        if (!(level instanceof ServerLevel) || !(event.getEntity() instanceof ServerPlayer p)) return;
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.LECTERN) || !state.getValue(LecternBlock.HAS_BOOK)) return;
        if (!(level.getBlockEntity(pos) instanceof LecternBlockEntity be) || !isOurs(be.getBook())) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        open(p, be.getBook(), pos);
    }

    /** Kürsüdeki kitabı al (ekrandaki "Kitabı al" düğmesi). */
    public static void take(ServerPlayer p, BlockPos pos) {
        if (p == null || pos == null || p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64.0) return;
        Level level = p.level();
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.LECTERN) || !(level.getBlockEntity(pos) instanceof LecternBlockEntity be)) return;
        ItemStack book = be.getBook();
        if (!isOurs(book)) return;
        ItemStack copy = book.copy();
        be.setBook(ItemStack.EMPTY);
        LecternBlock.resetBookState(null, level, pos, state, false);
        if (!p.getInventory().add(copy)) p.drop(copy, false);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        PENDING.remove(event.getEntity().getUUID());
    }
}
