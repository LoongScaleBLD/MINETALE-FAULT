package cn.jehorstudio.minetale.kernel.engine.render.display;

import org.lwjgl.system.JNI;
import org.lwjgl.system.linux.UNISTD;
import org.lwjgl.system.windows.Kernel32;

import static cn.jehorstudio.minetale.kernel.engine.render.display.DisplayTarget.HandleKind;

/** 各个导出句柄单独移交。FD 导入成功后宿主 API接管，Win32 NT 句柄由应用关闭。 */
public final class ExternalHandle implements AutoCloseable {
    private final HandleKind kind;
    private final long value;
    private boolean owned = true;

    public ExternalHandle(HandleKind kind, long value) {
        this.kind = kind;
        this.value = value;
    }

    public HandleKind kind() { return kind; }

    public synchronized long value() {
        if (!owned) throw new IllegalStateException("句柄已移交");
        return value;
    }

    public synchronized void onImportSuccess() {
        if (!owned) throw new IllegalStateException("重复导入");
        if (kind == HandleKind.OPAQUE_FD) owned = false;
        else close();
    }

    @Override
    public synchronized void close() {
        if (!owned) return;
        owned = false;
        if (kind == HandleKind.OPAQUE_FD) {
            UNISTD.close(Math.toIntExact(value));
        } else {
            long close = Kernel32.getLibrary().getFunctionAddress("CloseHandle");
            if (JNI.callPI(value, close) == 0) throw new IllegalStateException("关闭 NT 句柄失败");
        }
    }
}
