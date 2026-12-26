package com.supermartijn642.fusion.mixin.indium;

import com.mojang.math.Vector3f;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierBakedModel;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierContext;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierSubModel;
import link.infra.indium.renderer.render.TerrainBlockRenderInfo;
import link.infra.indium.renderer.render.TerrainRenderContext;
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
public abstract class TerrainRenderContextMixinIndium {

    @Final
    @Shadow
    private TerrainBlockRenderInfo blockInfo;
    @Shadow
    private Vec3 modelOffset;

    @Unique
    private final Vector3f randomOffset = new Vector3f();

    private TerrainRenderContextMixinIndium(){
    }

    @Shadow
    private boolean tessellateBlock(BlockState state, BlockPos pos, BlockPos origin, BakedModel model, Vec3 modelOffset){
        throw new AssertionError();
    }

    @Inject(
        method = "tessellateBlock",
        at = @At("HEAD"),
        cancellable = true
    )
    private void tessellateSubModels(BlockState state, BlockPos pos, BlockPos origin, BakedModel model, Vec3 modelOffset, CallbackInfoReturnable<Boolean> ci){
        if(!(model instanceof BlockModelModifierBakedModel modifierModel))
            return;
        BlockModelModifierContext context = BlockModelModifierContext.get();
        try{
            context.set(modifierModel, this.blockInfo.blockView, pos, state);
            for(BlockModelModifierSubModel subModel : modifierModel.getSubModels()){
                if(subModel.isEmpty())
                    continue;
                Vec3 offset = modelOffset;
                if(!subModel.usesBlockOffset()){
                    // The block's own offset is only used when matching the block, so there's no need to pass it
                    subModel.getOffset(Vec3.ZERO, pos, this.randomOffset);
                    offset = new Vec3(this.randomOffset.x(), this.randomOffset.y(), this.randomOffset.z());
                }
                this.tessellateBlock(state, pos, origin, subModel, offset);
            }
        }finally{
            context.clear();
        }
        ci.setReturnValue(true);
    }
}
