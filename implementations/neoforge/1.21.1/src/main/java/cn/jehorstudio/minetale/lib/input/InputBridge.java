package cn.jehorstudio.minetale.lib.input;

import cn.jehorstudio.minetale.kernel.KernelRuntime;
import cn.jehorstudio.minetale.kernel.lib.key.InputKey;
import cn.jehorstudio.minetale.kernel.lib.key.InputStateAccess;
import cn.jehorstudio.minetale.kernel.lib.key.KeyPressEvent;
import cn.jehorstudio.minetale.kernel.lib.key.KeyReleaseEvent;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;

public class InputBridge implements InputStateAccess {
    private final Supplier<KernelRuntime> runtimeSupplier;

    private final EnumMap<InputKey, Boolean> down = new EnumMap<>(InputKey.class);

    public InputBridge(Supplier<KernelRuntime> runtimeSupplier){
        this.runtimeSupplier = runtimeSupplier;

        for (InputKey key: InputKey.values()){
            down.put(key, false);
        }
    }

    public void registerClient(Set<Class<?>> implementedEvents){
        NeoForge.EVENT_BUS.addListener(this::onKeyBoard);
        NeoForge.EVENT_BUS.addListener(this::onMouse);
        NeoForge.EVENT_BUS.addListener(this::onClientTick);

        implementedEvents.add(KeyPressEvent.class);
        implementedEvents.add(KeyReleaseEvent.class);
    }

    private void onKeyBoard(InputEvent.Key event){
        onInput(
                InputConstants.getKey(
                        event.getKey(),
                        event.getScanCode()
                ),
                event.getAction()
        );
    }

    private void onMouse(InputEvent.MouseButton.Post event){
        onInput(
                InputConstants.Type.MOUSE.getOrCreate(
                        event.getButton()
                ),
                event.getAction()
        );
    }

    private void onInput(InputConstants.Key input, int action){
        if (action!= GLFW.GLFW_PRESS
        &&action!=GLFW.GLFW_RELEASE){
            return;
        }

        if (!inputAvailable()){
            releaseAll();
            return;
        }

        for (InputKey key: InputKey.values()){
            if (!mapping(key).isActiveAndMatches(input)){
                continue;
            }

            setPressed(key, action==GLFW.GLFW_PRESS);
        }
    }

    private void setPressed(InputKey key, boolean pressed){
        if (isPressed(key)==pressed) return;

        down.put(key, pressed);

        KernelRuntime runtime=runtimeSupplier.get();
        if (runtime==null) return;

        runtime.post(pressed
                ? new KeyPressEvent(key)
                : new KeyReleaseEvent(key)
        );
    }

    private final EnumMap<InputKey, KeyMapping> customMappings=
            new EnumMap<>(InputKey.class);

    private void registerMapping(
            RegisterKeyMappingsEvent event,
            InputKey key,
            int defaultKey
    ){
        var mapping = new KeyMapping(
                "key.minetale."+key.name().toLowerCase(Locale.ROOT),
                InputConstants.Type.KEYSYM,
                defaultKey,
                "key.category.minetale"
        );

        customMappings.put(key,mapping);
        event.register(mapping);
    }

    public void registerMappings(RegisterKeyMappingsEvent event){
        registerMapping(event, InputKey.FORWARD, GLFW.GLFW_KEY_W);
        registerMapping(event, InputKey.BACK, GLFW.GLFW_KEY_S);
        registerMapping(event, InputKey.LEFT, GLFW.GLFW_KEY_A);
        registerMapping(event, InputKey.RIGHT, GLFW.GLFW_KEY_D);
        registerMapping(event, InputKey.UP, GLFW.GLFW_KEY_SPACE);
        registerMapping(event, InputKey.DOWN, GLFW.GLFW_KEY_LEFT_SHIFT);
    }

    @Override
    public boolean isPressed(InputKey key){
        return down.getOrDefault(key,false);
    }

    private KeyMapping mapping(InputKey key){
        var options = Minecraft.getInstance().options;

        return switch (key){
            case CANCEL -> new KeyMapping(
                    "key.minetale.cancel",
                    InputConstants.Type.KEYSYM,
                    GLFW.GLFW_KEY_ESCAPE,
                    "key.categories.gameplay"
            );
            case USE -> options.keyUse;
            case FORWARD, BACK, LEFT, RIGHT, UP, DOWN ->
                    customMappings.get(key);

            case BATTLE_TEST -> options.keySmoothCamera;
            // 按键映射
        };
    }

    private boolean inputAvailable(){
        Minecraft mc = Minecraft.getInstance();

        return mc.isWindowActive() && mc.screen == null;
    }

    private void releaseAll(){
        for (InputKey key: InputKey.values()){
            setPressed(key,false);
        }
    }

    private void onClientTick(ClientTickEvent.Pre event){
        if (!inputAvailable()){
            releaseAll();
        }
    }

    public void reset(){
        releaseAll();
        down.replaceAll((key, value)-> false);
    }
}
