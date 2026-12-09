//? >=1.21.3 && <=1.21.4 {
/*package dev.zelo.renderscale.mixin;

import dev.kikugie.fletching_table.annotation.MixinEnvironment;
import dev.zelo.renderscale.RenderScale;
import net.minecraft.client.renderer.ShaderManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ShaderManager.class)
@MixinEnvironment(type = MixinEnvironment.Env.CLIENT)
public abstract class MixinShaderManager {
    @Inject(method = "apply(Lnet/minecraft/client/renderer/ShaderManager$Configs;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V", at = @At("HEAD"))
    private void renderScale$reloadLegacyShaders(CallbackInfo callbackInfo) {
        if (RenderScale.getInstance() != null) RenderScale.getInstance().legacyFsr.close();
    }
}
*///?}
