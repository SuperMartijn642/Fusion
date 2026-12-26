package com.supermartijn642.fusion.model.modifiers.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

public class BlockModelModifierContext {

    private static final ThreadLocal<BlockModelModifierContext> CONTEXT = ThreadLocal.withInitial(BlockModelModifierContext::new);

    public static BlockModelModifierContext get(){
        return CONTEXT.get();
    }

    private final Vector3f randomOffset = new Vector3f();
    private BlockModelModifierBakedModel model;
    private ModelData modelData;

    private BlockModelModifierContext(){
    }

    public void set(BlockModelModifierBakedModel model, BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData modelData){
        if(modelData == null || modelData.get(BlockModelModifierBakedModel.RENDER_DATA) == null)
            modelData = model.getModelData(level, pos, state, modelData);
        this.model = model;
        this.modelData = modelData;
    }

    public void clear(){
        this.model = null;
        this.modelData = null;
    }

    // The model data is only available for the model which is currently being rendered on this thread
    @Nullable
    public ModelData getModelData(BlockModelModifierBakedModel model){
        return this.model == model ? this.modelData : null;
    }

    public Vector3f getRandomOffset(){
        return this.randomOffset;
    }
}
