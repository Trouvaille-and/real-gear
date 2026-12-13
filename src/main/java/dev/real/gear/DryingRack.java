package dev.real.gear;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

final class DryingRack extends BaseEntityBlock {
    private static final net.minecraft.world.phys.shapes.VoxelShape SHAPE = Block.box(1,0,3,15,15,13);
    private static final MapCodec<DryingRack> CODEC = simpleCodec(DryingRack::new);
    DryingRack(Properties properties) { super(properties); }
    @Override protected MapCodec<DryingRack> codec() { return CODEC; }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override protected net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state,
            net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext context) {
        return SHAPE;
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Storage(pos,state); }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type,RealGear.RACK_STORAGE.get(),Storage::tick);
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,
            Player player,InteractionHand hand,BlockHitResult hit) {
        if (!Clothing.garment(stack)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof Storage storage) {
            if (storage.coat.isEmpty()) {
                storage.coat = stack.split(1);
                storage.setChanged();
                storage.status(player);
            } else tell(player,"rack_occupied");
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof Storage storage) {
            if (storage.coat.isEmpty()) {
                tell(player,"rack_empty");
            } else if (player.isShiftKeyDown()) {
                if (player.getInventory().getFreeSlot() < 0) {
                    tell(player,"inventory_full");
                } else {
                    player.getInventory().add(storage.remove());
                }
            } else storage.status(player);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving) {
        if (!state.is(next.getBlock()) && level instanceof ServerLevel && level.getBlockEntity(pos) instanceof Storage storage) {
            Block.popResource(level,pos,storage.remove());
        }
        super.onRemove(state,level,pos,next,moving);
    }

    private static void tell(Player player,String key) { player.displayClientMessage(Component.translatable("real_gear."+key),true); }

    static final class Storage extends BlockEntity {
        private ItemStack coat = ItemStack.EMPTY;
        Storage(BlockPos pos,BlockState state) { super(RealGear.RACK_STORAGE.get(),pos,state); }

        ItemStack remove() {
            ItemStack result = coat;
            coat = ItemStack.EMPTY;
            setChanged();
            return result;
        }

        void status(Player player) {
            player.displayClientMessage(Component.translatable("real_gear.rack_wetness",
                    Math.round(100*coat.getOrDefault(RealGear.WETNESS.get(),0.0))),true);
        }

        static void tick(Level level,BlockPos pos,BlockState state,Storage storage) {
            if (!(level instanceof ServerLevel server) || level.getGameTime()%20 != 0 || storage.coat.isEmpty()) return;
            double previous = storage.coat.getOrDefault(RealGear.WETNESS.get(),0.0);
            Clothing.dryOnRack(server,pos,storage.coat);
            if (previous != storage.coat.getOrDefault(RealGear.WETNESS.get(),0.0)) storage.setChanged();
        }

        @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag,registries);
            tag.putInt("data_version",1);
            if (!coat.isEmpty()) tag.put("garment",coat.save(registries));
        }

        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries) {
            super.loadAdditional(tag,registries);
            if (tag.getInt("data_version") > 1) throw new IllegalStateException("Unsupported drying rack saved data");
            coat = ItemStack.parseOptional(registries,tag.getCompound("garment"));
        }
    }
}
