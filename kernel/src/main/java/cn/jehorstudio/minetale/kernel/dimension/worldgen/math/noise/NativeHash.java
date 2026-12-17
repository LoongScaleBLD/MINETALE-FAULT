/* SPDX-FileCopyrightText: 2011-2022 Blender Foundation
 * SPDX-License-Identifier: Apache-2.0
 */
package cn.jehorstudio.minetale.kernel.dimension.worldgen.math.noise;

/** Jenkins 与 PCG 哈希，将整数格点或浮点位模式映射为确定性随机值。整数溢出实现 32 位环绕运算。 */
final class NativeHash {
    private NativeHash() {}

    private static int finish(int a, int b, int c) {
        c ^= b;
        c -= Integer.rotateLeft(b, 14);
        a ^= c;
        a -= Integer.rotateLeft(c, 11);
        b ^= a;
        b -= Integer.rotateLeft(a, 25);
        c ^= b;
        c -= Integer.rotateLeft(b, 16);
        a ^= c;
        a -= Integer.rotateLeft(c, 4);
        b ^= a;
        b -= Integer.rotateLeft(a, 14);
        c ^= b;
        c -= Integer.rotateLeft(b, 24);
        return c;
    }

    static int hash(int x, int y) {
        int s = 0xdeadbeef + 8 + 13;
        return finish(s + x, s + y, s);
    }

    static int hash(int x, int y, int z) {
        int s = 0xdeadbeef + 12 + 13;
        return finish(s + x, s + y, s + z);
    }

    static int hash(int x, int y, int z, int w) {
        int s = 0xdeadbeef + 16 + 13;
        int a = s + x, b = s + y, c = s + z;
        a -= c;
        a ^= Integer.rotateLeft(c, 4);
        c += b;
        b -= a;
        b ^= Integer.rotateLeft(a, 6);
        a += c;
        c -= b;
        c ^= Integer.rotateLeft(b, 8);
        b += a;
        a -= c;
        a ^= Integer.rotateLeft(c, 16);
        c += b;
        b -= a;
        b ^= Integer.rotateLeft(a, 19);
        a += c;
        c -= b;
        c ^= Integer.rotateLeft(b, 4);
        b += a;
        return finish(a + w, b, c);
    }

    private static float unit(int x) {
        return (float) Integer.toUnsignedLong(x) * (1.0f / 4294967295.0f);
    }

    static float hash(float x, float y) {
        return unit(hash(Float.floatToRawIntBits(x), Float.floatToRawIntBits(y)));
    }

    static float hash(float x, float y, float z) {
        return unit(
                hash(
                        Float.floatToRawIntBits(x),
                        Float.floatToRawIntBits(y),
                        Float.floatToRawIntBits(z)));
    }

    static float hash(float x, float y, float z, float w) {
        return unit(
                hash(
                        Float.floatToRawIntBits(x),
                        Float.floatToRawIntBits(y),
                        Float.floatToRawIntBits(z),
                        Float.floatToRawIntBits(w)));
    }

    static float pcg(int x, int y, int axis) {
        x = x * 1664525 + 1013904223;
        y = y * 1664525 + 1013904223;
        x += y * 1664525;
        y += x * 1664525;
        x ^= x >> 16;
        y ^= y >> 16;
        x += y * 1664525;
        y += x * 1664525;
        return (float) ((axis == 0 ? x : y) & 0x7fffffff) * (1.0f / 2147483647.0f);
    }

    static float pcg(int x, int y, int z, int axis) {
        x = x * 1664525 + 1013904223;
        y = y * 1664525 + 1013904223;
        z = z * 1664525 + 1013904223;
        x += y * z;
        y += z * x;
        z += x * y;
        x ^= x >> 16;
        y ^= y >> 16;
        z ^= z >> 16;
        x += y * z;
        y += z * x;
        z += x * y;
        return (float) ((axis == 0 ? x : axis == 1 ? y : z) & 0x7fffffff) * (1.0f / 2147483647.0f);
    }
}
