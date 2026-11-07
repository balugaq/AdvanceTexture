# AdvanceTexture

> 新增两千六百余条 Slimefun 物品模型映射、资源包下发与命令，拦截物品数据包改写显示模型。

AdvanceTexture 是一个基于 [PacketEvents](https://github.com/retrooper/packetevents) 的 Paper 插件。它读取物品 NBT 中由 Slimefun 及各类附属写入的物品 ID，在**服务端发往客户端的数据包里**临时覆写 `CustomModelData` / `item_model` 组件，让物品在客户端显示资源包里的自定义材质；客户端把物品回传时再还原原始值，避免伪造的模型数据落进服务端存档。

**它不是 Slimefun 附属**：不链接 Slimefun API，不注册任何物品、机器或研究。`plugin.yml` 里没有 `depend: [Slimefun]`，Slimefun 只是它识别物品所用的数据来源。因此服务器不装 Slimefun 也能启用本插件（只是没有可映射的 ID）。

## 前置要求

| 项 | 要求 |
| --- | --- |
| 服务端 | Paper 1.20.4 及以上（`api-version: 1.20`） |
| Java | 21 及以上（编译产物为 Java 21 字节码） |
| 资源包 | 需自行准备包含对应模型定义的资源包 |
| 可选插件 | `GuizhanLibPlugin`（自动更新）、`ProtocolLib`、`ProtocolSupport`、`ViaVersion` / `ViaBackwards` / `ViaRewind`、`Geyser-Spigot` |

PacketEvents、matlib、Adventure 已 shade 进产物 jar，**不需要**单独安装 PacketEvents 插件。

## 安装

1. 把 `AdvanceTexture-<version>.jar` 放进 `plugins/`。
2. 首次启动会生成 `plugins/AdvanceTexture/config.yml` 与 `item-models.yml`。
3. 在 `config.yml` 里配置资源包 URL（或用命令手动下发），然后执行 `/advancetexture reload`。
4. 客户端接受资源包后，映射即生效。

## 命令

主命令 `/advancetexture`，别名 `/ast`。

| 命令 | 权限 | 说明 |
| --- | --- | --- |
| `/ast reload` | `advancetexture.command.op` | 重载配置并重建全部服务 |
| `/ast pack add <名称> [玩家]` | `advancetexture.command.pack` | 为玩家加载指定资源包 |
| `/ast pack remove <名称> [玩家]` | 同上 | 卸载指定资源包（1.20.5+ 才支持卸载） |
| `/ast pack removeall [玩家]` | 同上 | 卸载全部资源包 |

对他人操作时还需 `advancetexture.command.pack.other`。所有子命令都带补全。

## 配置

`config.yml` 分四块：

| 配置段 | 默认 | 作用 |
| --- | --- | --- |
| `autoUpdate` | `true` | 版本号以 `Build` 开头时，通过 GuizhanUpdater 从 `m1919810/AdvanceTexture` 的 `master` 分支自动更新 |
| `textureService.enableTexture` | `true` | 是否启用 CustomModelData 映射 |
| `textureService.customIdPaths` | `slimefun: PublicBukkitValues.slimefun:slimefun_item` | 从物品 NBT 提取 ID 的路径，按 `.` 逐级取键（不支持下标） |
| `textureService.itemModelPaths` | `slimefun: item-models.yml` | ID → CustomModelData 数字，或 ID → 模型 ResourceLocation 字符串 |
| `itemModelService.enableModel` | `false` | 1.20.5+ 的 `item_model` 组件覆写；配置中标注「暂未测试」，`itemModelPaths` 默认为空 |
| `resourceService.enableServerResourcePack` | `false` | 进服时自动下发资源包 |
| `resourceService.forceEnablePack` | `false` | 下发时是否强制客户端接受 |
| `resourceService.resourcePackUrl` | 两个示例条目 | 名称 → URL / 本地校验文件 / 是否自动启用；本地文件存在时会算 SHA1 作为校验和 |
| `resourceService.service` | `enable: false`、端口 `8080` | 插件内置的资源包下载服务：每秒限流 20 次、校验 MC 客户端请求头、缓存 30 秒 |

`item-models.yml` 内置约 2604 条 ID → CustomModelData 映射，覆盖 Slimefun 本体及 InfinityExpansion、ExoticGarden、Supreme、Cultivation、Networks、SlimeTinker 等常见附属；值 `0` 表示不分配。`item-model-overrides.yml` 是 1.20.5+ 的模型路径映射素材，默认配置未启用。

## 构建

```bash
./gradlew clean build
```

产物：`build/libs/AdvanceTexture-<version>.jar`（fat jar）。依赖版本集中在 `gradle/libs.versions.toml`；`shadowJar` 会把 `me.matl114.matlib`、`com.github.retrooper`、`io.github.retrooper`、`net.kyori` 重定位到 `me.matl114.astShadow.*`。`plugin.yml` 的 `${version}` 由 Gradle 在 `processResources` 阶段注入，请勿手动填写。

## 兼容性

CI 默认在 `1.20.1` 与 `26.2` 上启动真实 Paper 服务端验证插件能启用。代码按服务端版本分叉：

- 低于 1.20.5：改写物品 NBT 的 `CustomModelData`，原值存进 `save_key_cmd`。
- 1.20.5 及以上：改写 `CUSTOM_MODEL_DATA_LISTS` / `ITEM_MODEL` 组件，原值分别存进 `save_key_cmd` / `save_key_im`。

被拦截的服务端包：`SET_CURSOR_ITEM`、`SET_PLAYER_INVENTORY`、`SET_SLOT`、`ENTITY_EQUIPMENT`、`WINDOW_ITEMS`、`ENTITY_METADATA`、`MERCHANT_OFFERS`、`UPDATE_ADVANCEMENTS`；客户端包：`CREATIVE_INVENTORY_ACTION`、`CLICK_WINDOW`。配方展示包的转译在代码里仍是 TODO。

## 反馈

问题与建议请提交到 [GitHub Issues](https://github.com/balugaq/AdvanceTexture/issues)。

## 许可

仓库目前未包含 `LICENSE` 文件，许可条款以作者后续声明为准。
