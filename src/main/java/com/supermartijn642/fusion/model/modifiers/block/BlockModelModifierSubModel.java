package com.supermartijn642.fusion.model.modifiers.block;

import com.supermartijn642.fusion.FusionClient;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public class BlockModelModifierSubModel implements BlockStateModel {

    // Other mods may hold onto this model and use it from other threads, so it must stay immutable
    private final BlockModelModifierBakedModel parent;
    private final RandomOffsetFunction randomOffset;
    private final int startList, endList;

    BlockModelModifierSubModel(BlockModelModifierBakedModel parent, RandomOffsetFunction randomOffset, int startList, int endList){
        this.parent = parent;
        this.randomOffset = randomOffset;
        this.startList = startList;
        this.endList = endList;
    }

    public boolean usesBlockOffset(){
        return this.randomOffset == RandomOffsetFunction.MATCH_BLOCK;
    }

    public void getOffset(Vec3 original, BlockPos pos, Vector3f output){
        this.randomOffset.getOffset(original, pos, output);
    }

    private @Nullable BlockStateModel getModel(int list, @Nullable int[] selection, boolean isBreakingOverlay, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos, @Nullable BlockState state){
        int index = selection == null ? this.parent.selectModel(list, level, pos, state) : selection[list];
        if(index < 0)
            return null;
        BlockModelModifierBakedModel.ConditionalModel model = this.parent.getModel(list, index);
        // The selected model may belong to another sub-model
        if(!model.randomOffset().equals(this.randomOffset) || (isBreakingOverlay && !model.showBreakingOverlay()))
            return null;
        return model.model();
    }

    @Override
    public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts){
        int[] selection = BlockModelModifierContext.get().getSelection(this.parent, level, pos, state);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();
        long seed = random.nextLong();
        for(int i = this.startList; i < this.endList; i++){
            BlockStateModel model = this.getModel(i, selection, isBreakingOverlay, level, pos, state);
            if(model != null){
                random.setSeed(seed);
                model.collectParts(level, pos, state, random, parts);
            }
        }
    }

    @Override
    public void collectParts(RandomSource random, List<BlockStateModelPart> parts){
        int[] selection = BlockModelModifierContext.get().getSelection(this.parent);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();
        long seed = random.nextLong();
        for(int i = this.startList; i < this.endList; i++){
            BlockStateModel model = this.getModel(i, selection, isBreakingOverlay, null, null, null);
            if(model != null){
                random.setSeed(seed);
                model.collectParts(random, parts);
            }
        }
    }

    @Override
    public @Nullable Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random){
        // Collect keys for all models
        List<Object> keys = new ArrayList<>(this.endList - this.startList + 1);
        keys.add(this);

        int[] selection = BlockModelModifierContext.get().getSelection(this.parent, level, pos, state);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();
        long seed = random.nextLong();
        for(int i = this.startList; i < this.endList; i++){
            BlockStateModel model = this.getModel(i, selection, isBreakingOverlay, level, pos, state);
            if(model != null){
                random.setSeed(seed);
                Object key = model.createGeometryKey(level, pos, state, random);
                if(key == null)
                    return null;
                keys.add(key);
            }
        }
        return keys;
    }

    @Override
    public Material.Baked particleMaterial(){
        int[] selection = BlockModelModifierContext.get().getSelection(this.parent);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();
        for(int i = this.startList; i < this.endList; i++){
            BlockStateModel model = this.getModel(i, selection, isBreakingOverlay, null, null, null);
            if(model != null)
                return model.particleMaterial();
        }
        return this.parent.particleMaterial();
    }

    @Override
    public Material.Baked particleMaterial(BlockAndTintGetter level, BlockPos pos, BlockState state){
        int[] selection = BlockModelModifierContext.get().getSelection(this.parent, level, pos, state);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();
        for(int i = this.startList; i < this.endList; i++){
            BlockStateModel model = this.getModel(i, selection, isBreakingOverlay, level, pos, state);
            if(model != null)
                return model.particleMaterial(level, pos, state);
        }
        return this.parent.particleMaterial(level, pos, state);
    }

    @Override
    public @BakedQuad.MaterialFlags int materialFlags(){
        int[] selection = BlockModelModifierContext.get().getSelection(this.parent);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();
        int materialFlags = 0;
        for(int i = this.startList; i < this.endList; i++){
            BlockStateModel model = this.getModel(i, selection, isBreakingOverlay, null, null, null);
            if(model != null)
                materialFlags |= model.materialFlags();
        }
        return materialFlags;
    }

    @Override
    public @BakedQuad.MaterialFlags int materialFlags(BlockAndTintGetter level, BlockPos pos, BlockState state){
        int[] selection = BlockModelModifierContext.get().getSelection(this.parent, level, pos, state);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();
        int materialFlags = 0;
        for(int i = this.startList; i < this.endList; i++){
            BlockStateModel model = this.getModel(i, selection, isBreakingOverlay, level, pos, state);
            if(model != null)
                materialFlags |= model.materialFlags(level, pos, state);
        }
        return materialFlags;
    }
}
