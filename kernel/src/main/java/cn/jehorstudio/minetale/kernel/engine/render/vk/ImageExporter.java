package cn.jehorstudio.minetale.kernel.engine.render.vk;

import cn.jehorstudio.minetale.kernel.engine.render.display.*;
import cn.jehorstudio.minetale.kernel.engine.vulkan.GpuMemory;
import cn.jehorstudio.minetale.kernel.engine.vulkan.SubmissionQueue.SemaphorePair;

import static cn.jehorstudio.minetale.kernel.engine.render.display.DisplayTarget.*;
import static cn.jehorstudio.minetale.kernel.engine.render.display.OutputGeneration.*;
import static org.lwjgl.vulkan.VK13.VK_IMAGE_TILING_OPTIMAL;

final class ImageExporter {
    private final GpuMemory memory;
    private final HandleKind kind;
    private final Tiling tiling;

    ImageExporter(GpuMemory memory, HandleKind kind, int tiling) {
        this.memory = memory;
        this.kind = kind;
        this.tiling = tiling == VK_IMAGE_TILING_OPTIMAL ? Tiling.OPTIMAL : Tiling.LINEAR;
    }

    SharedSlot exportSlot(int index, GpuMemory.ExportedImage image, SemaphorePair sync) {
        var desc = image.image().desc;
        var handle = new ExternalHandle(kind, memory.export(image));
        ExternalHandle ready = null;
        try {
            var info = new SharedImageInfo(handle, image.bytes(), new Extent(desc.width(), desc.height()), tiling);
            ready = new ExternalHandle(kind, sync.exportReady());
            return new SharedSlot(index, info, ready, new ExternalHandle(kind, sync.exportReleased()));
        } catch (Throwable error) {
            handle.close();
            if (ready != null) ready.close();
            throw error;
        }
    }
}
