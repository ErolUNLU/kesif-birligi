package com.kesifbirligi;

import com.google.common.collect.ImmutableMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.Map;

/** DAoT alay sancakları (Garnizon, Askeri Polis, Keşif, Eğitim Birliği, Altın Pelerin): dalgalanan GeckoLib sancağı, yere ya da duvara. */
public final class RegimentBanner {
    private RegimentBanner() {
    }

    public enum Kind {
        GARRISON("garrison", "regiment_banner_garrison", "Garnizon Sancağı"),
        MILITARY_POLICE("military_police", "regiment_banner_military", "Askeri Polis Sancağı"),
        SCOUT("scout", "regiment_banner_scout", "Keşif Birliği Sancağı"),
        TRAINING("training_corps", "regiment_banner_training", "Eğitim Birliği Sancağı"),
        GOLD_CLOAK("gold_cloak", "gold_regiment_banner", "Altın Pelerin Sancağı");

        public final String id, texture, label;

        Kind(String id, String texture, String label) {
            this.id = id;
            this.texture = texture;
            this.label = label;
        }

        public String sprite() {
            return this == GOLD_CLOAK ? "regiment_banner_gold_item" : texture + "_item";
        }
    }

    private static BlockBehaviour.Properties props() {
        return BlockBehaviour.Properties.of().strength(1.0F).noOcclusion().noCollission();
    }

    public static class Standing extends Block implements EntityBlock {
        public static final IntegerProperty ROTATION = BlockStateProperties.ROTATION_16;
        private static final VoxelShape SHAPE = Block.box(4, 0, 4, 12, 16, 12);
        public final Kind kind;

        public Standing(Kind kind) {
            super(props());
            this.kind = kind;
            registerDefaultState(stateDefinition.any().setValue(ROTATION, 0));
        }

        @Override
        public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            return level.getBlockState(pos.below()).isSolid();
        }

        @Override
        public BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
            if (direction == Direction.DOWN && !canSurvive(state, level, pos)) return Blocks.AIR.defaultBlockState();
            return super.updateShape(state, direction, neighbor, level, pos, neighborPos);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(ROTATION, Mth.floor(context.getRotation() * 16.0F / 360.0F + 0.5) & 15);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(ROTATION);
        }

        @Override
        public BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(ROTATION, rotation.rotate(state.getValue(ROTATION), 16));
        }

        @Override
        public BlockState mirror(BlockState state, Mirror mirror) {
            return state.setValue(ROTATION, mirror.mirror(state.getValue(ROTATION), 16));
        }

        @Override
        public RenderShape getRenderShape(BlockState state) {
            return RenderShape.ENTITYBLOCK_ANIMATED;
        }

        @Nullable
        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new Entity(pos, state);
        }
    }

    public static class Wall extends Block implements EntityBlock {
        public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
        private static final Map<Direction, VoxelShape> SHAPES = ImmutableMap.of(
                Direction.NORTH, Block.box(0, 0, 14, 16, 12.5, 16),
                Direction.SOUTH, Block.box(0, 0, 0, 16, 12.5, 2),
                Direction.WEST, Block.box(14, 0, 0, 16, 12.5, 16),
                Direction.EAST, Block.box(0, 0, 0, 2, 12.5, 16));
        public final Kind kind;

        public Wall(Kind kind, Block standing) {
            super(props().lootFrom(() -> standing));
            this.kind = kind;
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        }

        @Override
        public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPES.get(state.getValue(FACING));
        }

        @Override
        public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            return level.getBlockState(pos.relative(state.getValue(FACING).getOpposite())).isSolid();
        }

        @Override
        public BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
            if (direction == state.getValue(FACING).getOpposite() && !canSurvive(state, level, pos)) return Blocks.AIR.defaultBlockState();
            return super.updateShape(state, direction, neighbor, level, pos, neighborPos);
        }

        @Nullable
        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            for (Direction d : context.getNearestLookingDirections()) {
                if (!d.getAxis().isHorizontal()) continue;
                BlockState state = defaultBlockState().setValue(FACING, d.getOpposite());
                if (state.canSurvive(context.getLevel(), context.getClickedPos())) return state;
            }
            return null;
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        public BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
        }

        @Override
        public BlockState mirror(BlockState state, Mirror mirror) {
            return state.rotate(mirror.getRotation(state.getValue(FACING)));
        }

        @Override
        public RenderShape getRenderShape(BlockState state) {
            return RenderShape.ENTITYBLOCK_ANIMATED;
        }

        @Nullable
        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new Entity(pos, state);
        }
    }

    public static Kind kindOf(BlockState state) {
        if (state.getBlock() instanceof Standing s) return s.kind;
        if (state.getBlock() instanceof Wall w) return w.kind;
        return Kind.GARRISON;
    }

    public static class Entity extends BlockEntity implements GeoBlockEntity {
        private static final RawAnimation SWAY = RawAnimation.begin().thenLoop("sway");
        private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

        public Entity(BlockPos pos, BlockState state) {
            super(KesifBirligi.REGIMENT_BANNER_BE.get(), pos, state);
        }

        public Kind kind() {
            return kindOf(getBlockState());
        }

        @Override
        public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
            controllers.add(new AnimationController<>(this, "sway", 0, state -> state.setAndContinue(SWAY)));
        }

        @Override
        public AnimatableInstanceCache getAnimatableInstanceCache() {
            return cache;
        }
    }
}
