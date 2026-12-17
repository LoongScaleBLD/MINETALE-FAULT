package cn.jehorstudio.minetale.opengl;

import cn.jehorstudio.minetale.kernel.engine.render.display.*;
import org.lwjgl.opengl.*;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.Platform;

import java.nio.ByteOrder;
import java.util.EnumSet;
import java.util.UUID;

import static cn.jehorstudio.minetale.kernel.engine.render.display.DisplayTarget.*;
import static cn.jehorstudio.minetale.kernel.engine.render.display.GpuCompatibilityException.CheckStage.*;
import static cn.jehorstudio.minetale.kernel.engine.render.display.OutputGeneration.SharedSlot;
import static org.lwjgl.opengl.EXTMemoryObject.*;
import static org.lwjgl.opengl.GL42C.*;

/** 只在拥有宿主 GL 上下文的线程检查身份和导入, 导入成功立刻移交单个句柄 */
public final class ImageImporter {
    public record ImportedSlot(int texture, int memory, int ready, int released, Extent extent) {}
    private DeviceId id;

    public DisplayTarget target() {
        var caps = GL.getCapabilities();
        var kind = switch (Platform.get()) {
            case WINDOWS -> HandleKind.OPAQUE_WIN32;
            case LINUX -> HandleKind.OPAQUE_FD;
            default -> throw new GpuCompatibilityException(null, HOST, "共享句柄平台", "Win32 或 FD", Platform.get());
        };
        boolean win = kind == HandleKind.OPAQUE_WIN32;
        boolean memory = caps.GL_EXT_memory_object && (win ? caps.GL_EXT_memory_object_win32 : caps.GL_EXT_memory_object_fd);
        boolean semaphore = caps.GL_EXT_semaphore && (win ? caps.GL_EXT_semaphore_win32 : caps.GL_EXT_semaphore_fd);
        if (!memory || !semaphore || caps.glGetInternalformativ == 0) {
            throw new GpuCompatibilityException(null, HOST, "GL 共享接口", kind, "内存 " + memory + "，信号量 " + semaphore);
        }
        int count = glGetInteger(GL_NUM_DEVICE_UUIDS_EXT);
        if (count != 1) throw new GpuCompatibilityException(null, HOST, "GL 上下文设备数", 1, count);
        try (var stack = MemoryStack.stackPush()) {
            var bytes = stack.malloc(GL_UUID_SIZE_EXT).order(ByteOrder.BIG_ENDIAN);
            glGetUnsignedBytei_vEXT(GL_DEVICE_UUID_EXT, 0, bytes);
            id = new DeviceId(new UUID(bytes.getLong(0), bytes.getLong(8)));
            glGetUnsignedBytevEXT(GL_DRIVER_UUID_EXT, bytes);
            var driver = new UUID(bytes.getLong(0), bytes.getLong(8));
            int size = glGetInternalformati(GL_TEXTURE_2D, GL_RGBA8, GL_NUM_TILING_TYPES_EXT);
            var tilings = EnumSet.noneOf(Tiling.class);
            if (size > 0) {
                var values = stack.mallocInt(size);
                glGetInternalformativ(GL_TEXTURE_2D, GL_RGBA8, GL_TILING_TYPES_EXT, values);
                for (int i = 0; i < size; i++) {
                    if (values.get(i) == GL_OPTIMAL_TILING_EXT) tilings.add(Tiling.OPTIMAL);
                    if (values.get(i) == GL_LINEAR_TILING_EXT) tilings.add(Tiling.LINEAR);
                }
            }
            check("设备查询");
            return new DisplayTarget(id, driver, new ShareContract(kind, tilings, memory, semaphore));
        }
    }

    public ImportedSlot importSlot(SharedSlot slot) {
        var image = slot.image();
        var extent = image.extent();
        int old = glGetInteger(GL_TEXTURE_BINDING_2D);
        int memory = glCreateMemoryObjectsEXT(), texture = 0, ready = 0, released = 0;
        try {
            glMemoryObjectParameteriEXT(memory, GL_DEDICATED_MEMORY_OBJECT_EXT, GL_TRUE);
            check("专用内存对象");
            var handle = image.memory();
            if (handle.kind() == HandleKind.OPAQUE_WIN32) {
                EXTMemoryObjectWin32.glImportMemoryWin32HandleEXT(memory, image.bytes(),
                        EXTMemoryObjectWin32.GL_HANDLE_TYPE_OPAQUE_WIN32_EXT, handle.value());
            } else {
                EXTMemoryObjectFD.glImportMemoryFdEXT(memory, image.bytes(),
                        EXTMemoryObjectFD.GL_HANDLE_TYPE_OPAQUE_FD_EXT, Math.toIntExact(handle.value()));
            }
            check("图像内存导入");
            handle.onImportSuccess();
            texture = glGenTextures();
            glBindTexture(GL_TEXTURE_2D, texture);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_TILING_EXT,
                    image.tiling() == Tiling.OPTIMAL ? GL_OPTIMAL_TILING_EXT : GL_LINEAR_TILING_EXT);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
            glTexStorageMem2DEXT(GL_TEXTURE_2D, 1, GL_RGBA8, extent.width(), extent.height(), memory, 0);
            check("共享纹理");
            ready = semaphore(slot.ready());
            released = semaphore(slot.released());
            return new ImportedSlot(texture, memory, ready, released, extent);
        } catch (Throwable error) {
            destroy(new ImportedSlot(texture, memory, ready, released, extent));
            if (error instanceof GpuCompatibilityException incompatible) throw incompatible;
            throw new GpuCompatibilityException(id, IMPORT, "共享图槽 " + slot.index(), extent, error);
        } finally {
            glBindTexture(GL_TEXTURE_2D, old);
        }
    }

    private int semaphore(ExternalHandle handle) {
        int semaphore = EXTSemaphore.glGenSemaphoresEXT();
        try {
            check("创建信号量");
            if (handle.kind() == HandleKind.OPAQUE_WIN32) {
                EXTSemaphoreWin32.glImportSemaphoreWin32HandleEXT(semaphore,
                        EXTSemaphoreWin32.GL_HANDLE_TYPE_OPAQUE_WIN32_EXT, handle.value());
            } else {
                EXTSemaphoreFD.glImportSemaphoreFdEXT(semaphore, EXTSemaphoreFD.GL_HANDLE_TYPE_OPAQUE_FD_EXT,
                        Math.toIntExact(handle.value()));
            }
            check("信号量导入");
            handle.onImportSuccess();
            return semaphore;
        } catch (Throwable error) {
            EXTSemaphore.glDeleteSemaphoresEXT(semaphore);
            throw error;
        }
    }

    private void check(String operation) {
        int error = glGetError();
        if (error != GL_NO_ERROR) throw new GpuCompatibilityException(id, IMPORT, operation, "GL_NO_ERROR", Integer.toHexString(error));
    }

    public void destroy(ImportedSlot slot) {
        if (slot.ready != 0) EXTSemaphore.glDeleteSemaphoresEXT(slot.ready);
        if (slot.released != 0) EXTSemaphore.glDeleteSemaphoresEXT(slot.released);
        if (slot.texture != 0) glDeleteTextures(slot.texture);
        if (slot.memory != 0) glDeleteMemoryObjectsEXT(slot.memory);
    }
}
