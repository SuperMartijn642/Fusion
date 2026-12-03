package com.supermartijn642.fusion;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;

/**
 * Created 26/04/2023 by SuperMartijn642
 */
@Mod(modid = Tags.MOD_ID, name = Tags.MOD_NAME, version = Tags.MOD_VERSION, dependencies = "required-after:forge@" + Tags.FORGE_DEPENDENCY, clientSideOnly = true)
public class Fusion {

    public static final String MODID = "fusion";

    public static ResourceLocation identifier(String path){
        return new ResourceLocation(MODID, path);
    }

    public Fusion(){
        // Initialize Fusion stuff if this is on the client
        if(FMLCommonHandler.instance().getSide().isClient())
            FusionClient.init();
    }
}
