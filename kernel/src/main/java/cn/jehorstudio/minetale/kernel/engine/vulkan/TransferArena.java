package cn.jehorstudio.minetale.kernel.engine.vulkan;

import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

import static cn.jehorstudio.minetale.kernel.engine.vulkan.GpuMemory.*;
import static org.lwjgl.vulkan.VK13.*;

/** 帧槽私有的映射区, 在该槽完成后从头复用 */
public final class TransferArena implements AutoCloseable {
    public record UploadSlice(BufferSlice slice) {}
    public record ReadbackSlice(BufferSlice slice) {}

    private final GpuMemory memory;
    private final List<Buffer> uploads = new ArrayList<>();
    private final List<Buffer> readbacks = new ArrayList<>();
    private int uploadIndex, readIndex;
    private long uploadEnd, readEnd;

    TransferArena(GpuMemory memory) { this.memory = memory; }

    public UploadSlice stage(ByteBuffer source, long alignment) {
        var slice = take(source.remaining(), alignment, true);
        var dst = MemoryUtil.memByteBuffer(slice.buffer().mapped + slice.offset(), source.remaining());
        dst.put(0, source, source.position(), source.remaining());
        return new UploadSlice(slice);
    }

    public ReadbackSlice reserve(long bytes, long alignment) {
        return new ReadbackSlice(take(bytes, alignment, false));
    }

    private BufferSlice take(long bytes, long alignment, boolean upload) {
        var pages = upload ? uploads : readbacks;
        int index = upload ? uploadIndex : readIndex;
        long end = upload ? uploadEnd : readEnd;
        long offset = Math.ceilDiv(end, alignment) * alignment;
        if (bytes <= 0 || bytes > Integer.MAX_VALUE) throw new IllegalArgumentException("传输尺寸 " + bytes);
        while (index < pages.size() && offset + bytes > pages.get(index).desc.bytes()) {
            index++;
            offset = 0;
        }
        if (index == pages.size()) {
            long size = Math.max(1L << 20, Math.ceilDiv(bytes, 65536) * 65536);
            pages.add(memory.allocate(new BufferDesc(size,
                    upload ? VK_BUFFER_USAGE_TRANSFER_SRC_BIT : VK_BUFFER_USAGE_TRANSFER_DST_BIT,
                    upload ? Mapping.UPLOAD : Mapping.READBACK)));
        }
        if (upload) {
            uploadIndex = index;
            uploadEnd = offset + bytes;
        } else {
            readIndex = index;
            readEnd = offset + bytes;
        }
        return pages.get(index).slice(offset, bytes);
    }

    public void flushUploads() {
        if (uploadEnd == 0) return;
        for (int i = 0; i < uploadIndex; ++i) memory.flush(uploads.get(i).slice());
        memory.flush(uploads.get(uploadIndex).slice(0, uploadEnd));
    }

    public ByteBuffer readCompleted(ReadbackSlice slice, long completed) {
        var data = slice.slice;
        if (data.buffer().lastUse > completed || data.buffer().lastUse == 0) throw new IllegalStateException("回读尚未完成");
        memory.invalidate(data);
        return MemoryUtil.memByteBuffer(data.buffer().mapped + data.offset(), (int) data.bytes()).order(ByteOrder.nativeOrder());
    }

    public void reset() {
        uploadIndex = readIndex = 0;
        uploadEnd = readEnd = 0;
    }

    @Override
    public void close() {
        uploads.forEach(memory::retire);
        readbacks.forEach(memory::retire);
    }
}
