![Iris：一款兼容 OptiFine 光影包的开源光影模组](docs/banner.png)

# Iris

## 链接

* **访问[我们的官网](https://irisshaders.dev)下载，欣赏精美截图！**
* * **访问 [Modrinth](https://modrinth.com/shaders) 寻找光影包！**
* 访问[我们的 Discord 服务器](https://discord.gg/jQJnav2jPu)聊天、获取支持！这里也是实时掌握开发动态的好去处。
* 访问[开发者文档](https://github.com/IrisShaders/Iris/tree/trunk/docs/development)，了解如何开发、构建并为 Iris 贡献代码！

## 常见问题

- 在[常见问题页面](docs/faq.md)查找常见问题的答案。
- Iris 支持几乎所有光影包，但[这里](docs/unsupportedshaders.md)列出了不受支持的光影包。
- [这里](docs/usage/limitations.md)列出了 Iris 中无法修复的限制。

## 为什么要做 Iris？

我创建 Iris，是为了填补我在 Minecraft 个性化与画质增强社区中看到的一片空白——缺少一款开源光影模组，能让我在现代版本的游戏中加载喜爱的光影包，同时兼顾性能与整合包的兼容性。OptiFine 是当前加载光影包的主流模组，但其许可条款限制重重，让任何折腾改进都无从下手，而且它与我喜欢的诸多模组存在兼容性问题，这一点也颇受诟病。它还与 Sodium 互不兼容——后者是目前遥遥领先、最出色的渲染优化模组。ShadersMod 从未更新到 1.12 之后的版本，也支持不了如今众多流行的光影包。于是我创建了 Iris，试图解决这些问题，也一并处理光影包领域许多由来已久的痛点。

我开发 Iris，首先是出于自身需求——我想要一款注重性能、兼容性好、又便于折腾的模组。Iris 搭配 Sodium 在我的机器上性能出色，终于让我能真正开着光影玩游戏，而不是偶尔打开截几张美图，等掉帧烦了就关掉。当然，结果表明，从中受益的远不止我一人，所以我决定将它作为开源模组公开发布。

Canvas 是另一款已经颇具人气的光影模组。然而对我来说，它最大的短板在于：不支持我想用的那些现成的热门 OptiFine 光影包。这是因为，为了达成与模组更深度融合等目标，它采用了一种与现有格式不兼容的全新光影包格式。尽管 Canvas 如今也有 Lumi Lights 等优秀光影，我仍希望保留使用为 OptiFine 设计的现有光影包的选择。光影包就是无法互换，就好比你不能把一幅《最后的晚餐》递给想要《蒙娜丽莎》的人。两者都是绝佳的艺术品，但你绝不能拿一幅去顶替另一幅。话虽如此，如果你喜欢 Canvas 的那些光影包，那也很好！Canvas 和 Iris 都是享受 Minecraft 光影的绝佳方式。

## 目标

以下是 Iris 的目标。Iris 尚未完全实现所有这些目标，不过我们正在稳步接近。

* **性能。** 与 Sodium 等优化模组搭配使用时，Iris 应能充分发挥显卡实力。
* **正确性。** Iris 应在实现上尽量做到无瑕疵。
* **模组兼容性。** Iris 应尽最大努力兼容各类模组环境。
* **向后兼容。** 所有现有的 ShadersMod / OptiFine 光影包都应在 Iris 上直接可用，无需任何修改。
* **面向光影包开发者的特性。** 待 Iris 完整支持着色管线的既有特性且基本无 bug 之后，我希望通过新增特性，拓展 Minecraft 光影包的可能性边界。无限颜色缓冲、直接访问体素数据、炫酷的调试 HUD 等，都是我未来想加入的特性示例。
* **结构清晰的代码库。** 我希望处理 Iris 代码的整体体验是愉快的。


## 关于本分支

本分支跟踪上游 [IrisShaders/Iris](https://github.com/IrisShaders/Iris) 的 `26.3-new` 分支。OpenGL / Vulkan 双后端框架——`GraphicsBackend`、`GlRenderBackend`、`VulkanRenderBackend` 以及 Vulkan 相关 mixin——均来自上游，本分支并未重新实现。

这里的目标是：在 26.1 及更高版本上，让 Iris 根据 Minecraft 选择的渲染器，使用 OpenGL 或 Vulkan 进行渲染，同时保持与现有 Iris / OptiFine 光影包和材质包的兼容。

本分支所做的改动：

* **更可靠的后端检测。** `GraphicsBackend.initialize()` 现在通过 `FrontendDeviceAccessor.iris$getBackend()` 读取真实的 RenderPearl 后端对象，并检查 `VulkanDevice` / `GlDevice`，而不再解析设备名字符串。字符串解析仅作为兜底。这样可避免在 26.1 与后续版本之间设备名发生变化时误判渲染器。详见提交 `ded6773`。
* **兼容版本号的解析。** `GraphicsBackend.fromName()` 现在接受带版本号的名称，如 `Vulkan 1.3`、`OpenGL 4.6` 和 `GLES`，并新增 `getActive()` / `isInitialized()` 访问器以及后端初始化日志。详见提交 `04bda37`。
* **可选的帧率限制同步开关（默认关闭）。** 原版 `FramerateLimitTracker` 会根据菜单、AFK、窗口失焦等状态自行压低帧率上限（60 / 30 / 10 FPS）。新增的 `MixinFramerateLimitSync` 可在开启时让 `getFramerateLimit()` 始终返回玩家在视频设置中选定的值，不再受这些自动节流影响。这是一个**默认关闭**的可选功能，用于应对某些第三方工具（如 NVIDIA App）施加的全局帧率限制；关闭时完全保留 Minecraft 原生的降帧调度，两种图形后端均适用。

  要开启该功能，在 `iris.properties`（通常位于 `config/iris.properties`）中加入：

  ```properties
  syncFramerateLimit=true
  ```

  删除该行或设为 `false` 即恢复默认行为。注意：Iris 本身不会限制帧率到 60；如果发现帧率被卡在 60，请先检查显卡驱动面板或帧率监控软件（如 MSI Afterburner / RTSS、NVIDIA App）中的全局帧率限制。

这些改动已通过对受影响的类针对桩类（stub）编译，以及完整的 `:fabric:jar` Gradle 构建进行验证。最终的游戏内表现仍建议在目标版本中实测确认。


## 目前的开发进展如何？

Iris 已针对最新版 Minecraft 发布公开版本，可配合 Sodium 官方版本使用。Iris 在大多数光影包上都可正常使用，而且大多数光影包在设计时也已考虑到对 Iris 的支持。

不过，Iris 仍是未竟之作。性能还有提升空间，面向光影开发者的特性也在持续增加。此外，尚有一些 OptiFine 的小特性未实现，使得功能仍不够完整。

## 我能帮上什么忙？

* Iris Discord 服务器正在招募愿意提供支持和担任管理的人！想申请的话，请前往服务器的 #applications 频道。
* 欢迎对开放的 PR 进行代码审查！这有助于在我查看之前解决 PR 中的重要问题。
* 也欢迎通过 PR 贡献代码！如果你正在开发较大 / 重要的特性，最好事先聊聊你的计划，以免白费功夫。

## 致谢

* **TheOnlyThing 和 Vaerian**，感谢他们设计了出色的 logo
* **Mumfrey**，感谢他创造了 Iris 和 Sodium 内部使用的 Mixin 字节码补丁系统
* **Fabric 和 Quilt 项目**，正是它们让 Iris 这类需要对游戏打大量补丁的模组得以存在
* **JellySquid**，感谢他创造了当今 Minecraft 最出色的渲染优化模组 Sodium，并将其开源
* **Iris 所有过去、现在和未来的贡献者**，感谢他们推动项目不断前进
* **Dr. Rubisco**，感谢他维护网站
* **Iris 支持与管理团队**，感谢他们处理用户支持请求，让我得以专注于开发 Iris
* **daxnitro、karyonix 和 sp614x**，感谢他们创造并维护当今的光影模组

## 许可证

本（Iris）仓库中的所有代码完全免费且开源，只要遵守[GNU LGPLv3 许可证](https://github.com/IrisShaders/Iris/blob/master/LICENSE)的条款（相当合理），你即可自由阅读、分发和修改代码。

glsl-transformer 采用 GNU Affero 通用公共许可证第 3 版，这可能会影响你分发 Iris 的方式。

虽然法律上并无要求，但如果你打算自行托管 Iris 编译版本的公开下载，我希望你能先告知我。不过，如果你想把这个模组发布到 MCBBS 之类的站点，完全没问题，无需征求我的意见。
