package com.supermartijn642.fusion.mixin.indium;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierBakedModel;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierContext;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierSubModel;
import link.infra.indium.renderer.render.AbstractBlockRenderContext;
import link.infra.indium.renderer.render.TerrainRenderContext;
import me.jellysquid.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;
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
public abstract class TerrainRenderContextMixinIndium extends AbstractBlockRenderContext {

    @Shadow
    private boolean didOutput;

    @Unique
    private final Vector3f randomOffset = new Vector3f();
    @Unique
    private BlockRenderContext dummyRenderContext;
    @Unique
    private final BlockPos.MutableBlockPos dummyOrigin = new BlockPos.MutableBlockPos();

    private TerrainRenderContextMixinIndium(){
    }

    @Shadow
    private boolean tessellateBlock(BlockRenderContext context){
        throw new AssertionError();
    }

    @Inject(
        method = "tessellateBlock",
        at = @At("HEAD"),
        cancellable = true
    )
    private void tessellateSubModels(BlockRenderContext context, CallbackInfoReturnable<Boolean> ci){
        if(!(context.model() instanceof BlockModelModifierBakedModel modifierModel))
            return;
        BlockAndTintGetter level = context.world();
        if(this.dummyRenderContext == null || this.dummyRenderContext.world() != level)
            this.dummyRenderContext = new BlockRenderContext(level);
        Vector3fc origin = context.origin();
        this.dummyOrigin.set(origin.x(), origin.y(), origin.z());
        BlockPos pos = context.pos();
        BlockState state = context.state();
        long seed = context.seed();
        boolean rendered = false;
        BlockModelModifierContext modifierContext = BlockModelModifierContext.get();
        try{
            modifierContext.set(modifierModel, this.blockInfo.blockView, pos, state);
            for(BlockModelModifierSubModel subModel : modifierModel.getSubModels()){
                if(subModel.isEmpty())
                    continue;
                this.dummyRenderContext.update(pos, this.dummyOrigin, state, subModel, seed);
                this.tessellateBlock(this.dummyRenderContext);
                if(this.didOutput)
                    rendered = true;
            }
        }finally{
            modifierContext.clear();
        }
        this.didOutput = rendered;
        ci.setReturnValue(rendered);
    }

    @ModifyExpressionValue(
        method = "tessellateBlock",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getOffset(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/Vec3;"
        )
    )
    private Vec3 modifyRandomOffset(Vec3 original, @Local BlockRenderContext context){
        if(context.model() instanceof BlockModelModifierSubModel subModel && !subModel.usesBlockOffset()){
            subModel.getOffset(original, context.pos(), this.randomOffset);
            return new Vec3(this.randomOffset.x(), this.randomOffset.y(), this.randomOffset.z());
        }
        return original;
    }
}
