package com.supermartijn642.fusion.model.modifiers.block;

import com.supermartijn642.fusion.FusionClient;
import com.supermartijn642.fusion.api.model.predicates.blockstate.BlockStateModelPredicate;
import com.supermartijn642.fusion.model.WrappedBakedModel;
import net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.Supplier;

/**
 * Created 19/09/2024 by SuperMartijn642
 */
public class BlockModelModifierBakedModel extends WrappedBakedModel {

    private final BakedModel original;
    private final List<ConditionalModel> defaultModelOverrides;
    private final List<List<ConditionalModel>> appendModels;
    private final TextureAtlasSprite particleSprite;
    private final boolean ambientOcclusion;
    private final List<List<ConditionalModel>> modelLists;
    private final BlockModelModifierSubModel[] subModels;

    BlockModelModifierBakedModel(BakedModel original, List<ConditionalModel> defaultModelOverrides, List<List<ConditionalModel>> appendModels){
        super(original);
        this.original = original;
        this.defaultModelOverrides = defaultModelOverrides;
        this.appendModels = appendModels;

        // Resolve default context properties
        TextureAtlasSprite particleSprite = this.original.getParticleIcon();
        boolean ambientOcclusion = true;
        for(ConditionalModel override : this.defaultModelOverrides){
            if(override.conditions == null || override.conditions.test(null, null, null)){
                particleSprite = override.model.getParticleIcon();
                ambientOcclusion = override.model.useAmbientOcclusion();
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

    BakedModel getOriginal(){
        return this.original;
    }

    int getListCount(){
        return this.modelLists.size();
    }

    ConditionalModel getModel(int list, int index){
        return this.modelLists.get(list).get(index);
    }

    int selectModel(int list, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos, @Nullable BlockState state){
        // First model whose conditions are met is selected
        List<ConditionalModel> models = this.modelLists.get(list);
        for(int i = 0; i < models.size(); i++){
            BlockStateModelPredicate conditions = models.get(i).conditions;
            if(conditions == null || conditions.test(level, pos, state))
                return i;
        }
        return -1;
    }

    @Override
    public void emitBlockQuads(BlockAndTintGetter level, BlockState state, BlockPos pos, Supplier<RandomSource> randomSupplier, RenderContext context){
        // Check whether the breaking overlay is being rendered
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();

        // Default model
        overrides:
        {
            for(ConditionalModel override : this.defaultModelOverrides){
                if(override.conditions == null || override.conditions.test(level, pos, state)){
                    if(!isBreakingOverlay || override.showBreakingOverlay)
                        ((FabricBakedModel)override.model).emitBlockQuads(level, state, pos, randomSupplier, context);
                    break overrides;
                }
            }
            ((FabricBakedModel)this.original).emitBlockQuads(level, state, pos, randomSupplier, context);
        }

        // Append models
        for(List<ConditionalModel> appendEntry : this.appendModels){
            // First model whose conditions are met is submitted
            for(ConditionalModel conditional : appendEntry){
                if(conditional.conditions == null || conditional.conditions.test(level, pos, state)){
                    if(!isBreakingOverlay || conditional.showBreakingOverlay){
                        ((FabricBakedModel)conditional.model).emitBlockQuads(level, state, pos, randomSupplier, context);
                    }
                    break;
                }
            }
        }
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction cullDirection, RandomSource random){
        long seed = random.nextLong();
        random.setSeed(seed);

        // Check whether the breaking overlay is being rendered
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();

        // Collect all quads
        List<BakedQuad> quads = new ArrayList<>();

        // Default model
        overrides:
        {
            for(ConditionalModel override : this.defaultModelOverrides){
                if(override.conditions == null || override.conditions.test(null, null, null)){
                    if(!isBreakingOverlay || override.showBreakingOverlay)
                        quads.addAll(override.model.getQuads(state, cullDirection, random));
                    break overrides;
                }
            }
            quads.addAll(this.original.getQuads(state, cullDirection, random));
        }

        // Append models
        for(List<ConditionalModel> appendEntry : this.appendModels){
            // First model whose conditions are met is submitted
            for(ConditionalModel conditional : appendEntry){
                if(conditional.conditions == null || conditional.conditions.test(null, null, null)){
                    if(!isBreakingOverlay || conditional.showBreakingOverlay){
                        random.setSeed(seed);
                        quads.addAll(conditional.model.getQuads(state, cullDirection, random));
                    }
                    break;
                }
            }
        }
        return quads;
    }

    @Override
    public boolean isVanillaAdapter(){
        return false;
    }

    @Override
    public TextureAtlasSprite getParticleIcon(){
        return this.particleSprite;
    }

    @Override
    public boolean useAmbientOcclusion(){
        return this.ambientOcclusion;
    }

    record ConditionalModel(BakedModel model, @Nullable BlockStateModelPredicate conditions, boolean showBreakingOverlay, RandomOffsetFunction randomOffset) {
    }
}
