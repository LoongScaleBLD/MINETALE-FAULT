/**
 * 世界生成的逐点数学工具，按用途选择子包中的类。
 *
 * <p>所有世界坐标均使用 Minecraft 的 X、Y、Z 顺序，Y 为高度，二维工具使用 XZ 平面。 噪声实例在构造时保存配置，调用 sample 采样；通用工具通过 evaluate
 * 计算结果。
 *
 * <p>{@link cn.jehorstudio.minetale.kernel.dimension.worldgen.math.field.ScalarField} 和 {@link
 * cn.jehorstudio.minetale.kernel.dimension.worldgen.math.field.VectorField}
 * 用于把高度、密度或流向函数传给微分、采样与坐标变换工具。 在循环外创建噪声实例，并复用目标向量，可减少采样时的对象分配。
 *
 * <p>向量输出写入显式 dest 并返回该对象。包含向量的结果记录引用调用方的 输出对象，复用目标后旧记录中的向量也随之变化。多个向量输出应使用不同目标。
 */
package cn.jehorstudio.minetale.kernel.dimension.worldgen.math;
