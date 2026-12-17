package cn.jehorstudio.minetale.kernel.engine.vulkan;

import java.util.*;

import static cn.jehorstudio.minetale.kernel.engine.vulkan.GpuMemory.*;
import static cn.jehorstudio.minetale.kernel.engine.vulkan.PipelineLibrary.*;
import static org.lwjgl.vulkan.VK13.*;

/** 每条命令填写一份资源绑定，描述符和屏障共享同一访问范围 */
public final class Bindings {
    public enum Access { READ, WRITE, READ_WRITE }
    record Entry(Binding binding, BufferSlice buffer, ImageView image, Sampler sampler, Access access) {
        int layout() {
            return sampler == null ? VK_IMAGE_LAYOUT_GENERAL : VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
        }
    }

    private final PipelineLayout layout;
    private final ArrayList<Entry> items;
    private List<Entry> resolved;

    public Bindings(PipelineLayout layout) {
        this.layout = layout;
        items = new ArrayList<>(Collections.nCopies(layout.bindings.size(), null));
    }

    public void uniform(BindingKey key, BufferSlice data) {
        add(key, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, Objects.requireNonNull(data), null, null, Access.READ);
    }
    public void storage(BindingKey key, BufferSlice data, Access access) {
        add(key, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, Objects.requireNonNull(data), null, null, access);
    }
    public void sampled(BindingKey key, ImageView view, Sampler sampler) {
        add(key, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, null, Objects.requireNonNull(view),
                Objects.requireNonNull(sampler), Access.READ);
    }
    public void image(BindingKey key, ImageView view, Access access) {
        add(key, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, null, Objects.requireNonNull(view), null, access);
    }

    public void acceleration(BindingKey key, AccelerationStructure structure) {
        add(key, org.lwjgl.vulkan.KHRAccelerationStructure.VK_DESCRIPTOR_TYPE_ACCELERATION_STRUCTURE_KHR,
                structure.storage.slice(), null, null, Access.READ);
    }

    public boolean has(BindingKey key) {
        for (var slot : layout.bindings) if (slot.key().equals(key)) return true;
        return false;
    }

    private void add(BindingKey key, int type, BufferSlice data, ImageView image, Sampler sampler, Access access) {
        if (resolved != null) throw new IllegalStateException("绑定已封闭");
        int index = 0;
        while (index < layout.bindings.size() && !layout.bindings.get(index).key().equals(key)) ++index;
        if (index == layout.bindings.size() || items.get(index) != null) throw new IllegalArgumentException("重复或无效的绑定 " + key);
        var spec = layout.bindings.get(index);
        if (!spec.key().equals(key) || spec.type() != type || (spec.imageFormat() != 0 && image.format() != spec.imageFormat())) {
            throw new IllegalArgumentException("描述符与布局不符 " + spec + " 实际 " + key);
        }
        items.set(index, new Entry(spec, data, image, sampler, Objects.requireNonNull(access)));
    }

    List<Entry> entries() {
        if (resolved == null) {
            int missing = items.indexOf(null);
            if (missing >= 0) throw new IllegalStateException("缺少描述符 " + layout.bindings.get(missing));
            resolved = Collections.unmodifiableList(items);
        }
        return resolved;
    }
}
