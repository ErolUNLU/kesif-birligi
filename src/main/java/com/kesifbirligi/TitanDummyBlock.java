package com.kesifbirligi;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.MapColor;

/** DAoT titan mankeni tabanı: 3x3 ahşap platform, ortasında manken durur. Bir parçası kırılınca hepsi ve manken gider. */
public class TitanDummyBlock extends Block {
    public static final BooleanProperty CENTER = BooleanProperty.create("center");
    private static boolean removing;

    public TitanDummyBlock() {
        super(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0F).sound(SoundType.WOOD).noOcclusion());
        registerDefaultState(stateDefinition.any().setValue(CENTER, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CENTER);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    public static boolean tryPlace(Level level, BlockPos center) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (!level.getBlockState(center.offset(dx, 0, dz)).canBeReplaced()) return false;
            }
        }
        Block block = KesifBirligi.TITAN_DUMMY_BLOCK.get();
        level.setBlock(center, block.defaultBlockState().setValue(CENTER, true), 3);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) level.setBlock(center.offset(dx, 0, dz), block.defaultBlockState(), 3);
            }
        }
        if (!level.isClientSide()) {
            TitanDummy dummy = new TitanDummy(KesifBirligi.TITAN_DUMMY.get(), level);
            dummy.setCenter(center);
            dummy.moveTo(center.getX() + 0.5, center.getY(), center.getZ() + 0.5, 0.0F, 0.0F);
            level.addFreshEntity(dummy);
        }
        return true;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (removing || level.isClientSide() || state.is(newState.getBlock())) {
            super.onRemove(state, level, pos, newState, moved);
            return;
        }
        removing = true;
        try {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    BlockPos n = pos.offset(dx, 0, dz);
                    if ((dx != 0 || dz != 0) && level.getBlockState(n).getBlock() instanceof TitanDummyBlock) level.destroyBlock(n, false);
                }
            }
        } finally {
            removing = false;
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    /** Mankenin eşyası: tıkladığın yüzeyin üstüne 3x3 kurulur. */
    public static class Item extends BlockItem {
        public Item(Block block, Properties properties) {
            super(block, properties);
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            if (context.getLevel().isClientSide()) return InteractionResult.SUCCESS;
            if (context.getClickedFace() != Direction.UP) return InteractionResult.FAIL;
            if (tryPlace(context.getLevel(), context.getClickedPos().above())) {
                if (context.getPlayer() == null || !context.getPlayer().getAbilities().instabuild) context.getItemInHand().shrink(1);
                return InteractionResult.CONSUME;
            }
            return InteractionResult.FAIL;
        }

        @Override
        protected boolean placeBlock(BlockPlaceContext context, BlockState state) {
            return false;
        }
    }
}
