package cn.jehorstudio.minetale.kernel.dimension.worldgen.lib;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.GZIPInputStream;

/** Java 版结构 NBT 的流式元数据读取器，其他标签跳过 */
final class NBTMetadataReader {
    private NBTMetadataReader() {}

    static BuildingTemplate read(String resource, InputStream source) throws IOException {
        BufferedInputStream buffered = new BufferedInputStream(source);
        buffered.mark(2);
        boolean gzip = buffered.read() == 0x1f && buffered.read() == 0x8b;
        buffered.reset();
        try (DataInputStream input = new DataInputStream(gzip ? new GZIPInputStream(buffered) : buffered)) {
            if (input.readUnsignedByte() != 10) throw new IOException("NBT 根标签必须是 Compound");
            input.readUTF();
            BuildingTemplate template = null;
            int type;
            while ((type = input.readUnsignedByte()) != 0) {
                String name = input.readUTF();
                if (name.equals("size")) {
                    if (template != null) throw new IOException("重复的 size 字段");
                    if (type != 9 || input.readUnsignedByte() != 3 || input.readInt() != 3) {
                        throw new IOException("size 必须为包含三个 Int 的 List");
                    }
                    template = new BuildingTemplate(resource, input.readInt(), input.readInt(), input.readInt());
                } else {
                    skip(input, type, 0);
                }
            }
            // 读至流末尾，同时触发 GZIP 尾部校验，发现截断和损坏。
            if (input.read() != -1) throw new IOException("NBT 根标签后存在多余数据");
            if (template == null) throw new IOException("缺少 size 字段");
            return template;
        }
    }

    private static void skip(DataInputStream input, int type, int depth) throws IOException {
        if (depth > 512) throw new IOException("NBT 嵌套层数超过 512");
        switch (type) {
            case 1 -> input.skipNBytes(1);
            case 2 -> input.skipNBytes(2);
            case 3, 5 -> input.skipNBytes(4);
            case 4, 6 -> input.skipNBytes(8);
            case 7 -> input.skipNBytes(length(input));
            case 8 -> input.skipNBytes(input.readUnsignedShort());
            case 9 -> {
                int element = input.readUnsignedByte();
                int count = length(input);
                if (element > 12 || (element == 0 && count != 0)) {
                    throw new IOException("非法的 NBT List 元素类型: " + element);
                }
                for (int i = 0; i < count; i++) skip(input, element, depth + 1);
            }
            case 10 -> {
                int child;
                while ((child = input.readUnsignedByte()) != 0) {
                    input.skipNBytes(input.readUnsignedShort());
                    skip(input, child, depth + 1);
                }
            }
            case 11 -> input.skipNBytes((long) length(input) * Integer.BYTES);
            case 12 -> input.skipNBytes((long) length(input) * Long.BYTES);
            default -> throw new IOException("未知的 NBT 标签类型: " + type);
        }
    }

    private static int length(DataInputStream input) throws IOException {
        int length = input.readInt();
        if (length < 0) throw new IOException("NBT 集合长度不能为负数: " + length);
        return length;
    }
}
