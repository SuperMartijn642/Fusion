package com.supermartijn642.fusion.model.modifiers.block;

import com.mojang.math.Vector3f;
import net.minecraftforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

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

    public void set(BlockModelModifierBakedModel model, ModelData modelData){
        this.model = model;
        this.modelData = modelData;
    }

    public void clear(){
        this.model = null;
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
}
