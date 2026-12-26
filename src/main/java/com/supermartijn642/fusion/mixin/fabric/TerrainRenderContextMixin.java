package com.supermartijn642.fusion.mixin.fabric;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Vector3f;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierBakedModel;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierContext;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierSubModel;
import net.fabricmc.fabric.impl.client.indigo.renderer.render.BlockRenderInfo;
import net.fabricmc.fabric.impl.client.indigo.renderer.render.TerrainRenderContext;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Created 10/07/2026 by SuperMartijn642
 */
@Mixin(TerrainRenderContext.class)
public abstract class TerrainRenderContextMixin {

    @Final
    @Shadow
    private BlockRenderInfo blockInfo;

    @Unique
    private final Vector3f randomOffset = new Vector3f();

    private TerrainRenderContextMixin(){
    }

    @Shadow
    private boolean tessellateBlock(BlockState state, BlockPos pos, BakedModel model, PoseStack poseStack){
        throw new AssertionError();
    }

    @Inject(
        method = "tessellateBlock",
        at = @At("HEAD"),
        cancellable = true
    )
    private void tessellateSubModels(BlockState state, BlockPos pos, BakedModel model, PoseStack poseStack, CallbackInfoReturnable<Boolean> ci){
        if(!(model instanceof BlockModelModifierBakedModel modifierModel))
            return;
        // The block's own offset has already been applied to the pose stack
        Vec3 blockOffset = state.getOffset(this.blockInfo.blockView, pos);
        BlockModelModifierContext context = BlockModelModifierContext.get();
        try{
            context.set(modifierModel, this.blockInfo.blockView, pos, state);
            for(BlockModelModifierSubModel subModel : modifierModel.getSubModels()){
                if(subModel.isEmpty())
                    continue;
                poseStack.pushPose();
                if(!subModel.usesBlockOffset()){
                    // Replace the block's own offset with the sub-model's offset
                    subModel.getOffset(blockOffset, pos, this.randomOffset);
                    poseStack.translate(this.randomOffset.x() - blockOffset.x, this.randomOffset.y() - blockOffset.y, this.randomOffset.z() - blockOffset.z);
                }
                this.tessellateBlock(state, pos, subModel, poseStack);
                poseStack.popPose();
            }
        }finally{
            context.clear();
        }
        ci.setReturnValue(false);
    }
}
