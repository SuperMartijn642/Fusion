package com.supermartijn642.fusion.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.supermartijn642.fusion.FusionClient;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierBakedModel;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierContext;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierSubModel;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Created 22/08/2025 by SuperMartijn642
 */
@Mixin(BlockRenderDispatcher.class)
public class BlockRenderDispatcherMixin {

    @Final
    @Shadow
    private ModelBlockRenderer modelRenderer;
    @Final
    @Shadow
    private RandomSource singleThreadRandom;
    @Final
    @Shadow
    private List<BlockModelPart> singleThreadPartList;

    private BlockRenderDispatcherMixin(){
    }

    @Inject(
        method = "renderBreakingTexture",
        at = @At(
            value = "INVOKE_ASSIGN",
            target = "Lnet/minecraft/client/renderer/block/BlockModelShaper;getBlockModel(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/client/renderer/block/model/BlockStateModel;",
            shift = At.Shift.AFTER
        ),
        cancellable = true
    )
    private void tesselateSubModels(BlockState blockState, BlockPos pos, BlockAndTintGetter level, PoseStack poseStack, VertexConsumer buffer, CallbackInfo ci, @Local BlockStateModel model){
        if(!(model instanceof BlockModelModifierBakedModel modifierModel))
            return;
        long seed = blockState.getSeed(pos);
        BlockModelModifierContext context = BlockModelModifierContext.get();
        try{
            context.set(modifierModel, level, pos, blockState);
            for(BlockModelModifierSubModel subModel : modifierModel.getSubModels()){
                if(subModel.usesBlockOffset())
                    BlockModelModifierBakedModel.RANDOM_OFFSET_OVERWRITE.remove();
                else{
                    // The block's own offset is only used when matching the block, so there's no need to calculate it
                    subModel.getOffset(Vec3.ZERO, pos, context.getRandomOffset());
                    BlockModelModifierBakedModel.RANDOM_OFFSET_OVERWRITE.set(context.getRandomOffset());
                }
                poseStack.pushPose();
                this.singleThreadRandom.setSeed(seed);
                this.singleThreadPartList.clear();
                subModel.collectParts(level, pos, blockState, this.singleThreadRandom, this.singleThreadPartList);
                this.modelRenderer.tesselateBlock(level, this.singleThreadPartList, blockState, pos, poseStack, type -> buffer, true, OverlayTexture.NO_OVERLAY);
                poseStack.popPose();
            }
        }finally{
            context.clear();
            BlockModelModifierBakedModel.RANDOM_OFFSET_OVERWRITE.remove();
            // Cancelling skips the injection at the tail
            FusionClient.IS_RENDERING_BREAKING_OVERLAY.remove();
        }
        ci.cancel();
    }

    @Inject(
        method = "renderBreakingTexture",
        at = @At("HEAD")
    )
    private void renderBreakingTextureHead(CallbackInfo ci){
        FusionClient.IS_RENDERING_BREAKING_OVERLAY.set(true);
    }

    @Inject(
        method = "renderBreakingTexture",
        at = @At("TAIL")
    )
    private void renderBreakingTextureTail(CallbackInfo ci){
        FusionClient.IS_RENDERING_BREAKING_OVERLAY.remove();
    }
}
