package com.supermartijn642.fusion.model.custom.quad;

import com.supermartijn642.fusion.api.model.custom.quad.MutableQuad;
import com.supermartijn642.fusion.api.model.custom.quad.QuadAccess;
import com.supermartijn642.fusion.util.BakedQuadHelper;
import com.supermartijn642.fusion.util.PackedLightingHelper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import org.jetbrains.annotations.Nullable;

import javax.vecmath.Vector3f;

/**
 * Created 11/09/2024 by SuperMartijn642
 */
public class MutableQuadImpl implements MutableQuad {

    public static MutableQuad create(){
        return new MutableQuadImpl();
    }

    static {
        if(BlockRenderLayer.values().length > 31)
            throw new AssertionError("More than 31 chunk render types!");
    }

    // Flags
    private static final int SHADE = 0;
    private static final int LIGHT_EMISSION = 1; // 4 bits
    private static final int EMISSIVE = 5;
    private static final int FACING = 6; // 3 bits
    private static final int CHUNK_RENDER_TYPE = 9; // 5 bits
    // Vertices
    private static final int VERTEX_SIZE = 3 + 2;
    private static final int VERTEX_POSITION = 0; // 3 floats
    private static final int VERTEX_UV = 3; // 2 floats

    private final float[] vertices = new float[4 * VERTEX_SIZE];
    private int flags;
    private int tintIndex = -1;
    private EnumFacing facing;
    private TextureAtlasSprite sprite;

    private BakedQuad bakedQuadCache;

    public MutableQuadImpl(){
    }

    @Override
    public MutableQuad copyFrom(QuadAccess quad){
        MutableQuadImpl impl = (MutableQuadImpl)quad;
        System.arraycopy(impl.vertices, 0, this.vertices, 0, this.vertices.length);
        this.flags = impl.flags;
        this.sprite = impl.sprite;
        this.tintIndex = impl.tintIndex;
        this.bakedQuadCache = impl.bakedQuadCache;
        return this;
    }

    @Override
    public MutableQuad copyBakedQuad(BakedQuad quad){
        this.bakedQuadCache = quad;
        VertexFormat format = quad.getFormat();
        for(int i = 0; i < 4; i++){
            int offset = i * VERTEX_SIZE + VERTEX_POSITION;
            this.vertices[offset] = BakedQuadHelper.getPosX(format, quad.getVertexData(), i);
            this.vertices[offset + 1] = BakedQuadHelper.getPosY(format, quad.getVertexData(), i);
            this.vertices[offset + 2] = BakedQuadHelper.getPosZ(format, quad.getVertexData(), i);
            offset = i * VERTEX_SIZE + VERTEX_UV;
            this.vertices[offset] = BakedQuadHelper.getU(format, quad.getVertexData(), i);
            this.vertices[offset + 1] = BakedQuadHelper.getV(format, quad.getVertexData(), i);
        }
        this.sprite = quad.getSprite();
        this.tintIndex = quad.getTintIndex();
        this.flags = 0;
        this.flags |= ((quad.getFace().ordinal() + 1) << FACING);
        if(quad.shouldApplyDiffuseLighting())
            this.flags |= (1 << SHADE);
        int lightEmission = 0;
        if(BakedQuadHelper.hasLighting(format)){
            lightEmission = 15;
            for(int i = 0; i < 4; i++){
                int lighting = BakedQuadHelper.getLighting(format, quad.getVertexData(), i);
                lighting = Math.min(PackedLightingHelper.unpackBlock(lighting), PackedLightingHelper.unpackSky(lighting));
                if(lighting < lightEmission)
                    lightEmission = lighting;
            }
        }
        this.flags |= (lightEmission << LIGHT_EMISSION);
        return this;
    }

    @Override
    public MutableQuad createCopy(){
        return new MutableQuadImpl().copyFrom(this);
    }

    @Override
    public MutableQuad position(int vertexIndex, float x, float y, float z){
        int offset = vertexIndex * VERTEX_SIZE + VERTEX_POSITION;
        this.vertices[offset] = x;
        this.vertices[offset + 1] = y;
        this.vertices[offset + 2] = z;
        this.flags &= ~(7 << FACING);
        this.invalidateBakedQuadCache();
        return this;
    }

    @Override
    public MutableQuad position(int vertexIndex, Vector3f position){
        return this.position(vertexIndex, position.x, position.y, position.z);
    }

    @Override
    public Vector3f copyPosition(int vertexIndex, @Nullable Vector3f dest){
        if(dest == null)
            dest = new Vector3f();
        int offset = vertexIndex * VERTEX_SIZE + VERTEX_POSITION;
        dest.set(
            this.vertices[offset],
            this.vertices[offset + 1],
            this.vertices[offset + 2]
        );
        return dest;
    }

    @Override
    public Vector3f position(int vertexIndex){
        return this.copyPosition(vertexIndex, null);
    }

    @Override
    public float x(int vertexIndex){
        int offset = vertexIndex * VERTEX_SIZE + VERTEX_POSITION;
        return this.vertices[offset];
    }

    @Override
    public float y(int vertexIndex){
        int offset = vertexIndex * VERTEX_SIZE + VERTEX_POSITION;
        return this.vertices[offset + 1];
    }

    @Override
    public float z(int vertexIndex){
        int offset = vertexIndex * VERTEX_SIZE + VERTEX_POSITION;
        return this.vertices[offset + 2];
    }

    @Override
    public MutableQuad uv(int vertexIndex, float u, float v){
        int offset = vertexIndex * VERTEX_SIZE + VERTEX_UV;
        this.vertices[offset] = u;
        this.vertices[offset + 1] = v;
        this.invalidateBakedQuadCache();
        return this;
    }

    @Override
    public float u(int vertexIndex){
        int offset = vertexIndex * VERTEX_SIZE + VERTEX_UV;
        return this.vertices[offset];
    }

    @Override
    public float v(int vertexIndex){
        int offset = vertexIndex * VERTEX_SIZE + VERTEX_UV;
        return this.vertices[offset + 1];
    }

    @Override
    public EnumFacing facing(){
        int ordinal = (this.flags >> FACING) & 7;
        if(ordinal == 0){
            int offsetV0 = VERTEX_POSITION;
            int offsetV1 = VERTEX_SIZE + VERTEX_POSITION;
            int offsetV2 = 2 * VERTEX_SIZE + VERTEX_POSITION;
            EnumFacing facing = BakedQuadHelper.calculateFacing(
                this.vertices[offsetV0], this.vertices[offsetV0 + 1], this.vertices[offsetV0 + 2],
                this.vertices[offsetV1], this.vertices[offsetV1 + 1], this.vertices[offsetV1 + 2],
                this.vertices[offsetV2], this.vertices[offsetV2 + 1], this.vertices[offsetV2 + 2]
            );
            if(facing == null)
                facing = EnumFacing.UP;
            this.flags |= ((facing.ordinal() + 1) << FACING);
            return facing;
        }
        return EnumFacing.values()[ordinal - 1];
    }

    @Override
    public MutableQuad sprite(TextureAtlasSprite sprite){
        this.sprite = sprite;
        this.invalidateBakedQuadCache();
        return this;
    }

    @Override
    public TextureAtlasSprite sprite(){
        return this.sprite;
    }

    @Override
    public MutableQuad renderLayer(BlockRenderLayer renderLayer){
        this.flags = (this.flags & ~(31 << CHUNK_RENDER_TYPE)) | ((renderLayer == null ? 0 : renderLayer.ordinal() + 1) << CHUNK_RENDER_TYPE);
        return this;
    }

    @Override
    public BlockRenderLayer renderLayer(){
        int ordinal = (this.flags >> CHUNK_RENDER_TYPE) & 31;
        return ordinal == 0 ? null : BlockRenderLayer.values()[ordinal - 1];
    }

    @Override
    public MutableQuad tintIndex(int tintIndex){
        this.tintIndex = tintIndex;
        this.invalidateBakedQuadCache();
        return this;
    }

    @Override
    public int tintIndex(){
        return this.tintIndex;
    }

    @Override
    public MutableQuad shade(boolean shade){
        this.flags = shade ? this.flags | (1 << SHADE) : this.flags & ~(1 << SHADE);
        this.invalidateBakedQuadCache();
        return this;
    }

    @Override
    public boolean shade(){
        return (this.flags & (1 << SHADE)) != 0;
    }

    @Override
    public MutableQuad lightEmission(int lightEmission){
        lightEmission = Math.min(Math.max(lightEmission, 0), 15);
        this.flags = (this.flags & ~(15 << LIGHT_EMISSION)) | (lightEmission << LIGHT_EMISSION);
        this.invalidateBakedQuadCache();
        return this;
    }

    @Override
    public int lightEmission(){
        return (this.flags >> LIGHT_EMISSION) & 15;
    }

    @Override
    public MutableQuad emissive(boolean emissive){
        this.flags = emissive ? this.flags | (1 << EMISSIVE) : this.flags & ~(1 << EMISSIVE);
        this.invalidateBakedQuadCache();
        return this;
    }

    @Override
    public boolean emissive(){
        return (this.flags & (1 << EMISSIVE)) != 0;
    }

    private void invalidateBakedQuadCache(){
        this.bakedQuadCache = null;
    }

    public BakedQuad toBakedQuad(){
        if(this.bakedQuadCache == null){
            if(this.sprite == null)
                throw new IllegalStateException("No sprite was specified!");
            VertexFormat format = BakedQuadHelper.getCombinedVertexFormat();
            int[] vertices = BakedQuadHelper.createVertices(format);
            for(int i = 0; i < 4; i++){
                int offset = i * VERTEX_SIZE + VERTEX_POSITION;
                BakedQuadHelper.setPosition(format, vertices, i, this.vertices[offset], this.vertices[offset + 1], this.vertices[offset + 2]);
                BakedQuadHelper.setColor(format, vertices, i, -1);
                offset = i * VERTEX_SIZE + VERTEX_UV;
                BakedQuadHelper.setUV(format, vertices, i, this.vertices[offset], this.vertices[offset + 1]);
            }
            boolean emissive = this.emissive();
            int lightEmission = emissive ? 15 : this.lightEmission();
            if(lightEmission > 0){
                int lighting = PackedLightingHelper.pack(lightEmission, lightEmission);
                for(int i = 0; i < 4; i++)
                    BakedQuadHelper.setLighting(format, vertices, i, lighting);
            }
            BakedQuadHelper.fillNormals(format, vertices);
            this.bakedQuadCache = new BakedQuad(
                vertices,
                this.tintIndex,
                this.facing(),
                this.sprite,
                !emissive && this.shade(),
                format
            );
        }
        return this.bakedQuadCache;
    }
}
