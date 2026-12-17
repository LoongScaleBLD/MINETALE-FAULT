package cn.jehorstudio.minetale.kernel.engine.vulkan;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

import static org.lwjgl.vulkan.EXTDebugUtils.VK_EXT_DEBUG_UTILS_EXTENSION_NAME;
import static org.lwjgl.vulkan.VK13.*;

public final class VulkanInstance implements AutoCloseable {
    private final VkInstance handle;
    private final boolean debug;

    private VulkanInstance(VkInstance handle, boolean debug) {
        this.handle = handle;
        this.debug = debug;
    }

    public static VulkanInstance open() {
        try (var stack = MemoryStack.stackPush()) {
            var count = stack.callocInt(1);
            check(vkEnumerateInstanceExtensionProperties((String) null, count, null), "vkEnumerateInstanceExtensionProperties");
            var extensions = VkExtensionProperties.calloc(count.get(0), stack);
            check(vkEnumerateInstanceExtensionProperties((String) null, count, extensions), "vkEnumerateInstanceExtensionProperties");
            boolean debug = extensions.stream().anyMatch(p -> VK_EXT_DEBUG_UTILS_EXTENSION_NAME.equals(p.extensionNameString()));
            var app = VkApplicationInfo.calloc(stack).sType$Default().apiVersion(VK_API_VERSION_1_3);
            var info = VkInstanceCreateInfo.calloc(stack).sType$Default().pApplicationInfo(app);
            boolean validate = Boolean.getBoolean("dt.validation");
            var names = stack.mallocPointer(2);
            if (debug) names.put(stack.UTF8(VK_EXT_DEBUG_UTILS_EXTENSION_NAME));
            if (validate) {
                names.put(stack.UTF8(EXTValidationFeatures.VK_EXT_VALIDATION_FEATURES_EXTENSION_NAME));
                info.ppEnabledLayerNames(stack.pointers(stack.UTF8("VK_LAYER_KHRONOS_validation")));
                var validation = VkValidationFeaturesEXT.calloc(stack).sType$Default()
                        .pEnabledValidationFeatures(stack.ints(EXTValidationFeatures.VK_VALIDATION_FEATURE_ENABLE_SYNCHRONIZATION_VALIDATION_EXT));
                info.pNext(validation);
            }
            if (names.position() != 0) info.ppEnabledExtensionNames(names.flip());
            var out = stack.mallocPointer(1);
            check(vkCreateInstance(info, null, out), "vkCreateInstance");
            return new VulkanInstance(new VkInstance(out.get(0), info), debug);
        }
    }

    public VkInstance handle() { return handle; }
    boolean debug() { return debug; }

    static void check(int result, String name) {
        if (result != VK_SUCCESS) throw new IllegalStateException(name + " 返回 VkResult " + result);
    }

    @Override
    public void close() {
        vkDestroyInstance(handle, null);
    }
}
