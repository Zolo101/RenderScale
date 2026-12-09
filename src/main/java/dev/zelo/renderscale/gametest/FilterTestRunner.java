//? >=1.21.3 && <1.21.11 {
/*package dev.zelo.renderscale.gametest;

import dev.zelo.renderscale.Constants;
import net.minecraft.client.Minecraft;

// Opt-in GPU tests for both loaders, without generating a world.
public final class FilterTestRunner {
    private static boolean finished;

    public static void frameRendered() {
        if (System.getProperty("renderscale.filtertest") == null || finished) return;
        Minecraft client = Minecraft.getInstance();
        if (client.getOverlay() != null || client.screen == null) return;
        finished = true;
        try {
            //? <=1.21.4 {
            LegacyFsrTest.verify();
            //?} else
            //PipelineFilterTest.verify();
            Constants.LOG.info("RenderScale filter tests PASSED");
            client.stop();
        } catch (Throwable failure) {
            Constants.LOG.error("RenderScale filter tests FAILED", failure);
            Runtime.getRuntime().halt(1);
        }
    }
}
*///?}
