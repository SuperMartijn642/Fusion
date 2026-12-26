package com.supermartijn642.fusion.model.modifiers.block;

import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.vector.Vector3f;
import net.minecraft.world.IBlockDisplayReader;
import net.minecraftforge.client.model.data.EmptyModelData;
import net.minecraftforge.client.model.data.IModelData;
import org.jetbrains.annotations.Nullable;

public class BlockModelModifierContext {

    private static final ThreadLocal<BlockModelModifierContext> CONTEXT = ThreadLocal.withInitial(BlockModelModifierContext::new);

    public static BlockModelModifierContext get(){
        return CONTEXT.get();
    }

    private final Vector3f randomOffset = new Vector3f();
    private BlockModelModifierBakedModel model;
    private IBlockDisplayReader level;
    private BlockPos pos;
    private BlockState state;
    private IModelData modelData;

    private BlockModelModifierContext(){
    }

    public void set(BlockModelModifierBakedModel model, IBlockDisplayReader level, BlockPos pos, BlockState state, @Nullable IModelData modelData){
        this.modelData = modelData == null || modelData.getData(BlockModelModifierBakedModel.RENDER_DATA) == null ?
            model.getModelData(level, pos, state, modelData == null ? EmptyModelData.INSTANCE : modelData) :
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
    IModelData getModelData(BlockModelModifierBakedModel model){
        return this.model == model ? this.modelData : null;
    }

    @Nullable
    IModelData getModelData(BlockModelModifierBakedModel model, IBlockDisplayReader level, BlockPos pos, BlockState state){
        return this.model == model && this.level == level && this.state == state && this.pos.equals(pos) ? this.modelData : null;
    }
}
