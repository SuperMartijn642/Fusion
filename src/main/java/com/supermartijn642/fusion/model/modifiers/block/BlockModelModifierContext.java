package com.supermartijn642.fusion.model.modifiers.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

public class BlockModelModifierContext {

    private static final ThreadLocal<BlockModelModifierContext> CONTEXT = ThreadLocal.withInitial(BlockModelModifierContext::new);

    public static BlockModelModifierContext get(){
        return CONTEXT.get();
    }

    private final Vector3f randomOffset = new Vector3f();
    private BlockModelModifierBakedModel model;
    private BlockAndTintGetter level;
    private BlockPos pos;
    private BlockState state;
    private ModelData modelData;

    private BlockModelModifierContext(){
    }

    public void set(BlockModelModifierBakedModel model, BlockAndTintGetter level, BlockPos pos, BlockState state, @Nullable ModelData modelData){
        this.modelData = modelData == null || modelData.get(BlockModelModifierBakedModel.RENDER_DATA) == null ?
            model.getModelData(level, pos, state, ModelData.EMPTY) :
            modelData;
        this.model = model;
        this.level = level;
        this.pos = pos;
        this.state = state;
    }

    public void clear(){
        this.model = null;
        this.level = null;
        this.pos = null;
        this.state = null;
        this.modelData = null;
    }

    // For renderers which are shared between threads
    public Vector3f getRandomOffset(){
        return this.randomOffset;
    }

    // The model data is only available for the model which is currently being rendered on this thread
    @Nullable
    ModelData getModelData(BlockModelModifierBakedModel model){
        return this.model == model ? this.modelData : null;
    }

    @Nullable
    ModelData getModelData(BlockModelModifierBakedModel model, BlockAndTintGetter level, BlockPos pos, BlockState state){
        return this.model == model && this.level == level && this.state == state && this.pos.equals(pos) ? this.modelData : null;
    }
}
