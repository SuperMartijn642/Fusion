package com.supermartijn642.fusion.model.modifiers.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

public class BlockModelModifierContext {

    private static final ThreadLocal<BlockModelModifierContext> CONTEXT = ThreadLocal.withInitial(BlockModelModifierContext::new);

    public static BlockModelModifierContext get(){
        return CONTEXT.get();
    }

    private BlockModelModifierBakedModel model;
    private BlockAndTintGetter level;
    private BlockPos pos;
    private BlockState state;
    private int[] selection = new int[8];
    private final Vector3f randomOffset = new Vector3f();

    private BlockModelModifierContext(){
    }

    public void set(BlockModelModifierBakedModel model, BlockAndTintGetter level, BlockPos pos, BlockState state){
        int listCount = model.getListCount();
        if(this.selection.length < listCount)
            this.selection = new int[listCount];
        for(int i = 0; i < listCount; i++)
            this.selection[i] = model.selectModel(i, level, pos, state);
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
    }

    // For renderers which are shared between threads
    public Vector3f getRandomOffset(){
        return this.randomOffset;
    }

    // The selection is only available for the model which is currently being rendered on this thread
    @Nullable
    int[] getSelection(BlockModelModifierBakedModel model){
        return this.model == model ? this.selection : null;
    }

    @Nullable
    int[] getSelection(BlockModelModifierBakedModel model, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos, @Nullable BlockState state){
        return this.model == model && this.level == level && this.state == state && this.pos.equals(pos) ? this.selection : null;
    }
}
