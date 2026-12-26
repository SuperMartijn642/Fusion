package com.supermartijn642.fusion.model.modifiers.block;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import org.jetbrains.annotations.Nullable;

import javax.vecmath.Vector3f;

public class BlockModelModifierContext {

    private static final ThreadLocal<BlockModelModifierContext> CONTEXT = ThreadLocal.withInitial(BlockModelModifierContext::new);

    public static BlockModelModifierContext get(){
        return CONTEXT.get();
    }

    private final Vector3f randomOffset = new Vector3f();
    private BlockModelModifierBakedModel model;
    private int[] selection = new int[8];

    private BlockModelModifierContext(){
    }

    public void set(BlockModelModifierBakedModel model, IBlockAccess level, BlockPos pos, IBlockState state){
        int listCount = model.getListCount();
        if(this.selection.length < listCount)
            this.selection = new int[listCount];
        for(int i = 0; i < listCount; i++)
            this.selection[i] = model.selectModel(i, level, pos, state);
        this.model = model;
    }

    public void clear(){
        this.model = null;
    }

    public Vector3f getRandomOffset(){
        return this.randomOffset;
    }

    // The selection is only available for the model which is currently being rendered on this thread
    @Nullable
    int[] getSelection(BlockModelModifierBakedModel model){
        return this.model == model ? this.selection : null;
    }
}
