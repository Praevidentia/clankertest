package com.example.dodgeroll;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/** Ready, then initialized until its monolith is cleared, then spent until fed 5 redstone. */
public class NetherReactorBlock extends Block {
    public enum Phase implements StringRepresentable {
        READY, INITIALIZED, DEACTIVATED;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final EnumProperty<Phase> PHASE = EnumProperty.create("state", Phase.class);
    public static final IntegerProperty FED = IntegerProperty.create("fed", 0, 4);

    public NetherReactorBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(PHASE, Phase.READY).setValue(FED, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PHASE, FED);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (state.getValue(PHASE) != Phase.DEACTIVATED || !stack.is(Items.REDSTONE)) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        if (!level.isClientSide()) {
            if (!player.hasInfiniteMaterials()) stack.shrink(1);
            int fed = state.getValue(FED) + 1;
            if (fed >= 5) {
                level.setBlock(pos, defaultBlockState(), 3);
                tell(player, "The Nether Reactor is ready again.");
            } else {
                level.setBlock(pos, state.setValue(FED, fed), 3);
                tell(player, "Redstone: " + fed + "/5");
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        switch (state.getValue(PHASE)) {
            case READY -> {
                if (server.getDifficulty() == Difficulty.PEACEFUL) tell(player, "The reactor won't start on Peaceful.");
                else if (!NetherReactor.isBuilt(server, pos)) tell(player, "The structure isn't right.");
                else NetherReactor.initialize(server, pos, state);
            }
            case INITIALIZED -> tell(player, "Clear every mob and the Blaze spawner.");
            case DEACTIVATED -> tell(player, "Spent. Feed it 5 redstone dust.");
        }
        return InteractionResult.SUCCESS;
    }

    // Scheduled once a second while initialized.
    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(PHASE) != Phase.INITIALIZED) return;
        if (NetherReactor.cleared(level, pos)) {
            level.setBlock(pos, state.setValue(PHASE, Phase.DEACTIVATED), 3);
            NetherReactor.deactivated(level, pos);
        } else {
            level.scheduleTick(pos, this, 20);
        }
    }

    private static void tell(Player player, String message) {
        if (player instanceof ServerPlayer server) server.sendSystemMessage(Component.literal(message));
    }
}
