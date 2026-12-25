package com.kesifbirligi;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Sertleşmiş kristal kale: titanın durduğu yerin etrafını halka şeklinde saran duvar. Her sütun kendi zeminine oturur,
 * tepesi dişli (mazgallı), bazı sütunlar sivri kristal diken gibi uzar, dışında sekiz payanda var. Alttan yukarı büyür.
 * Saldırı Titanı ve Kurucu Titan II kullanır.
 */
public final class KristalKale {
    /** Yerleştirilecek blok: deep olanlar (payandalar ve en alt sıra) koyu kristal. */
    public record Cell(BlockPos pos, boolean deep) {}

    private KristalKale() {
    }

    static boolean replaceable(Level level, BlockPos pos) {
        if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos)) return false;
        BlockState state = level.getBlockState(pos);
        return state.isAir() || state.canBeReplaced() || !state.getFluidState().isEmpty();
    }

    /** Sütunun oturacağı zemin (ilk dolu bloğun üstü), 30 blok içinde yoksa null. */
    @Nullable
    private static BlockPos ground(Level level, int x, int startY, int z) {
        BlockPos pos = new BlockPos(x, startY, z);
        for (int i = 0; i < 36; i++) {
            if (!replaceable(level, pos.below())) return replaceable(level, pos) ? pos : null;
            pos = pos.below();
        }
        return null;
    }

    /**
     * Kalenin blokları. innerRadius: titana kadar boşluk, height: duvar yüksekliği, thickness: kalınlık, yaw: titanın yönü
     * (payandalar ona göre döner).
     */
    public static List<Cell> plan(Level level, Vec3 center, int innerRadius, int height, int thickness, float yaw, RandomSource random) {
        List<Cell> out = new ArrayList<>();
        Set<BlockPos> used = new HashSet<>();
        int cx = (int) Math.floor(center.x), cz = (int) Math.floor(center.z);
        int startY = (int) Math.floor(center.y) + 6;
        double outer = innerRadius + thickness;
        int segments = Math.max(8, (int) Math.round(Math.PI * 2.0 * innerRadius / 3.0));
        int merlon = Math.max(2, height / 6);
        int r = (int) Math.ceil(outer) + 1;
        // Halka
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double d = Math.sqrt((dx + 0.5) * (dx + 0.5) + (dz + 0.5) * (dz + 0.5));
                if (d < innerRadius || d >= outer) continue;
                BlockPos base = ground(level, cx + dx, startY, cz + dz);
                if (base == null) continue;
                double angle = Math.atan2(dz + 0.5, dx + 0.5) + Math.PI;
                int segment = (int) (angle / (Math.PI * 2.0) * segments);
                int h = height + (segment % 2 == 0 ? merlon : 0);
                // Dış yüzde ara ara sivri dikenler
                if (d >= outer - 1.0 && random.nextFloat() < 0.12F) h += 2 + random.nextInt(Math.max(1, height / 4));
                for (int y = 0; y < h; y++) {
                    BlockPos c = base.above(y);
                    if (used.add(c) && replaceable(level, c)) out.add(new Cell(c, y < 2));
                }
            }
        }
        // Payandalar: halkanın dışına doğru incelen kristal destekler
        int length = Math.max(2, height / 6);
        int half = Math.max(0, thickness - 2);
        double baseYaw = Math.toRadians(yaw);
        for (int i = 0; i < 8; i++) {
            double a = baseYaw + i * Math.PI / 4.0 + Math.PI / 8.0;
            double ox = -Math.sin(a), oz = Math.cos(a);
            double sx = Math.cos(a), sz = Math.sin(a);
            for (int k = 0; k < length; k++) {
                double dist = outer + k + 0.5;
                int h = (int) Math.round(height * (0.75 - 0.5 * k / (double) length));
                for (int w = -half; w <= half; w++) {
                    int x = cx + (int) Math.floor(ox * dist + sx * w);
                    int z = cz + (int) Math.floor(oz * dist + sz * w);
                    BlockPos base = ground(level, x, startY, z);
                    if (base == null) continue;
                    for (int y = 0; y < h; y++) {
                        BlockPos c = base.above(y);
                        if (used.add(c) && replaceable(level, c)) out.add(new Cell(c, true));
                    }
                }
            }
        }
        out.sort(Comparator.comparingInt(c -> c.pos().getY()));
        return out;
    }

    /** Kalenin merkezden en dış ucu (payandalar dahil). */
    /**
     * Saldırı Titanı'nın kristal siperi: titanın önünde, ona dik bir düzlemde yelpaze gibi açılan sivri, dallı duvar.
     * Ortadaki dal en yüksek, kenarlara doğru eğilip kısalır; dalların üst yarısından küçük sürgünler çıkar; altta alçak bir set.
     * Bloklar aşağıdan yukarı sıralanır (büyüyerek çıkar).
     */
    public static List<Cell> planSiper(Level level, Vec3 origin, float yaw, double scale, RandomSource random) {
        Set<BlockPos> used = new HashSet<>();
        List<Cell> out = new ArrayList<>();
        double rad = Math.toRadians(yaw);
        double fx = -Math.sin(rad), fz = Math.cos(rad); // ileri
        double rx = -fz, rz = fx;                       // sağ
        BlockPos base = ground(level, (int) Math.floor(origin.x), (int) Math.floor(origin.y) + 3, (int) Math.floor(origin.z));
        int baseY = base != null ? base.getY() : (int) Math.floor(origin.y);
        // Plan düzleminde (u yana, v yukarı, d derinlik) nokta ekler
        java.util.function.BiConsumer<double[], Boolean> add = (c, deep) -> {
            for (int d = 0; d < 2; d++) {
                BlockPos pos = BlockPos.containing(origin.x + rx * c[0] + fx * d, baseY + c[1], origin.z + rz * c[0] + fz * d);
                if (used.add(pos)) out.add(new Cell(pos, deep));
            }
        };
        // Alçak set: iki yana doğru alçalan taban
        int half = (int) Math.round(9 * scale);
        for (int u = -half; u <= half; u++) {
            int h = (int) Math.round((3.0 - 2.0 * Math.abs(u) / half) * scale) + random.nextInt(2);
            for (int v = 0; v < Math.max(1, h); v++) add.accept(new double[]{u, v}, v == 0);
        }
        // Dallar: -66° ile +66° arası yelpaze (0 dikey)
        int spikes = 9;
        for (int i = 0; i < spikes; i++) {
            double t = i / (double) (spikes - 1) * 2.0 - 1.0;       // -1..1
            double ang = Math.toRadians(t * 66.0 + (random.nextDouble() - 0.5) * 8.0);
            double length = (20.0 * (1.0 - 0.45 * Math.abs(t)) + random.nextInt(4)) * scale;
            double su = t * 2.0 * scale;                               // dalın dibi, ortaya yakın
            double du = Math.sin(ang), dv = Math.cos(ang);
            for (double l = 0; l <= length; l += 0.5) {
                double k = l / length;
                double width = Math.max(0.5, (2.2 - 1.8 * k) * scale);  // dibi kalın, ucu sivri
                double cu = su + du * l, cv = 1.0 + dv * l;
                for (double w = -width; w <= width; w += 0.5) {
                    add.accept(new double[]{cu + dv * w, cv - du * w}, k < 0.35 && Math.abs(w) < 0.6);
                }
                // Üst yarıdan küçük sürgünler, dışa doğru
                if (k > 0.45 && k < 0.85 && random.nextInt(14) == 0) {
                    double side = t == 0 ? (random.nextBoolean() ? 1 : -1) : Math.signum(t);
                    double bang = ang + side * Math.toRadians(28 + random.nextInt(20));
                    double blen = (3 + random.nextInt(4)) * scale;
                    for (double bl = 0; bl <= blen; bl += 0.5) {
                        add.accept(new double[]{cu + Math.sin(bang) * bl, cv + Math.cos(bang) * bl}, false);
                    }
                }
            }
        }
        out.removeIf(c -> !replaceable(level, c.pos()));
        out.sort(java.util.Comparator.comparingInt((Cell c) -> c.pos().getY()).thenComparingDouble(c ->
                Math.abs((c.pos().getX() + 0.5 - origin.x) * rx + (c.pos().getZ() + 0.5 - origin.z) * rz)));
        return out;
    }

    public static double outerReach(int innerRadius, int height, int thickness) {
        return innerRadius + thickness + Math.max(2, height / 6) + 1.0;
    }

    /**
     * Kale bitince titan, içindeki titan kullanıcısıyla birlikte kalenin dışına ışınlanır: önce baktığı yön, sonra sağ, sol,
     * arka; ilk uygun (zemini olan, sıvı olmayan, gövdesi sığan) yere.
     */
    public static void moveOutside(ShifterTitan titan, double outer) {
        if (!(titan.level() instanceof ServerLevel sl)) return;
        double yaw = Math.toRadians(titan.getYRot());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        double dist = outer + titan.getBbWidth() / 2.0 + 2.0;
        double[][] dirs = {{fx, fz}, {-fz, fx}, {fz, -fx}, {-fx, -fz}};
        for (double[] d : dirs) {
            double x = titan.getX() + d[0] * dist, z = titan.getZ() + d[1] * dist;
            int y = sl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
            BlockPos feet = BlockPos.containing(x, y, z);
            if (!sl.getFluidState(feet.below()).isEmpty() || !sl.getFluidState(feet).isEmpty()) continue;
            if (Math.abs(y - titan.getY()) > 20.0) continue;
            net.minecraft.world.phys.AABB box = titan.getBoundingBox().move(x - titan.getX(), y - titan.getY(), z - titan.getZ());
            if (!sl.noCollision(titan, box)) continue;
            sl.sendParticles(ParticleTypes.CLOUD, titan.getX(), titan.getY() + titan.getBbHeight() * 0.5, titan.getZ(), 60,
                    titan.getBbWidth(), titan.getBbHeight() * 0.3, titan.getBbWidth(), 0.05);
            titan.teleportTo(x, y, z);
            if (titan.getControllingPassenger() instanceof net.minecraft.server.level.ServerPlayer sp) {
                sp.connection.send(new net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket(titan));
            }
            BlockParticleOption shards = new BlockParticleOption(ParticleTypes.BLOCK, KesifBirligi.HARDENED_CRYSTAL_BLOCK.get().defaultBlockState());
            sl.sendParticles(shards, x, y + 2.0, z, 60, titan.getBbWidth(), 2.0, titan.getBbWidth(), 0.1);
            sl.sendParticles(ParticleTypes.CLOUD, x, y + titan.getBbHeight() * 0.5, z, 60, titan.getBbWidth(), titan.getBbHeight() * 0.3, titan.getBbWidth(), 0.05);
            return;
        }
    }

    /** from..to arasındaki blokları koyar (kristal parçacıkları ve buharla); son konanı döner. */
    @Nullable
    public static BlockPos place(ServerLevel sl, List<Cell> cells, int from, int to, RandomSource random) {
        BlockState crystal = KesifBirligi.HARDENED_CRYSTAL_BLOCK.get().defaultBlockState();
        BlockState deep = KesifBirligi.DEEP_HARDENED_CRYSTAL_BLOCK.get().defaultBlockState();
        BlockParticleOption shards = new BlockParticleOption(ParticleTypes.BLOCK, crystal);
        BlockPos last = null;
        for (int i = from; i < to && i < cells.size(); i++) {
            Cell cell = cells.get(i);
            BlockPos c = cell.pos();
            if (!replaceable(sl, c)) continue;
            sl.setBlock(c, cell.deep() ? deep : crystal, 3);
            last = c;
            if (random.nextInt(4) == 0) sl.sendParticles(shards, c.getX() + 0.5, c.getY() + 0.5, c.getZ() + 0.5, 3, 0.4, 0.4, 0.4, 0.05);
            if (random.nextInt(8) == 0) sl.sendParticles(ParticleTypes.CLOUD, c.getX() + 0.5, c.getY() + 0.5, c.getZ() + 0.5, 2, 0.3, 0.3, 0.3, 0.02);
        }
        return last;
    }
}
