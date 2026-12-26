package com.supermartijn642.fusion.model.modifiers.block;

import com.mojang.math.Vector3f;
import com.supermartijn642.fusion.FusionClient;
import net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class BlockModelModifierSubModel implements BakedModel, FabricBakedModel {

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

    public boolean isEmpty(){
        return this.getFirstModel() == null;
    }

    private @Nullable BakedModel getModel(int list, @Nullable int[] selection, boolean isBreakingOverlay, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos, @Nullable BlockState state){
        int index = selection == null ? this.parent.selectModel(list, level, pos, state) : selection[list];
        if(index < 0)
            return null;
        BlockModelModifierBakedModel.ConditionalModel model = this.parent.getModel(list, index);
        // The selected model may belong to another sub-model
        if(!model.randomOffset().equals(this.randomOffset) || (isBreakingOverlay && !model.showBreakingOverlay()))
            return null;
        return model.model();
    }

    private @Nullable BakedModel getFirstModel(){
        int[] selection = BlockModelModifierContext.get().getSelection(this.parent);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();
        for(int i = this.startList; i < this.endList; i++){
            BakedModel model = this.getModel(i, selection, isBreakingOverlay, null, null, null);
            if(model != null)
                return model;
        }
        return null;
    }

    private BakedModel getFirstModelOrOriginal(){
        BakedModel model = this.getFirstModel();
        return model == null ? this.parent.getOriginal() : model;
    }

    @Override
    public boolean isVanillaAdapter(){
        return false;
    }

    @Override
    public void emitBlockQuads(BlockAndTintGetter level, BlockState state, BlockPos pos, Supplier<RandomSource> randomSupplier, RenderContext context){
        int[] selection = BlockModelModifierContext.get().getSelection(this.parent, level, pos, state);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();
        for(int i = this.startList; i < this.endList; i++){
            BakedModel model = this.getModel(i, selection, isBreakingOverlay, level, pos, state);
            if(model != null)
                ((FabricBakedModel)model).emitBlockQuads(level, state, pos, randomSupplier, context);
        }
    }

    @Override
    public void emitItemQuads(ItemStack stack, Supplier<RandomSource> randomSupplier, RenderContext context){
        int[] selection = BlockModelModifierContext.get().getSelection(this.parent);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();
        for(int i = this.startList; i < this.endList; i++){
            BakedModel model = this.getModel(i, selection, isBreakingOverlay, null, null, null);
            if(model != null)
                ((FabricBakedModel)model).emitItemQuads(stack, randomSupplier, context);
        }
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction cullDirection, RandomSource random){
        int[] selection = BlockModelModifierContext.get().getSelection(this.parent);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();
        List<BakedQuad> quads = new ArrayList<>();
        for(int i = this.startList; i < this.endList; i++){
            BakedModel model = this.getModel(i, selection, isBreakingOverlay, null, null, null);
            if(model != null)
                quads.addAll(model.getQuads(state, cullDirection, random));
        }
        return quads;
    }

    @Override
    public boolean useAmbientOcclusion(){
        return this.getFirstModelOrOriginal().useAmbientOcclusion();
    }

    @Override
    public boolean isGui3d(){
        return this.getFirstModelOrOriginal().isGui3d();
    }

    @Override
    public boolean usesBlockLight(){
        return this.getFirstModelOrOriginal().usesBlockLight();
    }

    @Override
    public boolean isCustomRenderer(){
        return this.getFirstModelOrOriginal().isCustomRenderer();
    }

    @Override
    public TextureAtlasSprite getParticleIcon(){
        BakedModel model = this.getFirstModel();
        return model == null ? this.parent.getParticleIcon() : model.getParticleIcon();
    }

    @Override
    public ItemTransforms getTransforms(){
        return this.getFirstModelOrOriginal().getTransforms();
    }

    @Override
    public ItemOverrides getOverrides(){
        return this.getFirstModelOrOriginal().getOverrides();
    }
}
