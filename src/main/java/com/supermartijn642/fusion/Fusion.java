package com.supermartijn642.fusion;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ExtensionPoint;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import org.apache.commons.lang3.tuple.Pair;

/**
 * Created 26/04/2023 by SuperMartijn642
 */
@Mod("fusion")
public class Fusion {

    public static final String MODID = "fusion";

    public static ResourceLocation identifier(String path){
        return new ResourceLocation(MODID, path);
    }

    public Fusion(){
        // Accept any version from the server
        ModLoadingContext.get().registerExtensionPoint(ExtensionPoint.DISPLAYTEST, () -> Pair.of(() -> "", (a, b) -> true));
        // Initialize Fusion stuff if this is on the client
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> FusionClient::init);
    }
}
