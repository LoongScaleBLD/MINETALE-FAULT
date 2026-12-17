# MINETALE FAULT 借物表

本文件记录项目使用的第三方代码与素材，保留其来源、署名、许可及修改说明。总许可原则见[总许可声明](LICENSE.md)，自有资产的明确许可例外见[资产声明](ASSET_NOTICES.md)。

## 程序依赖

### GeckoLib 5 动画

Kernel 的动画加载、MoLang 数学解析、骨骼变换和缓动代码移植自 [GeckoLib 5.3-alpha-3](https://github.com/bernie-g/geckolib/tree/91fe873495815f8f723dcd1f1bee2ccf9fb929f0/common/src/main/java/software/bernie/geckolib)，已适配 DT 的秒制时钟、坐标系和 Box 模型，替换了平台相关依赖。

- GeckoLib，Copyright (c) 2024 GeckoLib，[MIT 许可证](LICENSES/GeckoLib-MIT.txt)。
- 数学解析器原始设计来自 [McLib](https://github.com/fadookie/particleman/tree/be1ce93c3cbd0f894742e3f41c0c6b23880be046/mclib)，作者 McHorse、Eliot Lash、Hiroku，[MIT 许可证](LICENSES/McLib-MIT.txt)。
- 阶梯缓动 step，Copyright (c) 2015 Boris Chumichev，[MIT 许可证](LICENSES/GeckoLib-step-MIT.txt)。

### LWJGL 与 Vulkan Memory Allocator

Kernel 内嵌 [LWJGL Vulkan 3.4.1](https://github.com/LWJGL/lwjgl3/tree/3.4.1/modules/lwjgl/vulkan) 的 Java 绑定、[LWJGL VMA 3.3.3](https://github.com/LWJGL/lwjgl3/tree/3.3.3/modules/lwjgl/vma) 的 Java 绑定和 Windows x64、Linux x64 与 Linux arm64 原生库。LWJGL 核心由宿主提供。构建期使用 shaderc 和 SPIRV-Cross 编译并检查着色器接口。

LWJGL 的署名与许可见 [BSD 3-Clause](LICENSES/LWJGL-BSD-3-Clause.txt)。原生库内的 [Vulkan Memory Allocator](https://github.com/LWJGL/lwjgl3/blob/3.3.3/modules/lwjgl/vma/src/main/c/vk_mem_alloc.h) 遵循 [MIT 许可证](LICENSES/VMA-MIT.txt)。

### libGDX 与 JNI loader

- **组件及版本**：`com.badlogicgames.gdx:gdx:1.14.2`、`com.badlogicgames.gdx:gdx-jnigen-loader:2.5.2`。
- **来源**：[libGDX 1.14.2](https://github.com/libgdx/libgdx/tree/1.14.2)、[gdx-jnigen](https://github.com/libgdx/gdx-jnigen)。
- **版权**：libGDX 及 gdx-jnigen 的相应贡献者，具体署名见上游源码与制品内声明。
- **许可证**：[Apache License 2.0](LICENSES/Apache-2.0.txt)；制品中第三方代码遵循其附带声明。
- **使用范围**：Kernel 内部纯 Java 逻辑。core 及其传递依赖 JNI loader 通过 `embedded` 配置随 Kernel Shadow JAR 内嵌发布；分发范围包含 Java 类与资源，适用功能限于纯 Java API。
- **修改说明**：构建时使用 Shadow，将 `com/badlogic/gdx/` 重定位到 `cn/jehorstudio/minetale/kernel/internal/thirdparty/gdx/`，并重写 Kernel 中的引用。源码未编辑。

### greenrobot EventBus

- **组件及版本**：EventBus 3.3.1（`org.greenrobot:eventbus-java:3.3.1`）。
- **来源**：[greenrobot/EventBus，V3.3.1](https://github.com/greenrobot/EventBus/tree/V3.3.1)。
- **版权**：Copyright (C) 2012-2021 Markus Junginger, greenrobot (https://greenrobot.org)。
- **许可证**：[Apache License 2.0](LICENSES/Apache-2.0.txt)。
- **使用范围**：Kernel 内部事件订阅与分发，组件随 Kernel JAR 内嵌发布。
- **修改说明**：构建时使用 Shadow，将原 `org/greenrobot/eventbus/` 下的全部类文件重定位到 `cn/jehorstudio/minetale/kernel/internal/thirdparty/eventbus/`，并同步重写 Kernel 中的引用。EventBus 源码未编辑。

该组件及上述改编部分遵循 Apache-2.0

## 数学工具

使用范围：`kernel/src/main/java/cn/jehorstudio/minetale/kernel/dimension/worldgen/math/`

| 上游来源 | 固定版本 | 许可证与完整文本 | 改编范围 |
| --- | --- | --- | --- |
| [stegu/webgl-noise](https://github.com/stegu/webgl-noise/tree/22434e04d7753f7e949e8d724ab3da2864c17a0f) | `22434e04d7753f7e949e8d724ab3da2864c17a0f` | [MIT](LICENSES/webgl-noise-MIT.txt) | Perlin、Periodic Perlin、Simplex、Cellular，以及 Hash/Value 的置换方法 |
| [stegu/psrdnoise](https://github.com/stegu/psrdnoise/tree/419175a270862ce7ae692038fafafb42ec0427e9) | `419175a270862ce7ae692038fafafb42ec0427e9` | [MIT](LICENSES/psrdnoise-MIT.txt) | PSRD2D/3D、解析梯度及基于 PSRD 的分形、域扭曲、Curl、Bitangent |
| [KdotJPG/OpenSimplex2](https://github.com/KdotJPG/OpenSimplex2/tree/4cd120d35bfc27096698de90d1bcbf4f9d359a3b) | `4cd120d35bfc27096698de90d1bcbf4f9d359a3b` | [CC0 1.0](LICENSES/OpenSimplex2-CC0.txt) | conventional GLSL OpenSimplex2 / OpenSimplex2S 3D 及解析梯度 |
| [Auburn/FastNoiseLite](https://github.com/Auburn/FastNoiseLite/tree/785f37a9ad76e283586a379675085f2063ae03f7) | `785f37a9ad76e283586a379675085f2063ae03f7` | [MIT](LICENSES/FastNoiseLite-MIT.txt) | Value Hermite 插值、Value Cubic 插值与幅值修正 |

版权署名：Ashima Arts、Stefan Gustavson、Ian McEwan、Jordan Peck 和 FastNoiseLite Contributors；具体年份及通知原文见上述完整许可证。OpenSimplex2 来源作者为 KdotJPG。

改写说明：将上游算法移植为 Java 数值运算，使用 JOML 向量与可重采样函数接口。工具按用途划分子包，接口使用 Minecraft XYZ 坐标、Y 高度和 XZ 水平面。采用 16 位 Seed 坐标偏移、对应的置换多项式、周期修正及解析导数缩放。Value 系列使用 mod289 格点哈希。

Fiber 使用 Hessian 与对称矩阵特征值的数学方法；参考 Frangi et al. (1998), DOI `10.1007/BFb0056195`，以及 David Eberly 的 [A Robust Eigensolver for 3×3 Symmetric Matrices](https://www.geometrictools.com/Documentation/RobustEigenSymmetric3x3.pdf) §5.1（参考文档许可 CC BY 4.0）；

### Blender Cycles Native 算法

- **来源版本**：Blender 5.2.3 LTS，随安装包附带的 `scripts/addons_core/cycles/source/`；[官方源码](https://projects.blender.org/blender/blender/src/commit/e13b728c6880/intern/cycles)。
- **使用范围**：上述 `math.noise` 包中的 `Native*` 类，对应 14 个 `WG_N_Native_*` 资产。
- **改写说明**：将 Cycles 的 Perlin、分形、Smooth Voronoi、Distance to Edge、Gabor 与哈希计算改写为 Java；保留参数封装。文件级许可证如下，Blender 软件整体许可证与这些源文件的许可证分别记录。

| Cycles 原文件 | 版权所有者 | 许可证 |
| --- | --- | --- |
| `kernel/svm/noisetex.h`、`kernel/svm/fractal_noise.h`、`util/hash.h`、`util/projection.h` | 2011–2022 Blender Foundation | [Apache-2.0](LICENSES/Apache-2.0.txt) |
| `util/math_float3.h` | 2011–2013 Intel Corporation；2011–2022 Blender Foundation | [Apache-2.0](LICENSES/Apache-2.0.txt) |
| `kernel/svm/gabor.h` | 2024 Blender Foundation | [Apache-2.0](LICENSES/Apache-2.0.txt) |
| `kernel/svm/noise.h` | 2009–2010 Sony Pictures Imageworks Inc., et al. All Rights Reserved.; 2011–2022 Blender Foundation | [BSD-3-Clause](LICENSES/Blender-noise-BSD-3-Clause.txt)，原始实现改编自 Open Shading Language |
| `kernel/svm/voronoi.h` | 2011–2022 Blender Foundation；原始算法代码 2013 Inigo Quilez | [Apache-2.0](LICENSES/Apache-2.0.txt) 及所含算法的 [MIT](LICENSES/Blender-voronoi-MIT.txt) |

### LTC 面光源

DT Engine 的 GGX 面光照使用 Eric Heitz、Jonathan Dupuy、Stephen Hill 和 David Neubelt 的边积分近似和两张拟合表。表数据保留上游半精度数值，移除了 DDS 文件头。论文为 *Real-Time Polygonal-Light Shading with Linearly Transformed Cosines*，SIGGRAPH 2016。[作者项目页](https://eheitzresearch.wordpress.com/415-2/) · [上游源码](https://github.com/selfshadow/ltc_code) · [随 Kernel 分发的许可证](kernel/src/main/resources/assets/dt_engine/render/surface_shading/ltc/LICENSE.txt)

### SMAA 抗锯齿

DT Engine 使用 SMAA 1× 的 High 预设计算反射边缘混合权重。两张查找表来自同版本的 AreaTex.h 与 SearchTex.h，以无损 PNG 随 Kernel 分发。边缘检测和邻域混合适配了线性 HDR 与反射接收面深度。[固定版本源码](https://github.com/iryoku/smaa/tree/71c806a838bdd7d517df19192a20f0c61b3ca29d) · [随 Kernel 分发的许可证](kernel/src/main/resources/assets/dt_engine/render/smaa/LICENSE.txt)

## 雪镇建筑

[**Stubbs1 · Stubbs Medieval Building Bundle**](https://www.planetminecraft.com/project/medieval-nordic-house-bundle-free-to-use/)

[雪镇建筑目录](kernel/src/main/resources/assets/building/snowdin/)中以四位数字开头的 75 个 NBT 结构模板来自该建筑包，沿用旧版项目的署名。作者在来源页说明，早期的 Legacy Builds 由 Tom 制作。使用这些建筑时请保留 Stubbs1 的署名及项目链接。
