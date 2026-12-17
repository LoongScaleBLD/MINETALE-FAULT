package cn.jehorstudio.minetale.engine;

import cn.jehorstudio.minetale.kernel.engine.render.capability.RenderDisplayAccess;
import cn.jehorstudio.minetale.kernel.engine.render.display.*;
import cn.jehorstudio.minetale.opengl.ImageImporter;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import org.lwjgl.opengl.EXTSemaphore;

import java.util.ArrayList;
import java.util.List;

import static cn.jehorstudio.minetale.kernel.engine.render.display.DisplaySession.*;
import static org.lwjgl.opengl.GL30C.*;

/** Minecraft 拥有窗口和 GL 上下文，DT 的工作线程只接收归还通知。 */
public final class NeoForgeDisplay implements RenderDisplayAccess {
    private static final int[] EMPTY = {};
    private static final int[] LAYOUT = {EXTSemaphore.GL_LAYOUT_GENERAL_EXT};
    private final int[] texture = new int[1];
    private final ImageImporter importer = new ImageImporter();
    private final List<ImageImporter.ImportedSlot> slots = new ArrayList<>();
    private DisplaySession session;
    private FrameId current;
    private long generation;
    private int readFbo;

    @Override
    public DisplayTarget target() {
        RenderSystem.assertOnRenderThread();
        return importer.target();
    }

    @Override
    public void importGeneration(OutputGeneration next) {
        if (generation != 0) throw new IllegalStateException("前一代共享图尚未拆除");
        try {
            for (var slot : next.slots()) slots.add(importer.importSlot(slot));
            generation = next.generation();
        } catch (Throwable error) {
            slots.forEach(importer::destroy);
            slots.clear();
            throw error;
        }
    }

    @Override
    public void show(DisplaySession session) { this.session = session; }

    public void onRender(RenderGuiEvent.Post event) {
        if (session == null) return;
        event.getGuiGraphics().flush();
        var mc = Minecraft.getInstance();
        var window = mc.getWindow();
        present(new Extent(window.getWidth(), window.getHeight()), mc.getMainRenderTarget().frameBufferId);
    }

    void present(Extent window, int framebuffer) {
        var active = session;
        if (active == null) return;
        try {
            active.checkFailure();
            active.pollGeneration().ifPresent(next -> {
                try {
                    importGeneration(next);
                    active.acknowledgeImport(next.generation(), ImportResult.SUCCESS);
                } catch (Throwable error) {
                    active.acknowledgeImport(next.generation(), new ImportResult(error));
                    active.acknowledgeDetach(next.generation());
                    throw error;
                }
            });
            active.pollRetiringGeneration().ifPresent(this::detach);
            drainFrames();
            if (current != null && !window.empty()) blit(current, window, framebuffer);
            active.requestFrame();
        } catch (Throwable error) {
            active.fail(error);
            hide(active);
            throw error;
        }
    }

    private void drainFrames() {
        // 跳过的帧也必须各自执行一次 wait 和 signal，最后一帧留给重复展示
        for (var frame = session.pollFrame(); frame.isPresent(); frame = session.pollFrame()) acquire(frame.get());
    }

    private void acquire(SharedFrame frame) {
        if (frame.id().generation() != generation) throw new IllegalStateException("共享图代次不匹配");
        if (current != null) release(current);
        var slot = slots.get(frame.id().outputIndex());
        texture[0] = slot.texture();
        EXTSemaphore.glWaitSemaphoreEXT(slot.ready(), EMPTY, texture, LAYOUT);
        current = frame.id();
    }

    private void blit(FrameId id, Extent window, int framebuffer) {
        var slot = slots.get(id.outputIndex());
        int oldRead = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        int oldDraw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        if (readFbo == 0) readFbo = glGenFramebuffers();
        try {
            glBindFramebuffer(GL_READ_FRAMEBUFFER, readFbo);
            glFramebufferTexture2D(GL_READ_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, slot.texture(), 0);
            glReadBuffer(GL_COLOR_ATTACHMENT0);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, framebuffer);
            glBlitFramebuffer(0, 0, slot.extent().width(), slot.extent().height(), 0, 0, window.width(), window.height(),
                    GL_COLOR_BUFFER_BIT, GL_LINEAR);
        } finally {
            glBindFramebuffer(GL_READ_FRAMEBUFFER, oldRead);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, oldDraw);
        }
    }

    private void release(FrameId id) {
        var slot = slots.get(id.outputIndex());
        texture[0] = slot.texture();
        EXTSemaphore.glSignalSemaphoreEXT(slot.released(), EMPTY, texture, LAYOUT);
        glFlush();
        session.release(id);
        current = null;
    }

    private void detach(long id) {
        if (id == generation) {
            drainFrames();
            if (current != null) release(current);
            // 代次拆除前等待已归还的最后一次 GL 读取
            glFinish();
            if (readFbo != 0) glDeleteFramebuffers(readFbo);
            readFbo = 0;
            slots.forEach(importer::destroy);
            slots.clear();
            generation = 0;
        }
        session.acknowledgeDetach(id);
    }

    @Override
    public void hide(DisplaySession active) {
        if (session != null && session != active) throw new IllegalStateException("展示会话不匹配");
        session = active;
        active.requestStop();
        try {
            active.awaitEndPublication();
            active.pollGeneration().ifPresent(OutputGeneration::close);
            active.pollRetiringGeneration().ifPresent(this::detach);
            if (generation != 0) detach(generation);
        } finally {
            session = null;
        }
    }
}
