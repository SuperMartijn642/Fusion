package com.supermartijn642.fusion.model.modifiers.block;

import com.supermartijn642.fusion.FusionClient;
import com.supermartijn642.fusion.api.model.predicates.blockstate.BlockStateModelPredicate;
import com.supermartijn642.fusion.model.BlockRenderContext;
import com.supermartijn642.fusion.model.ModelRenderTypeHelper;
import com.supermartijn642.fusion.model.WrappedBakedModel;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.client.MinecraftForgeClient;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Created 19/09/2024 by SuperMartijn642
 */
public class BlockModelModifierBakedModel extends WrappedBakedModel {

    private final IBakedModel original;
    private final List<ConditionalModel> defaultModelOverrides;
    private final List<List<ConditionalModel>> appendModels;
    private final TextureAtlasSprite particleSprite;
    private final boolean ambientOcclusion;
    private final List<List<ConditionalModel>> modelLists;
    private final BlockModelModifierSubModel[] subModels;

    BlockModelModifierBakedModel(IBakedModel original, List<ConditionalModel> defaultModelOverrides, List<List<ConditionalModel>> appendModels){
        super(original);
        this.original = original;
        this.defaultModelOverrides = defaultModelOverrides;
        this.appendModels = appendModels;

        // Resolve default context properties
        TextureAtlasSprite particleSprite = this.original.getParticleTexture();
        boolean ambientOcclusion = this.original.isAmbientOcclusion();
        for(ConditionalModel override : this.defaultModelOverrides){
            if(override.conditions == null || override.conditions.test(null, null, null)){
                particleSprite = override.model.getParticleTexture();
                ambientOcclusion = override.model.isAmbientOcclusion();
                break;
            }
        }
        this.particleSprite = particleSprite;
        this.ambientOcclusion = ambientOcclusion;

        // Combine the default model and append models
        List<ConditionalModel> defaultModels = new ArrayList<>(defaultModelOverrides);
        ConditionalModel lastOverride = defaultModelOverrides.isEmpty() ? null : defaultModelOverrides.get(defaultModelOverrides.size() - 1);
        if(lastOverride == null || (lastOverride.conditions != null && !lastOverride.conditions.alwaysTrue())) // If the last override always matches, the original model will never be reached
            defaultModels.add(new ConditionalModel(original, null, true, RandomOffsetFunction.MATCH_BLOCK));
        this.modelLists = new ArrayList<>(appendModels.size() + 1);
        this.modelLists.add(defaultModels);
        this.modelLists.addAll(appendModels);
        this.subModels = this.createSubModels();
    }

    private BlockModelModifierSubModel[] createSubModels(){
        List<BlockModelModifierSubModel> subModels = new ArrayList<>();
        RandomOffsetFunction groupOffset = null;
        int groupStart = 0;
        for(int i = 0; i < this.modelLists.size(); i++){
            Set<RandomOffsetFunction> offsets = new LinkedHashSet<>();
            for(ConditionalModel model : this.modelLists.get(i))
                offsets.add(model.randomOffset);

            // Neighbouring lists with the same offset share a sub-model
            if(offsets.size() == 1 && offsets.contains(groupOffset))
                continue;
            if(groupOffset != null)
                subModels.add(new BlockModelModifierSubModel(this, groupOffset, groupStart, i));
            groupOffset = null;

            if(offsets.size() == 1){
                groupOffset = offsets.iterator().next();
                groupStart = i;
            }else{
                for(RandomOffsetFunction offset : offsets)
                    subModels.add(new BlockModelModifierSubModel(this, offset, i, i + 1));
            }
        }
        if(groupOffset != null)
            subModels.add(new BlockModelModifierSubModel(this, groupOffset, groupStart, this.modelLists.size()));
        return subModels.toArray(new BlockModelModifierSubModel[0]);
    }

    public BlockModelModifierSubModel[] getSubModels(){
        return this.subModels;
    }

    IBakedModel getOriginal(){
        return this.original;
    }

    int getListCount(){
        return this.modelLists.size();
    }

    ConditionalModel getModel(int list, int index){
        return this.modelLists.get(list).get(index);
    }

    int selectModel(int list, @Nullable IBlockAccess level, @Nullable BlockPos pos, @Nullable IBlockState state){
        // First model whose conditions are met is selected
        List<ConditionalModel> models = this.modelLists.get(list);
        for(int i = 0; i < models.size(); i++){
            BlockStateModelPredicate conditions = models.get(i).conditions;
            if(conditions == null || conditions.test(level, pos, state))
                return i;
        }
        return -1;
    }

    int selectModel(int list, @Nullable int[] selection, @Nullable BlockRenderContext renderContext){
        if(selection != null)
            return selection[list];
        return renderContext == null ?
            this.selectModel(list, null, null, null) :
            this.selectModel(list, renderContext.level(), renderContext.pos(), renderContext.state());
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable IBlockState state, @Nullable EnumFacing cullDirection, long seed){
        // Get the selected models
        int[] selection = BlockModelModifierContext.get().getSelection(this);
        BlockRenderContext blockRenderContext = FusionClient.BLOCK_RENDER_CONTEXT.get();

        // Check whether the breaking overlay is being rendered
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();

        // Check whether we need to check the models' render types against the given one
        BlockRenderLayer renderType = MinecraftForgeClient.getRenderLayer();
        boolean doRenderTypeCheck = renderType != null && state != null;
        boolean isDefaultRenderType = !doRenderTypeCheck || ModelRenderTypeHelper.couldBlockRenderInLayerOriginally(state, renderType);

        // Collect all quads
        List<BakedQuad> quads = new ArrayList<>();

        // Default model and append models
        for(int i = 0; i < this.modelLists.size(); i++){
            int index = this.selectModel(i, selection, blockRenderContext);
            if(index == -1)
                continue;
            ConditionalModel conditional = this.getModel(i, index);
            if((!isBreakingOverlay || conditional.showBreakingOverlay) &&
                (!doRenderTypeCheck || ModelRenderTypeHelper.canRenderInLayer(conditional.model, state, renderType, isDefaultRenderType)))
                quads.addAll(conditional.model.getQuads(state, cullDirection, seed));
        }
        return quads;
    }

    @Override
    public boolean canRenderInLayer(IBlockState state, BlockRenderLayer renderType){
        // Check whether the render type is a default one for the state
        boolean isDefaultRenderType = ModelRenderTypeHelper.couldBlockRenderInLayerOriginally(state, renderType);

        // Default model
        for(ConditionalModel override : this.defaultModelOverrides){
            if(ModelRenderTypeHelper.canRenderInLayer(override.model, state, renderType, isDefaultRenderType))
                return true;
        }
        if(ModelRenderTypeHelper.canRenderInLayer(this.original, state, renderType, isDefaultRenderType))
            return true;

        // Append models
        for(List<ConditionalModel> appendEntry : this.appendModels){
            for(ConditionalModel conditional : appendEntry){
                if(ModelRenderTypeHelper.canRenderInLayer(conditional.model, state, renderType, isDefaultRenderType))
                    return true;
            }
        }
        return false;
    }

    @Override
    public TextureAtlasSprite getParticleTexture(){
        return this.particleSprite;
    }

    @Override
    public boolean isAmbientOcclusion(){
        return this.ambientOcclusion;
    }

    static final class ConditionalModel {
        final IBakedModel model;
        final @Nullable BlockStateModelPredicate conditions;
        final boolean showBreakingOverlay;
        final RandomOffsetFunction randomOffset;

        ConditionalModel(IBakedModel model, @Nullable BlockStateModelPredicate conditions, boolean showBreakingOverlay, RandomOffsetFunction randomOffset){
            this.model = model;
            this.conditions = conditions;
            this.showBreakingOverlay = showBreakingOverlay;
            this.randomOffset = randomOffset;
        }
    }
}
