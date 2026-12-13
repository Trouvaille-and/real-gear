package dev.real.gear;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

final class PlacedBackpack extends BaseEntityBlock {
    private static final MapCodec<PlacedBackpack> CODEC = simpleCodec(PlacedBackpack::new);
    private static final VoxelShape SHAPE = Block.box(3,0,4,13,12,12);
    PlacedBackpack(Properties properties) { super(properties); }
    @Override protected MapCodec<PlacedBackpack> codec() { return CODEC; }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) { return SHAPE; }
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return new Storage(pos,state); }

    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity user,ItemStack stack) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof Storage storage) {
            storage.pack = stack.copyWithCount(1);
            storage.setChanged();
        }
    }

    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        if (player instanceof ServerPlayer server && level.getBlockEntity(pos) instanceof Storage storage) {
            if (storage.pack.isEmpty()) return InteractionResult.FAIL;
            if (storage.viewer != null) {
                message(player,"placed_busy");
                return InteractionResult.FAIL;
            }
            if (server.isShiftKeyDown()) {
                if (server.getInventory().getFreeSlot() < 0) {
                    message(player,"inventory_full");
                    return InteractionResult.FAIL;
                }
                server.getInventory().add(storage.clear());
                level.removeBlock(pos,false);
            } else storage.open(server);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving) {
        if (!level.isClientSide && !state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof Storage storage) {
            storage.closeViewer();
            if (!storage.pack.isEmpty()) Block.popResource(level,pos,storage.clear());
        }
        super.onRemove(state,level,pos,next,moving);
    }

    private static void message(Player player,String key) {
        player.displayClientMessage(Component.translatable("real_gear."+key),true);
    }

    static final class Storage extends BlockEntity {
        private ItemStack pack = ItemStack.EMPTY;
        private ServerPlayer viewer;
        Storage(BlockPos pos,BlockState state) { super(RealGear.PLACED_STORAGE.get(),pos,state); }

        ItemStack clear() {
            ItemStack old = pack;
            pack = ItemStack.EMPTY;
            setChanged();
            return old;
        }

        void open(ServerPlayer player) {
            viewer = player;
            boolean opened = Backpack.openMenu(player,pack,() -> !isRemoved() && viewer == player
                            && player.distanceToSqr(worldPosition.getCenter()) <= 64,
                    this::setChanged,() -> viewer = null);
            if (!opened) viewer = null;
        }

        void closeViewer() { if (viewer != null) viewer.closeContainer(); }

        @Override public void setRemoved() {
            closeViewer();
            super.setRemoved();
        }

        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries) {
            super.saveAdditional(tag,registries);
            tag.putInt("data_version",1);
            if (!pack.isEmpty()) tag.put("pack",pack.save(registries));
        }

        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries) {
            super.loadAdditional(tag,registries);
            if (tag.getInt("data_version") > 1) throw new IllegalStateException("Unsupported backpack block saved data");
            pack = ItemStack.parseOptional(registries,tag.getCompound("pack"));
        }
    }
}
