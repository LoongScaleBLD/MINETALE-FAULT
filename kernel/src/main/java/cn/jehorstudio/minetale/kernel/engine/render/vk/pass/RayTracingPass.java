package cn.jehorstudio.minetale.kernel.engine.render.vk.pass;

import cn.jehorstudio.minetale.kernel.engine.render.vk.PlanContext;
import cn.jehorstudio.minetale.kernel.engine.render.vk.ScenePacker.PackedScene;
import cn.jehorstudio.minetale.kernel.engine.vulkan.*;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static cn.jehorstudio.minetale.kernel.engine.render.vk.PlanContext.step;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.Bindings.Access.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.FramePlan.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.GpuMemory.*;
import static org.lwjgl.vulkan.KHRAccelerationStructure.*;
import static org.lwjgl.vulkan.VK13.*;

/** 一个渲染会话共享单位 BLAS 和原位更新的 TLAS。只在成功提交后推进构建版本 */
public final class RayTracingPass implements AutoCloseable {
    private static final int INPUT = VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_BUILD_INPUT_READ_ONLY_BIT_KHR
            | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT;
    private final VulkanDevice device;
    private final GpuMemory memory;
    private AccelerationStructure blas, tlas;
    private boolean built;
    private Buffer unit, instances, scratch;
    private int submittedCount = -1;

    public RayTracingPass(VulkanDevice device) {
        this.device = device;
        memory = device.memory();
    }

    private static ByteBuffer unit() {
        var data = ByteBuffer.allocate(24).order(ByteOrder.nativeOrder());
        for (int i = 0; i < 6; ++i) data.putFloat(i < 3 ? -1 : 1);
        return data.flip();
    }

    private Buffer ensure(Buffer old, long bytes, int usage) {
        if (old != null && old.desc.bytes() >= bytes) return old;
        var next = memory.allocate(new BufferDesc(bytes, usage));
        if (old != null) memory.retire(old);
        return next;
    }

    public void build(PlanContext p) {
        if (submittedCount >= 0 && !p.frame.delta().spatial()) return;
        int count = p.frame.scene().actors().instances();
        if (count > device.caps().maxInstances() || count * 64L > device.caps().maxStorageRange()) {
            throw new IllegalArgumentException("TLAS 实例超出设备限制 " + count);
        }
        if (blas == null) blas = new AccelerationStructure(device, VK_GEOMETRY_TYPE_AABBS_KHR, 1);
        if (tlas == null || count > tlas.capacity()) {
            var next = new AccelerationStructure(device, VK_GEOMETRY_TYPE_INSTANCES_KHR, Math.max(1, count), blas);
            if (tlas != null) tlas.retire(memory);
            tlas = next;
            // 若提交被取消，下次必须在新缓冲区上重新 BUILD。
            submittedCount = -1;
        }
        long size = Math.max(blas.scratchCapacity(), tlas.scratchCapacity());
        scratch = ensure(scratch, size,
                VK_BUFFER_USAGE_STORAGE_BUFFER_BIT | VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT);
        if (!built) {
            var data = unit();
            unit = ensure(unit, data.remaining(), INPUT | VK_BUFFER_USAGE_TRANSFER_DST_BIT);
            p.plan.upload("RT.unit", p.slot.transfers.stage(data, 16), unit.slice());
            p.plan.build("RT.BLAS", blas, unit, scratch, blas.capacity(), false);
        }
        instances = ensure(instances, Math.max(1, count) * 64L, INPUT | VK_BUFFER_USAGE_STORAGE_BUFFER_BIT);
        if (count != 0) {
            long address = blas.address();
            var call = p.kernel("geometry/instances.comp", new PushData((int) address, (int) (address >>> 32)));
            call.bindings().storage(step(25), instances.slice(), WRITE);
            int groups = Math.ceilDiv(count, 128), x = Math.min(groups, 65535);
            p.plan.compute("RT.instances", call, new Groups(x, Math.ceilDiv(groups, x), 1));
        }
        boolean update = count == submittedCount;
        p.plan.build(update ? "RT.update" : "RT.build", tlas, instances, scratch, count, update);
    }

    public void commit(PackedScene scene) { submittedCount = scene.actors().instances(); built = true; }

    public AccelerationStructure tlas() { return tlas; }

    @Override
    public void close() {
        if (tlas != null) tlas.retire(memory);
        if (blas != null) blas.retire(memory);
        if (unit != null) memory.retire(unit);
        if (instances != null) memory.retire(instances);
        if (scratch != null) memory.retire(scratch);
    }
}
