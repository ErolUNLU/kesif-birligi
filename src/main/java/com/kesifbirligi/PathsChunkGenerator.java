package com.kesifbirligi;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/** Yollar boyutu: DAoT'taki PathsChunkGenerator'ın birebir aynısı (kum tepeleri, ortada düzlük, (0,200)'de ışıklı çukur). */
public class PathsChunkGenerator extends ChunkGenerator {
    public static final Codec<PathsChunkGenerator> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Biome.CODEC.fieldOf("biome").forGetter(gen -> gen.biome)).apply(instance, instance.stable(PathsChunkGenerator::new)));
    private static final int BASE_HEIGHT = 64;
    private static final int MAX_DUNE_HEIGHT = 24;
    private final Holder<Biome> biome;

    public PathsChunkGenerator(Holder<Biome> biome) {
        super(new FixedBiomeSource(biome));
        this.biome = biome;
    }

    private static double hash(int x, int z) {
        int n = x * 374761393 + z * 668265263;
        n = (n ^ n >> 13) * 1274126177;
        return (double) (n & Integer.MAX_VALUE) / 2.147483647E9;
    }

    private static double smoothstep(double t) {
        return t * t * (3.0 - 2.0 * t);
    }

    private static double valueNoise(double x, double z) {
        int ix = (int) Math.floor(x);
        int iz = (int) Math.floor(z);
        double fx = smoothstep(x - ix);
        double fz = smoothstep(z - iz);
        double v00 = hash(ix, iz);
        double v10 = hash(ix + 1, iz);
        double v01 = hash(ix, iz + 1);
        double v11 = hash(ix + 1, iz + 1);
        double i1 = v00 + (v10 - v00) * fx;
        double i2 = v01 + (v11 - v01) * fx;
        return i1 + (i2 - i1) * fz;
    }

    private static double fractalNoise(double x, double z, int octaves) {
        double value = 0.0, amplitude = 1.0, frequency = 1.0, maxValue = 0.0;
        for (int i = 0; i < octaves; ++i) {
            value += valueNoise(x * frequency, z * frequency) * amplitude;
            maxValue += amplitude;
            amplitude *= 0.5;
            frequency *= 2.0;
        }
        return value / maxValue;
    }

    static double heightAt(int worldX, int worldZ) {
        double wiggle = Math.sin(worldZ * 0.003) * 40.0 + Math.sin(worldZ * 0.008) * 20.0;
        double adjustedX = worldX + wiggle;
        double noise = fractalNoise(adjustedX * 0.003, worldZ * 0.008, 3);
        double height = (noise * 2.0 - 1.0) * MAX_DUNE_HEIGHT;
        double blobNoise = fractalNoise(worldX * 0.02, worldZ * 0.02, 2);
        double xRadius = 120.0 + blobNoise * 40.0;
        double zRadius = 80.0 + blobNoise * 30.0;
        double normalizedDist = Math.sqrt((double) (worldX * worldX) / (xRadius * xRadius) + (double) (worldZ * worldZ) / (zRadius * zRadius));
        if (normalizedDist < 1.0) {
            double factor = (Math.cos(normalizedDist * Math.PI) + 1.0) / 2.0;
            factor = Math.pow(factor, 0.8);
            double specialHeight = 26.400000000000002;
            height = height * (1.0 - factor) + specialHeight * factor;
        }
        double dx = worldX, dz = worldZ - 200.0;
        double pathsDist = Math.sqrt(dx * dx + dz * dz);
        double radius = 38.0, depth = -15.0;
        if (pathsDist < radius) {
            double edgeWidth = 25.0;
            if (pathsDist > radius - edgeWidth) {
                double blend = smoothstep((radius - pathsDist) / edgeWidth);
                height = height * (1.0 - blend) + depth * blend;
            } else {
                height = depth;
            }
        }
        return height;
    }

    @Override
    protected Codec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    @Override
    public void applyCarvers(WorldGenRegion region, long seed, RandomState random, BiomeManager biomes, StructureManager structures,
                             ChunkAccess chunk, GenerationStep.Carving step) {
    }

    @Override
    public void buildSurface(WorldGenRegion region, StructureManager structures, RandomState random, ChunkAccess chunk) {
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion region) {
    }

    @Override
    public int getGenDepth() {
        return 384;
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Executor executor, Blender blender, RandomState random, StructureManager structures,
                                                        ChunkAccess chunk) {
        int chunkX = chunk.getPos().x, chunkZ = chunk.getPos().z;
        BlockState pathSand = KesifBirligi.PATH_SAND.get().defaultBlockState();
        BlockState darkPathSand = KesifBirligi.DARK_PATH_SAND.get().defaultBlockState();
        BlockState pathSlab = KesifBirligi.PATH_SAND_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        BlockState darkSlab = KesifBirligi.DARK_PATH_SAND_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        BlockState light = Blocks.LIGHT.defaultBlockState();
        int[][] heights = new int[18][18];
        double[][] raw = new double[18][18];
        for (int x = -1; x <= 16; ++x) {
            for (int z = -1; z <= 16; ++z) {
                double h = heightAt(chunkX * 16 + x, chunkZ * 16 + z);
                raw[x + 1][z + 1] = h;
                heights[x + 1][z + 1] = BASE_HEIGHT + (int) Math.round(h);
            }
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minY = chunk.getMinBuildHeight();
        for (int x = 0; x < 16; ++x) {
            for (int z = 0; z < 16; ++z) {
                int surfaceY = heights[x + 1][z + 1];
                boolean needsSlab = false;
                for (int ox = 0; ox <= 2 && !needsSlab; ox++) {
                    for (int oz = 0; oz <= 2; oz++) {
                        if ((ox != 1 || oz != 1) && surfaceY < heights[x + ox][z + oz]) {
                            needsSlab = true;
                            break;
                        }
                    }
                }
                double slopeZ = raw[x + 1][z + 2] - raw[x + 1][z];
                boolean shadow = slopeZ > 0.5;
                for (int y = minY; y <= surfaceY; ++y) {
                    // En altta ana kaya: kum boşluğa düşmesin (alttan kazınca bütün sütun çöküyordu)
                    BlockState state = y == minY ? Blocks.BEDROCK.defaultBlockState()
                            : y >= surfaceY - 1 ? (shadow ? darkPathSand : pathSand) : pathSand;
                    chunk.setBlockState(pos.set(x, y, z), state, false);
                }
                if (needsSlab) chunk.setBlockState(pos.set(x, surfaceY + 1, z), shadow ? darkSlab : pathSlab, false);
                double dx = chunkX * 16 + x, dz = chunkZ * 16 + z - 200.0;
                if (Math.sqrt(dx * dx + dz * dz) > 35.0) continue;
                for (int ly = 0; ly < 5; ++ly) chunk.setBlockState(pos.set(x, surfaceY + 1 + ly, z), light, false);
            }
        }
        return CompletableFuture.completedFuture(chunk);
    }

    @Override
    public int getSeaLevel() {
        return -63;
    }

    @Override
    public int getMinY() {
        return -64;
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        return BASE_HEIGHT + (int) Math.round(heightAt(x, z)) + 1;
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
        int height = getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, random);
        BlockState[] states = new BlockState[level.getHeight()];
        BlockState pathSand = KesifBirligi.PATH_SAND.get().defaultBlockState();
        for (int y = 0; y < states.length; ++y) {
            states[y] = level.getMinBuildHeight() + y <= height ? pathSand : Blocks.AIR.defaultBlockState();
        }
        return new NoiseColumn(level.getMinBuildHeight(), states);
    }

    @Override
    public void addDebugScreenInfo(List<String> info, RandomState random, BlockPos pos) {
        info.add("Ymir'in Konağı Boyutu");
    }
}
