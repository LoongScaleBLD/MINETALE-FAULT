package cn.jehorstudio.minetale.engine;

import cn.jehorstudio.minetale.kernel.engine.render.capability.RenderContextAccess;
import net.minecraft.client.Minecraft;

public class RenderContextImplementation implements RenderContextAccess {

    /**
     * 获取当前游戏的窗口大小
     *
     */
    @Override
    public int width_window() {
        return Minecraft.getInstance().getWindow().getWidth();
    }

    @Override
    public int height_window() {
        return Minecraft.getInstance().getWindow().getHeight();
    }
}
