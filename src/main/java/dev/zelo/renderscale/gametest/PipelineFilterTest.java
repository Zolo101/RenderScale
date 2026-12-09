//? >=1.21.5 && <1.21.11 {
/*package dev.zelo.renderscale.gametest;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import dev.zelo.renderscale.Constants;
import dev.zelo.renderscale.RenderScale;
import dev.zelo.renderscale.accessors.GICommandEncoderThing;
import dev.zelo.renderscale.config.RenderScaleConfig;
import org.lwjgl.system.MemoryStack;

import java.util.Arrays;

import static org.lwjgl.opengl.GL33C.*;

// Pixel assertions exercise the real shaders, including output sizes that differ
// from the window, transparent world pixels, resizing, and every filter choice.
final class PipelineFilterTest {
    static void verify() {
        var renderer = RenderScale.getInstance();
        var config = RenderScale.getConfig();
        boolean oldFsr = config.fsr;
        boolean oldLinear = config.forceBilinear;
        var oldFilter = config.downscaleFilter;
        var oldSharpening = config.sharpeningMode;
        int oldStrength = config.sharpeningStrength;
        TextureTarget input = new TextureTarget("Filter test input", 17, 13, true);
        TextureTarget output = new TextureTarget("Filter test output", 35, 27, true);
        try {
            verifyDepthCopy(input, output);
            var device = RenderSystem.getDevice();
            for (var pipeline : new com.mojang.blaze3d.pipeline.RenderPipeline[]{RenderScale.FSR_EASU_PIPELINE,
                    RenderScale.FSR_RCAS_PIPELINE, RenderScale.RGSS_PIPELINE, RenderScale.SGSS_PIPELINE}) {
                require(device.precompilePipeline(pipeline).isValid(), "Filter pipeline failed to compile: " + pipeline);
            }
            config.forceBilinear = true;
            for (int[] size : new int[][]{{17, 13, 35, 27}, {35, 27, 35, 27}, {34, 26, 17, 13},
                    {51, 39, 17, 13}, {68, 52, 17, 13}, {65, 49, 33, 25}, {51, 26, 17, 13}, {51, 13, 17, 13}}) {
                input.resize(size[0], size[1]);
                output.resize(size[2], size[3]);
                fill(input);
                config.fsr = false;
                config.sharpeningMode = RenderScaleConfig.SharpeningMode.OFF;
                config.downscaleFilter = RenderScaleConfig.DownscaleFilter.BILINEAR;
                byte[] baseline = render(renderer, input, output);
                double ratio = Math.min((double) input.width / output.width, (double) input.height / output.height);
                byte[] rotated = null;
                byte[] automatic = null;
                for (var filter : new RenderScaleConfig.DownscaleFilter[]{RenderScaleConfig.DownscaleFilter.RGSS,
                        RenderScaleConfig.DownscaleFilter.SGSS, RenderScaleConfig.DownscaleFilter.AUTO}) {
                    config.downscaleFilter = filter;
                    byte[] resolved = render(renderer, input, output);
                    if (ratio <= 1.0) {
                        require(Arrays.equals(baseline, resolved), "Grid filter must bypass native/upscale/single-axis scaling");
                        continue;
                    }
                    require(distance(baseline, resolved) > 0, "Grid resolve matches bilinear: " + filter);
                    if (filter == RenderScaleConfig.DownscaleFilter.RGSS) rotated = resolved;
                    if (filter == RenderScaleConfig.DownscaleFilter.SGSS) {
                        require(distance(rotated, resolved) > 0, "Sparse Grid matches RGSS");
                    }
                    if (filter == (ratio >= 3.0 ? RenderScaleConfig.DownscaleFilter.SGSS : RenderScaleConfig.DownscaleFilter.RGSS)) {
                        automatic = resolved;
                    }
                    if (filter == RenderScaleConfig.DownscaleFilter.AUTO) {
                        require(Arrays.equals(automatic, resolved), "Auto chose the wrong grid at " + ratio);
                    }
                    config.fsr = true;
                    require(Arrays.equals(resolved, render(renderer, input, output)), "FSR toggle changed downsampling");
                    config.fsr = false;
                    for (var mode : new RenderScaleConfig.SharpeningMode[]{RenderScaleConfig.SharpeningMode.RCAS,
                            RenderScaleConfig.SharpeningMode.RCAS_DENOISE}) {
                        config.sharpeningMode = mode;
                        config.sharpeningStrength = 0;
                        require(Arrays.equals(resolved, render(renderer, input, output)), "0% sharpening changed the image");
                        config.sharpeningStrength = 100;
                        byte[] strong = render(renderer, input, output);
                        require(distance(resolved, strong) > 0, "Sharpening did not change the image");
                        config.sharpeningStrength = 35;
                        require(distance(resolved, render(renderer, input, output)) < distance(resolved, strong),
                                "35% sharpening should be weaker than 100%");
                    }
                    config.sharpeningMode = RenderScaleConfig.SharpeningMode.OFF;
                }
                if (input.width <= output.width && input.height <= output.height) {
                    config.fsr = true;
                    byte[] fsr = render(renderer, input, output);
                    require(distance(baseline, fsr) > 0, "FSR did not change the image");
                    // Resource cleanup must permit reallocation and pipeline selection.
                    renderer.closeFullscreenResources();
                    require(Arrays.equals(fsr, render(renderer, input, output)), "FSR changed after recreating resources");
                }
                require(glGetError() == GL_NO_ERROR, "OpenGL error during pipeline filter test");
            }
            Constants.LOG.info("Pipeline filter tests PASSED: FSR upscale/native, RGSS/SGSS/Auto, sharpening, odd/asymmetric sizes, opaque output, resize and cleanup");
        } finally {
            input.destroyBuffers();
            output.destroyBuffers();
            config.fsr = oldFsr;
            config.forceBilinear = oldLinear;
            config.downscaleFilter = oldFilter;
            config.sharpeningMode = oldSharpening;
            config.sharpeningStrength = oldStrength;
        }
    }

    private static byte[] render(RenderScale renderer, TextureTarget input, TextureTarget output) {
        FilterMode previous = input.filterMode;
        renderer.blitAndBlendToTexture(input, output, FilterMode.LINEAR);
        require(input.filterMode == previous, "Input texture filtering leaked");
        byte[] pixels = pixels(output);
        require(Byte.toUnsignedInt(pixels[1]) < 60
                        && Byte.toUnsignedInt(pixels[((output.height - 1) * output.width) * 4 + 1]) > 160,
                "Image flipped, cropped, or not rendered to the output size");
        require(Math.abs(Byte.toUnsignedInt(pixels[2]) - 64) < 5, "Left edge is incorrect");
        require(Math.abs(Byte.toUnsignedInt(pixels[(output.width - 1) * 4 + 2]) - 192) < 5, "Right edge is incorrect");
        for (int i = 3; i < pixels.length; i += 4) require(Byte.toUnsignedInt(pixels[i]) == 255, "Output must be opaque");
        return pixels;
    }

    private static void fill(TextureTarget target) {
        int previous = glGetInteger(GL_TEXTURE_BINDING_2D);
        try (PixelStore ignored = new PixelStore(false); var stack = MemoryStack.stackPush()) {
            var data = stack.malloc(target.width * target.height * 4);
            for (int y = 0; y < target.height; y++) {
                for (int x = 0; x < target.width; x++) {
                    data.put((byte) (48 + ((x + y * 3) % 7) * 24));
                    data.put((byte) (32 + y * 160 / (target.height - 1)));
                    data.put((byte) (x < target.width / 2 ? 64 : 192)).put((byte) 0);
                }
            }
            data.flip();
            glBindTexture(GL_TEXTURE_2D, ((GlTexture) GICommandEncoderThing.unwrap(target.getColorTexture())).glId());
            glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, target.width, target.height, GL_RGBA, GL_UNSIGNED_BYTE, data);
        } finally {
            glBindTexture(GL_TEXTURE_2D, previous);
        }
    }

    private static byte[] pixels(TextureTarget target) {
        int previous = glGetInteger(GL_TEXTURE_BINDING_2D);
        try (PixelStore ignored = new PixelStore(true); var stack = MemoryStack.stackPush()) {
            var data = stack.malloc(target.width * target.height * 4);
            glBindTexture(GL_TEXTURE_2D, ((GlTexture) GICommandEncoderThing.unwrap(target.getColorTexture())).glId());
            glGetTexImage(GL_TEXTURE_2D, 0, GL_RGBA, GL_UNSIGNED_BYTE, data);
            byte[] result = new byte[data.remaining()];
            data.get(result);
            return result;
        } finally {
            glBindTexture(GL_TEXTURE_2D, previous);
        }
    }

    private static void verifyDepthCopy(TextureTarget input, TextureTarget output) {
        RenderSystem.getDevice().createCommandEncoder().clearDepthTexture(input.getDepthTexture(), 0.375);
        GICommandEncoderThing.get().renderScale$copyAndResizeTexture(input.getDepthTexture(), output.getDepthTexture(),
                0, 0, 0, 0, 0, input.width, input.height, output.width, output.height, true);
        int previous = glGetInteger(GL_TEXTURE_BINDING_2D);
        try (PixelStore ignored = new PixelStore(true); var stack = MemoryStack.stackPush()) {
            var data = stack.mallocFloat(output.width * output.height);
            glBindTexture(GL_TEXTURE_2D, ((GlTexture) GICommandEncoderThing.unwrap(output.getDepthTexture())).glId());
            glGetTexImage(GL_TEXTURE_2D, 0, GL_DEPTH_COMPONENT, GL_FLOAT, data);
            while (data.hasRemaining()) require(Math.abs(data.get() - 0.375f) < 0.00001f, "Resized depth copy failed");
        } finally {
            glBindTexture(GL_TEXTURE_2D, previous);
        }
    }

    private static long distance(byte[] a, byte[] b) {
        long result = 0;
        for (int i = 0; i < a.length; i++) {
            if (i % 4 != 3) result += Math.abs(Byte.toUnsignedInt(a[i]) - Byte.toUnsignedInt(b[i]));
        }
        return result;
    }

    private static final class PixelStore implements AutoCloseable {
        private final int[] parameters;
        private final int[] values = new int[4];

        PixelStore(boolean pack) {
            parameters = pack ? new int[]{GL_PACK_ROW_LENGTH, GL_PACK_SKIP_PIXELS, GL_PACK_SKIP_ROWS, GL_PACK_ALIGNMENT}
                    : new int[]{GL_UNPACK_ROW_LENGTH, GL_UNPACK_SKIP_PIXELS, GL_UNPACK_SKIP_ROWS, GL_UNPACK_ALIGNMENT};
            for (int i = 0; i < parameters.length; i++) {
                values[i] = glGetInteger(parameters[i]);
                glPixelStorei(parameters[i], i == 3 ? 1 : 0);
            }
        }

        @Override
        public void close() {
            for (int i = 0; i < parameters.length; i++) glPixelStorei(parameters[i], values[i]);
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
*///?}
