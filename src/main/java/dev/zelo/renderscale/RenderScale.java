package dev.zelo.renderscale;

//~ if >=26.3 'bindTexture("InSampler",' -> 'setUniform("InSampler",' {

import com.mojang.blaze3d.pipeline.MainTarget;
import com.mojang.blaze3d.pipeline.RenderTarget;

//? >= 1.21.5 {
//? >=26.3
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
//? >=26.3 && <26.4 {
/*import com.mojang.renderpearl.api.pipeline.RenderPipeline;
*///?} else
import com.mojang.blaze3d.pipeline.RenderPipeline;

//? >=1.21.5 && <26.1
//import com.mojang.blaze3d.platform.DepthTestFunction;

//? >=1.21.6 && <26.3
//import static net.minecraft.client.renderer.RenderPipelines.GLOBALS_SNIPPET;
//?}
import com.mojang.blaze3d.platform.Window;
//? <=26.1 {
/*import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
*///?}
import dev.zelo.renderscale.accessors.MainRenderTargetSetter;
import dev.zelo.renderscale.config.RenderScaleConfig;
import dev.zelo.renderscale.platform.Platform;
import me.shedaniel.autoconfig.ConfigHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.Nullable;

//? > 26.1 {
//? >=26.3 {
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
//?} else
//import com.mojang.blaze3d.PrimitiveTopology;
import net.minecraft.client.renderer.BindGroupLayouts;
//?}

//? >= 1.21.5 && < 1.21.11
//import dev.zelo.renderscale.accessors.GICommandEncoderThing;

//? >= 1.21.5 {
//? >=26.3 {
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.FilterMode;
//?} else {
/*import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.textures.FilterMode;
*///?}
//? >=26.4 {
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
//?} else
//import net.minecraft.client.renderer.RenderPipelines;
//?}

//? > 1.21.1
import net.minecraft.util.profiling.Profiler;

//? fabric {
import dev.zelo.renderscale.platform.fabric.FabricPlatform;
//?} neoforge {
/*import dev.zelo.renderscale.platform.neoforge.NeoforgePlatform;
 *///?} forge {
/*import dev.zelo.renderscale.platform.forge.ForgePlatform;
 *///?}

//? >= 1.21.5 {

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;

//? > 26.1 {
import java.util.Optional;
//? } else
//import java.util.OptionalInt;

//?}

public class RenderScale {
    private static Minecraft client = Minecraft.getInstance();

    // This is RenderScale's renderTarget (scaled)
    @Nullable
    public RenderTarget renderTarget;

    // This is Minecraft's renderTarget (native res)
    @Nullable
    public RenderTarget clientRenderTarget;

    @Nullable
    private RenderTarget intermediateTarget;

    //? >= 1.21.5 {
    public static final RenderPipeline FSR_EASU_PIPELINE = createFsrPipeline("easu", 0);
    public static final RenderPipeline FSR_RCAS_PIPELINE = createFsrPipeline("rcas", 0);

    private Object fsrDevice;
    private RenderPipeline fsrEasuPipeline = FSR_EASU_PIPELINE;
    private RenderPipeline fsrRcasPipeline = FSR_RCAS_PIPELINE;

    private static RenderPipeline createFsrPipeline(String pass, int fp16Extension) {
        String suffix = fp16Extension == 0 ? "" : "_fp16";
        RenderPipeline.Builder builder = fullscreenBuilder("pipeline/fsr_" + pass + suffix, "core/" + pass + suffix);
        // The explicit-gather workaround only applies to the RenderPearl
        // pipeline API; older families keep the native textureGather path.
        //? >=26.3 {
        if ("easu".equals(pass)) {
            builder.withShaderDefine("RENDERSCALE_EXPLICIT_GATHER");
        }
        //?}
        if (fp16Extension != 0) {
            builder.withShaderDefine("RENDERSCALE_FP16", fp16Extension);
        }
        return builder.build();
    }

    private void selectFsrPipelines() {
        var device = RenderSystem.getDevice();
        if (fsrDevice == device) return;
        fsrDevice = device;
        fsrEasuPipeline = FSR_EASU_PIPELINE;
        fsrRcasPipeline = FSR_RCAS_PIPELINE;

        int extension = 0;
        //? >=26.2 {
        String backend = device.getDeviceInfo().backendName();
        //?} else
        //String backend = device.getBackendName();
        if ("OpenGL".equals(backend)) {
            // DeviceInfo lists only extensions used by vanilla, not all supported
            // extensions. Query the active context after confirming the backend.
            var capabilities = org.lwjgl.opengl.GL.getCapabilities();
            // NVIDIA exposes FP16 (and accepts our GLSL 450 shaders) even in
            // Minecraft's OpenGL 3.3 context. Check the shader extensions rather
            // than the context version, then validate both compiled pipelines.
            if (capabilities.GL_AMD_gpu_shader_half_float) extension = 2;
            else if (capabilities.GL_NV_gpu_shader5) extension = 3;
            else {
                int count = org.lwjgl.opengl.GL30C.glGetInteger(org.lwjgl.opengl.GL30C.GL_NUM_EXTENSIONS);
                for (int i = 0; i < count; i++) {
                    String name = org.lwjgl.opengl.GL30C.glGetStringi(org.lwjgl.opengl.GL30C.GL_EXTENSIONS, i);
                    if ("GL_EXT_shader_explicit_arithmetic_types_float16".equals(name)
                            || "GL_EXT_shader_explicit_arithmetic_types".equals(name)) {
                        extension = 1;
                        break;
                    }
                }
            }
        }
        //? >=26.2 {
        if ("Vulkan".equals(backend) && dev.zelo.renderscale.compat.vulkan.VulkanFsrSupport.isEnabled(device)) {
            extension = 1;
        }
        //?}
        if (extension == 0) {
            Constants.LOG.info("FSR1: using FP32 (shader FP16 is unavailable)");
            return;
        }
        //? >=26.3 {
        // ShaderC consumes EXT syntax; SPIRV-Cross emits the driver's extension.
        extension = 1;
        //?}
        var easu = createFsrPipeline("easu", extension);
        var rcas = createFsrPipeline("rcas", extension);
        try {
            //? >=26.4 {
            var subpass = RenderPassLayouts.COLOR_ONLY.subpass(0);
            boolean valid = RenderSystem.getCompiledPipelineNullable(easu, subpass) != null
                    && RenderSystem.getCompiledPipelineNullable(rcas, subpass) != null;
            //?} else if >=26.3 {
            /*boolean valid = RenderSystem.getCompiledPipelineNullable(easu) != null
                    && RenderSystem.getCompiledPipelineNullable(rcas) != null;
            *///?} else {
            /*boolean valid = device.precompilePipeline(easu).isValid()
                    && device.precompilePipeline(rcas).isValid();
            *///?}
            if (valid) {
                fsrEasuPipeline = easu;
                fsrRcasPipeline = rcas;
                Constants.LOG.info("FSR1: using FP16");
            } else {
                Constants.LOG.warn("FSR1: FP16 shader compilation failed; using FP32");
            }
        } catch (RuntimeException exception) {
            Constants.LOG.warn("FSR1: FP16 shader compilation failed; using FP32", exception);
        }
    }

    //? <1.21.11
    //private static final RenderPipeline BLIT_PIPELINE = fullscreenPipeline("pipeline/blit", "core/blit");

    public static RenderPipeline RGSS_PIPELINE =
            fullscreenPipeline("pipeline/rgss", "core/rgss");

    public static RenderPipeline SGSS_PIPELINE =
            fullscreenPipeline("pipeline/sgss", "core/sgss");

    // The fullscreen pass chain differs per version family (pipeline lookup,
    // bind group layout, vertex format vs topology), so every screen-sized
    // blit goes through this one builder. Callers add their own defines with
    // the typed withShaderDefine overloads.
    private static RenderPipeline.Builder fullscreenBuilder(String location, String fragment) {
        //? >=26.3 {
        return RenderPipeline.builder().withBindGroupLayout(BindGroupLayouts.GLOBALS)
            .withColorTargetState(ColorTargetState.DEFAULT)
        //?} else if >=1.21.6 {
        /*return RenderPipeline.builder(GLOBALS_SNIPPET)
        *///?} else
        //return RenderPipeline.builder().withUniform("RenderScaleOutputSize", com.mojang.blaze3d.shaders.UniformType.VEC2)
            .withLocation(Identifier.fromNamespaceAndPath("renderscale", location))
            //? >=26.4 {
            .withVertexShader("core/screentriangle")
            //?} else if >=1.21.9 {
            /*.withVertexShader("core/screenquad")
            *///?} else
            //.withVertexShader("core/blit_screen")
            .withFragmentShader(Identifier.fromNamespaceAndPath("renderscale", fragment))
            //? <= 26.1 {
                /*//? >=1.21.5 && <26.1 {
            /^.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)

                ^///?}
                .withSampler("InSampler")
                //? >=1.21.9 {
                .withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES)
                //?} else
                //.withVertexFormat(DefaultVertexFormat.BLIT_SCREEN, VertexFormat.Mode.QUADS)
                *///?} else {

            .withBindGroupLayout(BindGroupLayouts.IN_SAMPLER)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            //?}
            ;
    }

    private static RenderPipeline fullscreenPipeline(String location, String fragment) {
        return fullscreenBuilder(location, fragment).build();
    }

    // Sharpening pipelines: newer versions have no float uniform setter,
    // so all pipeline versions use a shader define for the blend factor.
    // Each (strength preset, noise mode) pair gets its own
    // pipeline, built lazily on the render thread. The strength control
    // stores the same 5% presets, so this array is the whole domain
    // (21 presets x 2 noise modes).
    private static final RenderPipeline[] SHARPEN_PIPELINES = new RenderPipeline[42];

    private static RenderPipeline sharpenPipeline(int blendPercent, boolean denoise) {
        int preset = blendPercent / 5 + (denoise ? 21 : 0);
        if (SHARPEN_PIPELINES[preset] == null) {
            String name = "pipeline/sharpen_rcas" + (denoise ? "_denoise" : "") + "_" + blendPercent;
            RenderPipeline.Builder builder = fullscreenBuilder(name, "core/rcas")
                    .withShaderDefine("RENDERSCALE_SHARPNESS", blendPercent / 100.0f);
            if (denoise) {
                builder = builder.withShaderDefine("FSR_RCAS_DENOISE");
            }
            SHARPEN_PIPELINES[preset] = builder.build();
        }
        return SHARPEN_PIPELINES[preset];
    }
    //?}


    //? <=1.21.4
    //public final dev.zelo.renderscale.render.LegacyFsrRenderer legacyFsr = new dev.zelo.renderscale.render.LegacyFsrRenderer();

    private static RenderScale instance;
    private boolean shouldScale = false;
    private final DynamicScaleController dynamicScale = new DynamicScaleController();
    private Object dynamicScaleLevel;
    private Object dynamicScaleCamera;
    private float previousCameraYaw;
    private float previousCameraPitch;
    public boolean hasRun = false;

    public static final ConfigHolder<RenderScaleConfig> CONFIG = RenderScaleConfig.init();

    public static final Platform PLATFORM = createPlatformInstance();

    static Platform xplat() {
        return PLATFORM;
    }

    private static Platform createPlatformInstance() {
        //? fabric {
        return new FabricPlatform();
        //?} neoforge {
        /*return new NeoforgePlatform();
         *///?} forge {
        /*return new ForgePlatform();
         *///?}
    }

    // Fabric
    public static void init() {
        instance = new RenderScale();
    }

    // NeoForge made it so that the mod loads before Minecraft (but not fabric...), so this is needed to get the "actual" Minecraft instance
    public static void init(Minecraft client) {
        RenderScale.client = client;
        if (instance == null) {
            instance = new RenderScale();
        }
    }

    public static RenderScale getInstance() {
        return instance;
    }

    public static RenderScaleConfig getConfig() {
        return CONFIG.getConfig();
    }

    public void onResolutionChanged() {
        if (getWindow() == null) return;

        dynamicScale.reset(getConfig().getScale());

        ProfilerFiller profiler = getProfile();
        profiler.push("renderscale_resize_targets");

        resizeRenderTarget();

        profiler.pop();
    }

    public void setClientRenderTarget(RenderTarget renderTarget) {
        //? < 26.2 {
        /*((MainRenderTargetSetter) client).renderScale$setMainRenderTarget(renderTarget);
        *///? } else
        ((MainRenderTargetSetter) client.gameRenderer).renderScale$setMainRenderTarget(renderTarget);
    }

    public ProfilerFiller getProfile() {
        //? > 1.21.1 {
        return Profiler.get();
        //? } else
        //return RenderScale.client.getProfiler();
    }

    public void setShouldScale(boolean shouldScale) {
        ProfilerFiller profiler = getProfile();
        profiler.push("renderscale_rescaling");
        //? >= 1.21.5 {
        this.shouldScale = shouldScale;

        Window window = client.getWindow();
        int width = window.getWidth();
        int height = window.getHeight();

        int scaledWidth = Math.clamp(width, 1, 65536);
        int scaledHeight = Math.clamp(height, 1, 65536);



        if (renderTarget == null) {
            renderTarget = new MainTarget(scaledWidth, scaledHeight);
        }

        if (clientRenderTarget == null) {
            //? < 26.2 {
            /*clientRenderTarget = client.getMainRenderTarget();
            *///? } else
            clientRenderTarget = client.gameRenderer.mainRenderTarget();
        }

        if (shouldScale) {
            setClientRenderTarget(renderTarget);
        } else {
            try {
                setClientRenderTarget(clientRenderTarget);
                blitAndBlendToTexture(renderTarget, clientRenderTarget, getConfig().getFilter() ? FilterMode.LINEAR : FilterMode.NEAREST);
                //? <1.21.11 {
                /*GICommandEncoderThing.get().renderScale$copyAndResizeTexture(
                        renderTarget.getDepthTexture(), clientRenderTarget.getDepthTexture(),
                        0, 0, 0, 0, 0,
                        renderTarget.width, renderTarget.height,
                        width, height, true
                );
                *///?}
            } catch (Exception e) {
                Constants.LOG.error("Error copying texture", e);
            }
        }
        //?} else {
        /*if (this.shouldScale == shouldScale) return;

        Window window = client.getWindow();
        if (renderTarget == null) {
            this.shouldScale = true;
            renderTarget = new MainTarget(window.getWidth(), window.getHeight());
        }

        this.shouldScale = shouldScale;

        if (shouldScale) {
            clientRenderTarget = client.getMainRenderTarget();

            //? forge {
            /^// Forge mods may enable a combined depth/stencil buffer on the main
            // target. Preserve that format before Oculus attaches our world target.
            if (clientRenderTarget.isStencilEnabled() && !renderTarget.isStencilEnabled()) {
                renderTarget.enableStencil();
            }
            ^///?}

            setClientRenderTarget(renderTarget);
            //? <= 1.21.4 {
            /^renderTarget.bindWrite(true);
            ^///?}
        } else {
            //? forge {
            /^// A mod can also enable stencil while our target is the main target.
            if (renderTarget.isStencilEnabled() && !clientRenderTarget.isStencilEnabled()) {
                clientRenderTarget.enableStencil();
            }
            ^///?}
            setClientRenderTarget(clientRenderTarget);
            //? <= 1.21.4 {
            /^client.getMainRenderTarget().bindWrite(true);
            ^///?}

            if (!legacyFsr.blit(renderTarget, clientRenderTarget, getConfig())) {
                renderTarget.setFilterMode(getConfig().getFilter()
                        ? org.lwjgl.opengl.GL11.GL_LINEAR : org.lwjgl.opengl.GL11.GL_NEAREST);
                //? <=1.21.1 {
                /^// Keep the explicit blended copy for the Sodium/KubeJS compatibility path.
                renderTarget.blitToScreen(window.getWidth(), window.getHeight(), false);
                ^///?} else {
                // Vanilla's framebuffer blit hardcodes nearest-neighbour filtering
                // in 1.21.3/4, regardless of the source texture's filter mode.
                com.mojang.blaze3d.platform.GlStateManager._glBindFramebuffer(
                        org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, renderTarget.frameBufferId);
                com.mojang.blaze3d.platform.GlStateManager._glBlitFrameBuffer(
                        0, 0, renderTarget.width, renderTarget.height, 0, 0, window.getWidth(), window.getHeight(),
                        org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT, getConfig().getFilter()
                                ? org.lwjgl.opengl.GL11.GL_LINEAR : org.lwjgl.opengl.GL11.GL_NEAREST);
                com.mojang.blaze3d.platform.GlStateManager._glBindFramebuffer(
                        org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, clientRenderTarget.frameBufferId);
                //?}
            }
        }
        *///?}
        profiler.pop();
    }

    // Takes into account shouldScale
    public double getCurrentScaleFactor() {
        return shouldScale ? getRenderScaleFactor() : 1;
    }

    public double getRenderScaleFactor() {
        return getConfig().isDynamicScaleEnabled()
                ? Math.max(getConfig().getMinimumScale(), Math.min(getConfig().getScale(), dynamicScale.getScale()))
                : getConfig().getScale();
    }

    public String getScalingMode() {
        double scale = getRenderScaleFactor();
        boolean upsampling = scale < 1.0;
        boolean downsampling = scale > 1.0;
        if (renderTarget != null && clientRenderTarget != null) {
            upsampling = renderTarget.width < clientRenderTarget.width
                    || renderTarget.height < clientRenderTarget.height;
            downsampling = renderTarget.width > clientRenderTarget.width
                    || renderTarget.height > clientRenderTarget.height;
            scale = Math.min((double) renderTarget.width / clientRenderTarget.width,
                    (double) renderTarget.height / clientRenderTarget.height);
        }
        String direction = downsampling ? "Downsampling" : upsampling ? "Upsampling" : "Native";
        //? <=1.21.4 {
        /*if (getConfig().fsr && !downsampling && !legacyFsr.isFailed()) {
            return direction + ", FSR1 " + legacyFsr.precision();
        }
        *///?}
        // Match the blit pass: FSR also runs at native resolution, but not when downsampling.
        //? >= 1.21.5 {
        if (getConfig().fsr && !downsampling) {
            return direction + ", FSR1 " + (fsrEasuPipeline == FSR_EASU_PIPELINE ? "FP32" : "FP16");
        }
        //?}
        // Both dimensions must be larger, matching the grid-filter blit path.
        if (scale > 1.0
                //? <=1.21.4
                //&& !legacyFsr.isFailed()
        ) {
            var samplingFilter = getConfig().getDownscaleFilter().resolve(scale);
            if (samplingFilter == RenderScaleConfig.DownscaleFilter.RGSS
                    || samplingFilter == RenderScaleConfig.DownscaleFilter.SGSS) {
                return direction + ", " + samplingFilter.name();
            }
        }
        return direction + (getConfig().getFilter() ? ", Linear" : ", Nearest");
    }

    public void updateDynamicScale() {
        RenderScaleConfig config = getConfig();
        if (dynamicScaleLevel != client.level) {
            dynamicScaleLevel = client.level;
            dynamicScale.reset(config.getScale());
            dynamicScaleCamera = null;
        }
        if (!config.isDynamicScaleEnabled()) {
            dynamicScale.reset(config.getScale());
            return;
        }
        //? >= 26.2 {
        boolean hasScreen = client.gui.screen() != null || client.gui.overlay() != null;
        //?} else
        //boolean hasScreen = client.screen != null || client.getOverlay() != null;
        if (client.level == null || hasScreen
                || client.isPaused() || !client.isWindowActive()) {
            dynamicScale.resetTiming();
            dynamicScaleCamera = null;
            return;
        }
        var camera = client.getCameraEntity();
        if (camera == null) {
            dynamicScale.resetTiming();
            dynamicScaleCamera = null;
            return;
        }
        float yaw = camera.getYRot();
        float pitch = camera.getXRot();
        float yawChange = (yaw - previousCameraYaw) % 360.0f;
        if (yawChange > 180) yawChange -= 360;
        if (yawChange < -180) yawChange += 360;
        boolean cameraMoving = camera == dynamicScaleCamera
                && (Math.abs(yawChange) > 0.01f || Math.abs(pitch - previousCameraPitch) > 0.01f);
        dynamicScaleCamera = camera;
        previousCameraYaw = yaw;
        previousCameraPitch = pitch;
        if (dynamicScale.update(System.nanoTime(), config.getTargetFrameRate(), config.aggressionLevel.strength,
                config.getMinimumScale(), config.getScale(), cameraMoving)) {
            resizeRenderTarget(false);
            // Exclude render-target allocation time from the next sample.
            dynamicScale.resetTiming();
        }
    }

    @Nullable
    private Window getWindow() {
        return client.getWindow();
    }

    public void resizeRenderTarget() {
        resizeRenderTarget(true);
    }

    private void resizeRenderTarget(boolean reloadResources) {
        resize(renderTarget);
        // The intermediate target (FSR upscale or supersampling sharpening) is output-sized and is resized by the blit pass.
        //? <= 1.21.1 {
        /*resize(client.levelRenderer.entityTarget());

        if (hasRun) {
            if (reloadResources) client.levelRenderer.onResourceManagerReload(client.getResourceManager());
            else client.levelRenderer.resize(client.getWindow().getWidth(), client.getWindow().getHeight());
        }
        *///?}
    }

    public int clamp(int number, int min, int max) {
        return Math.max(min, Math.min(number, max));
    }

    private void resize(@Nullable RenderTarget renderTarget) {
        if (renderTarget == null) return;

        boolean prev = shouldScale;
        shouldScale = true;

        Window window = client.getWindow();
        int width = window.getWidth();
        int height = window.getHeight();

        int scaledWidth = clamp(width, 1, 65536);
        int scaledHeight = clamp(height, 1, 65536);

        if (renderTarget.width == scaledWidth && renderTarget.height == scaledHeight) {
            shouldScale = prev;
            return;
        }

        //? >= 1.21.2 {
        renderTarget.resize(scaledWidth, scaledHeight);
        //?} else {
        /*renderTarget.resize(scaledWidth, scaledHeight, true);
        *///?}

        shouldScale = prev;
    }

    //? >= 1.21.5 {
    public void blitAndBlendToTexture(final RenderTarget input, final RenderTarget output, final FilterMode filter) {
        RenderSystem.assertOnRenderThread();

        if (getConfig().fsr && input.width <= output.width && input.height <= output.height) {
            selectFsrPipelines();
            RenderTarget intermediate = ensureIntermediateTarget(output.width, output.height);
            fullscreenPass("FSR: EASU", fsrEasuPipeline, intermediate, input, filter);
            fullscreenPass("FSR: RCAS", fsrRcasPipeline, output, intermediate, filter);
        } else if (input.width > output.width && input.height > output.height
                && getConfig().getDownscaleFilter() != RenderScaleConfig.DownscaleFilter.BILINEAR) {
            // 1st pass, Supersampling
            double ratio = Math.min((double) input.width / output.width, (double) input.height / output.height);
            RenderPipeline pipeline = getConfig().getDownscaleFilter().resolve(ratio) == RenderScaleConfig.DownscaleFilter.SGSS
                    ? SGSS_PIPELINE : RGSS_PIPELINE;
            String passName = pipeline == SGSS_PIPELINE ? "SGSS downsample" : "RGSS downsample";
            // 2nd pass, Sharpening
            float blend = getConfig().getSharpeningBlend();
            boolean sharpen = getConfig().getSharpeningMode() != RenderScaleConfig.SharpeningMode.OFF && blend > 0.0f;
            if (sharpen) {
                RenderTarget intermediate = ensureIntermediateTarget(output.width, output.height);
                fullscreenPass(passName, pipeline, intermediate, input, FilterMode.LINEAR);
                boolean denoise = getConfig().getSharpeningMode() == RenderScaleConfig.SharpeningMode.RCAS_DENOISE;
                fullscreenPass(denoise ? "RCAS sharpen (noise-protected)" : "RCAS sharpen",
                        sharpenPipeline(Math.round(blend * 100.0f), denoise), output, intermediate, FilterMode.NEAREST);
            } else {
                fullscreenPass(passName, pipeline, output, input, FilterMode.LINEAR);
            }
        } else {
            // Tracy blit is weird because I believe it's technically a debug pass.
            // However, it looks exactly the same as vanilla, so it's probably fine.
            //? >=1.21.11 {
            fullscreenPass("Blit render target", RenderPipelines.TRACY_BLIT, output, input, filter);
            //?} else
            //fullscreenPass("Blit render target", BLIT_PIPELINE, output, input, filter);
        }


    }

    // Output-sized lazily created/resize intermediate, shared by the FSR EASU
    // upscale and the supersampling sharpening pass.
    private RenderTarget ensureIntermediateTarget(int width, int height) {
        if (intermediateTarget == null) {
            // TODO: maybe use TextureTarget, we're wasting like 32MB of VRAM here
            intermediateTarget = new MainTarget(width, height);
//                intermediateTarget = new TextureTarget("FSR: Intermediate", width, height);
        } else if (intermediateTarget.width != width || intermediateTarget.height != height) {
            intermediateTarget.resize(width, height);
        }
        return intermediateTarget;
    }

    //? >=1.21.6 && <1.21.11 {
    /*private com.mojang.blaze3d.buffers.GpuBuffer fullscreenGlobals;
    private int fullscreenWidth, fullscreenHeight;

    private com.mojang.blaze3d.buffers.GpuBuffer fullscreenGlobals(int width, int height) {
        if (fullscreenGlobals == null || fullscreenWidth != width || fullscreenHeight != height) {
            if (fullscreenGlobals != null) fullscreenGlobals.close();
            try (var stack = org.lwjgl.system.MemoryStack.stackPush()) {
                // Match the std140 Globals layout; these shaders only read ScreenSize.
                var data = stack.calloc(32);
                data.putFloat(0, width).putFloat(4, height);
                fullscreenGlobals = RenderSystem.getDevice().createBuffer(() -> "RenderScale output size",
                        com.mojang.blaze3d.buffers.GpuBuffer.USAGE_UNIFORM, data);
            }
            fullscreenWidth = width;
            fullscreenHeight = height;
        }
        return fullscreenGlobals;
    }
    *///?}

    public void closeFullscreenResources() {
        if (renderTarget != null && renderTarget != clientRenderTarget) {
            renderTarget.destroyBuffers();
        }
        renderTarget = null;
        if (intermediateTarget != null) {
            intermediateTarget.destroyBuffers();
            intermediateTarget = null;
        }
        //? >=1.21.6 && <1.21.11 {
        /*if (fullscreenGlobals != null) {
            fullscreenGlobals.close();
            fullscreenGlobals = null;
        }
        *///?}
        clientRenderTarget = null;
        fsrDevice = null;
    }

    private void fullscreenPass(String name, RenderPipeline pipeline, RenderTarget output, RenderTarget input, FilterMode filter) {
        //? >=1.21.6 && <1.21.11
        //var globals = fullscreenGlobals(output.width, output.height);
        // Before sampler objects, filtering belongs to the texture. Restore it
        // after the pass so shader mods see the original render-target state.
        //? <1.21.11 {
        /*FilterMode previousFilter = input.filterMode;
        input.setFilterMode(filter);
        *///?}
        //? >=26.4 {
        try (RenderPass renderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> name, RenderPassLayouts.COLOR_ONLY, output.getColorTextureView(), Optional.empty())) {
        //?} else if >=26.2 {
        /*try (RenderPass renderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> name, output.getColorTextureView(), Optional.empty())) {
        *///?} else if >=1.21.6 {
        /*try (RenderPass renderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> name, output.getColorTextureView(), OptionalInt.empty())) {
        *///?} else
        //try (RenderPass renderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(output.getColorTexture(), OptionalInt.empty())) {
            setPipeline(renderPass, pipeline);
            //? >=1.21.11 {
            RenderSystem.bindDefaultUniforms(renderPass);
            renderPass.setUniform("InSampler", input.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(filter));
            //?} else if >=1.21.6 {
            /*renderPass.setUniform("Globals", globals);
            renderPass.bindSampler("InSampler", input.getColorTextureView());
            *///?} else {
            /*renderPass.setUniform("RenderScaleOutputSize", (float) output.width, (float) output.height);
            renderPass.bindSampler("InSampler", input.getColorTexture());
            *///?}
            //? <1.21.9 {
            /*var indices = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
            renderPass.setVertexBuffer(0, RenderSystem.getQuadVertexBuffer());
            renderPass.setIndexBuffer(indices.getBuffer(6), indices.type());
            //? >=1.21.6 {
            renderPass.drawIndexed(0, 0, 6, 1);
            //?} else
            //renderPass.drawIndexed(0, 6);
            *///?} else if <26.2 {
            /*renderPass.draw(0, 3);
            *///?} else
            renderPass.draw(3, 1, 0, 0);
        //? <1.21.11 {
        /*} finally {
            input.setFilterMode(previousFilter);
        *///?}
        }
    }

    private static void setPipeline(RenderPass renderPass, RenderPipeline pipeline) {
        //? >=26.4 {
        renderPass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, renderPass.activeSubpass()));
        //?} else if >=26.3 {
        /*renderPass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
        *///?} else
        //renderPass.setPipeline(pipeline);
    }
    //?}
}
//~}
