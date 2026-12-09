//? >= 1.21.5 && < 1.21.11 {

/*package dev.zelo.renderscale.accessors;

import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.textures.GpuTexture;

public interface GICommandEncoderThing extends CommandEncoder {
    static GICommandEncoderThing get() {
        var device = com.mojang.blaze3d.systems.RenderSystem.getDevice();
        //? neoforge && >=1.21.9 {
        while (device instanceof net.neoforged.neoforge.client.blaze3d.validation.ValidationGpuDevice wrapper) {
            device = wrapper.getRealDevice();
        }
        //?}
        return (GICommandEncoderThing) device.createCommandEncoder();
    }

    static GpuTexture unwrap(GpuTexture texture) {
        //? neoforge && >=1.21.9 {
        while (texture instanceof net.neoforged.neoforge.client.blaze3d.validation.ValidationGpuTexture wrapper) {
            texture = wrapper.getRealTexture();
        }
        //?}
        return texture;
    }

    void renderScale$copyAndResizeTexture(GpuTexture source, GpuTexture destination,
                                                 int mipLevel, int destX, int destY,
                                                 int sourceX, int sourceY,
                                                 int sourceWidth, int sourceHeight,
                                                 int destWidth, int destHeight, boolean isDepth);
}
*///?}
