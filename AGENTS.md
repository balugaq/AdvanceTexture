# AGENTS.md — AdvanceTexture 操作宪章

> 本文件是 AI 编程助手与本仓库开发者的操作契约。当本文与代码冲突时，按第 10 节处理。

## TL;DR

1. 本仓库是 **Minecraft Paper 数据包插件**（Java 21 / Gradle Kotlin DSL），不是 Slimefun 附属；所有改动必须通过 `./gradlew clean build` 才能提交。
2. 玩家可见的模型数据只在**发往客户端的数据包里临时覆写**，客户端回传必须还原；改这块前先读 `TextureTranslationService`。
3. 本地直接在 `master` 开发；提交与推送由开发者本人执行，AI 不代为执行。

---

## 1. 项目身份与边界

| 维度 | 事实 |
| --- | --- |
| 定位 | 新增两千六百余条 Slimefun 物品模型映射、资源包下发与命令，拦截物品数据包改写显示模型 |
| 入口类 | `me.matl114.advanceTexture.AdvanceTexture`（`extends JavaPlugin`） |
| 不是附属 | `plugin.yml` 无 `depend: [Slimefun]`；源码不出现 `SlimefunItem` / `SlimefunAddon` / `ItemGroup` 等 API 类型；`build.gradle.kts` 无 Slimefun4 依赖 |
| 版本目标 | Java 21 字节码、paper-api 1.20.4、`api-version: 1.20`；运行时按 1.20.5 分叉 |
| 仓库 | origin `balugaq/AdvanceTexture`（开发），upstream `m1919810/AdvanceTexture`（原作者，也是自动更新源） |
| AI 不负责 | 发布版本、推送上游、改写 git 历史 |

### 1.1 代码包地图

| 包 / 文件 | 职责 |
| --- | --- |
| `me.matl114.advanceTexture.AdvanceTexture` | 主类：PacketEvents 初始化、配置加载、自动更新、服务装配、`reload()` |
| `...TextureIdService` | 把 yml 映射读成 `ID → CustomModelData(int)` 与 `ID → ResourceLocation` 两张表 |
| `...TextureTranslationService` | `PacketListenerAbstract` 实现：S→C 覆写模型、C→S 还原、版本分叉 |
| `...ResourcePackService` | 资源包下发、进服自动加载、SHA1 校验、内置 HTTP 下载服务 |
| `...AdvanceTextureMainCommand` | `/advancetexture` 命令树（reload / pack add / remove / removeall） |
| `...config.*` | 6 个 Lombok `@Data` 配置 POJO：`PluginConfig`、`TextureConfig`、`ItemModelConfig`、`ServerPackageConfig`、`ServerPackageServiceConfig`、`PackEntryConfig` |

---

## 2. 技术栈与项目结构

- **构建**：`build.gradle.kts` + `com.gradleup.shadow`；`jar` 任务被禁用，只产一个 `build/libs/AdvanceTexture-<version>.jar`（避免两个带 `plugin.yml` 的 jar 被同时加载）。relocation：`me.matl114.matlib`、`com.github.retrooper`、`io.github.retrooper`、`net.kyori` → `me.matl114.astShadow.*`。
- **本机 / CI JDK 不一致**：本机 JDK 26、CI JDK 21。构建脚本**不声明 toolchain**，只用 `options.release = 21` 锁字节码；Lombok 必须 ≥ 1.18.48（1.18.34 在 JDK 26 会因 `TypeTag.UNKNOWN` 缺失导致注解处理器初始化失败）。
- **依赖仓库**：`mavenCentral()`、PaperMC、JitPack（matlib）、**CodeMC snapshots**（`packetevents-spigot` 快照只在 `repo.codemc.io/repository/maven-snapshots/`，releases 与 JitPack 都取不到）。
- **打包边界**：`compileOnly` = paper-api / GuizhanLibPlugin / lombok；`implementation`（会被 shade）= matlib-all / packetevents-spigot / adventure-api。**不需要服务器另装 PacketEvents 插件**。
- **资源文件 4 个**：`plugin.yml`（`${version}` 由 Gradle 注入）、`config.yml`（启动时复制到 `plugins/AdvanceTexture/`）、`item-models.yml`（约 2604 条映射）、`item-model-overrides.yml`（1.20.5+ 素材，默认配置未引用）。
- **配置加载**：`AdvanceTexture.loadConfig()` 用 `FileUtils.readFileYaml(file, PluginConfig.class)`；`configVersion < PluginConfig.CONFIG_VERSION(=1)` 或反序列化抛异常时，会用 jar 内的 `config.yml` 覆盖服务器上的旧文件再重读 —— **改配置结构必须递增 `CONFIG_VERSION`**，否则老配置不会自动升级。
- **启动顺序**（`onEnable()`，不可打乱：`translator` 依赖 `idService`，命令补全依赖 `ResourcePackService.getManager()`）：
  `instance = this` → `UtilInitialization(matlib).onEnable()` → `loadPacketApi()` → `loadConfig()` → `autoUpdate()` → `AdvanceTextureMainCommand.init()` → `TextureIdService.init()` → `TextureTranslationService.init()` → `ResourcePackService.init()`
- **关闭顺序**（`onDisable()`）：`matlib.onDisable()` → `packetEventsAPI.terminate()` → `resourceService` / `translator` / `idService` / `command` / `instance` 依次置 null。
- **重载**：`reload()` = `loadConfig()` + 遍历 `Manager.managers` 的副本执行 `reload()`；每个 Manager 的 `reload()` 都是 `deconstruct()` 后重新 `init()`，会注销并重新注册监听器/命令。
- **自动更新**：仅当 `autoUpdate=true` 且 `getDescription().getVersion()` 以 `Build` 开头时，调用 `GuizhanUpdater.start(this, getFile(), "m1919810", "AdvanceTexture", "master")`。
- **日志**：`getLogger()`（自动更新失败警告）与 matlib 的 `Debug.warn` / `Debug.logger`；不用 `System.out.println`。
- **CI**：`build.yml`（JDK 21，`./gradlew clean build`）、`release.yml`（`gradle.properties` 版本变化时发 Release）、`test-compatibility.yml`（默认矩阵 `1.20.1,26.2`，真实启动 Paper 检查 `Enabling`/`Disabling`；依赖插件只装 `GuizhanLibPlugin`）。三个 workflow 首次调用 `./gradlew` 前都带 `chmod +x gradlew`。

---

## 3. 决策树：当遇到 A 时，执行 B

### 3.1 数据包与模型映射

- **新增要拦截的服务端包**：在 `TextureTranslationService.onPacketSend` 加分支，取出的 `ItemStack` 交给 `tryMockId`，返回非 null 才 `setXxx(...)` 并 `markForReEncode(true)`；列表类型沿用 copy-on-write（首次改动时 `new ArrayList<>(list)`）。
- **新增要还原的客户端包**：在 `onPacketReceive` 加分支，交给 `tryUnMockId`；`CREATIVE_INVENTORY_ACTION` 分支还需 `setCancelled(true)` 并重编码。
- **新增 ID 来源**：在 `config.yml` 的 `textureService.customIdPaths` 加 `namespace: "路径.路径.键"`；`buildExtractors()` 会自动按 `.` 逐级取 `NBTCompound`，**只支持键访问，不支持下标**。`getCustomId()` 返回 `namespace:id`。
- **新增映射**：在 `item-models.yml` 写 `KEY: 数字`（CustomModelData，>0 才生效）或 `KEY: 命名空间/模型路径`（1.20.5+ 的 `ResourceLocation`）。
- **改版本分叉**：判定点是 `ServerVersion.V_1_20_5`。低于它改 NBT 的 `CustomModelData`；高于等于它改 `CUSTOM_MODEL_DATA_LISTS` / `ITEM_MODEL` 组件。原值分别存进 `save_key_cmd` / `save_key_im`（`NamespacedKey(plugin, ...)`）。

### 3.2 配置与资源包

- **新增配置键**：改 `config.yml` 默认值 + 对应 `config/*.java` 的字段；若结构不兼容旧文件，递增 `PluginConfig.CONFIG_VERSION`。
- **新增资源包**：写进 `config.yml` 的 `resourceService.resourcePackUrl`（键名即 `/ast pack add` 用的名称），或用命令手动下发。填了 `localFile` 且文件存在时会算 SHA1 作校验和。
- **改内置下载服务**：`ResourcePackService.Service` 内，只接受 GET、每秒 20 次限流、`headerCheck` 校验 3 个 MC 客户端头、缓存 30 秒；默认 `enable: false`，不要默认开端口。
- **别默认打开 `itemModelService`**：`config.yml` 里明确标注「暂未测试」且 `itemModelPaths` 为空。

### 3.3 依赖与构建

- **改依赖版本**：只改 `gradle/libs.versions.toml`，`build.gradle.kts` 用 `libs.xxx` 引用。升级 Lombok 时先在 JDK 26 上跑一次 `compileJava` 实证。
- **构建失败**：先看是依赖解析（多半是 CodeMC snapshots 漏配）还是注解处理器（Lombok 版本），修完重跑；**禁止**用 `--offline` / `-x test` 绕过。
- **改 `plugin.yml` 或其它资源**：Gradle 只对 `plugin.yml` 做 `expand("version" ...)`，其它 yml 原样复制，不要往里面写 `${...}` 模板变量。

### 3.4 提交

- 先 `./gradlew clean build` 通过，再 `git add` 相关文件；提交信息用 Conventional Commits（`feat:` / `fix:` / `docs:` / `refactor:` / `chore:`）。推送由开发者本人执行。

---

## 4. 红线

1. **禁止改动 `item-models.yml` 里已发布的 ID → CustomModelData 值**：会让已分发资源包里的材质整体错位。新增只允许追加新键。
2. **禁止删除或绕过 `tryUnMockId` 的客户端→服务端还原**：伪造的 CMD / item_model 会落进服务端物品数据。
3. **禁止把 PacketEvents / matlib / Adventure 改成 `compileOnly` 或删掉 relocation**：运行时会 `NoClassDefFoundError` 或与其它插件的类冲突。
4. **禁止手填 `plugin.yml` 的 `${version}`**：Bukkit 会把字面量当版本号，`release.yml` 的版本检查也会失效。
5. **禁止在 packet listener 里做同步 IO / 阻塞操作**：`onPacketSend` / `onPacketReceive` 跑在网络线程上。
6. **禁止改 `onEnable()` 的初始化顺序**，也禁止改 `onDisable()` 的置空顺序（见第 2 节依赖）。
7. **禁止 `git push -f` / rebase 改写共享历史 / `git reset --hard` 强推**。

---

## 5. 质量规范

- 跟随现有风格：4 空格缩进、`var` 局部变量、Lombok `@Getter` / `@Data`；不要引入新 linter 或格式化工具。
- 注释只写「为什么」，不复述代码；现有 `//todo: add recipe translation` 是已知债务，不要顺手删。
- 每个改动必须保持「能编译、能运行」，不留死代码与未使用 import。
- 目前**没有单元测试**；纯逻辑改动至少跑通 `./gradlew clean build`，数据包逻辑靠真实服务端验证。
- 本仓库无 `LICENSE` 文件，不要在 README 或源码头里擅自声明许可证。

---

## 6. 常用命令

| 场景 | 命令 |
| --- | --- |
| 标准验收构建 | `./gradlew clean build` |
| 快速编译 | `./gradlew compileJava` |
| 打 fat jar | `./gradlew shadowJar` |
| 查依赖 | `./gradlew dependencies` |
| 产物 | `build/libs/AdvanceTexture-<version>.jar` |
| 版本号来源 | `gradle.properties` 的 `version=` |

本机也可直接用系统 `gradle`（JDK 26），但 CI 一律用 wrapper。

---

## 7. Git 工作流

- 分支：`master`，不建长命分支；`master` 的 push / PR 触发 CI。
- 提交信息：`type(scope): 描述`，例如 `fix(packet): 还原 WINDOW_ITEMS 的 carried item 原值`。
- 提交前自检：`clean build` 通过 / 未触碰红线 / 只提交相关文件（不提交 `build/`、`.gradle/`、`server/`、IDE 临时文件）。
- `gradlew` 的 git mode 必须是 `100755`：`git add gradlew && git update-index --chmod=+x gradlew`，改动需提交后才对 CI 生效。

---

## 8. 核心类速查与 Contract

| 方法 / 入口 | Contract |
| --- | --- |
| `TextureIdService.getTextureIdOr(String)` | 返回 `ID → int` 映射，缺失返回 **0**；0 是「不映射」的哨兵值 |
| `TextureIdService.getTextureModel(String)` | 返回 `ID → ResourceLocation`，可能为 null；仅 1.20.5+ 组件分支使用 |
| `TextureTranslationService.tryMockId(ItemStack, ServerVersion)` | 返回**新的** `ItemStack` 或 **null**（null = 未改动，调用方据此决定是否 re-encode）；不修改入参 |
| `TextureTranslationService.tryUnMockId(ItemStack, ServerVersion)` | 同上；负责移除 `save_key_*` 并把原 CMD / ITEM_MODEL 放回去 |
| `TextureTranslationService.isEnableTranslate()` | `enableService && !optionalIdExtractor.isEmpty()`；任一服务关闭或没配 ID 路径时整个监听短路 |
| `ResourcePackService.loadResourcePack(Player, String)` | 名称不存在返回 false；版本 ≥1.20.4 用 `addResourcePack`，更低用 `setResourcePack`。命令层用 `ThreadUtils.executeAsync(..., 20)` 延迟调用 |
| `ResourcePackService.unloadResourcePack / unloadAllResourcePacks` | 低于 1.20.5 一律返回 false（服务端不支持卸载） |
| 各 `Manager.init(Plugin)` / `reload()` / `deconstruct()` | `init` 会 `addToRegistry()` + 注册监听/命令；`reload` = `deconstruct()` + `init()`；`Manager.managers` 是静态注册表，`reload()` 遍历其副本 |

---

## 9. AI 对用户的回答规范

- 开头一句话给结论，再补代码里看不出来的取舍、风险、待确认项。
- 不复述刚写进文件的表格与签名；保持简短。
- 静态核对结论（类型检查 / lint / grep）不得冒充视觉验收；样式类一律标注「待主人目视确认」。

---

## 10. 文档更新契约

1. 发现本文与代码不一致时，主动指出冲突并说明以代码为准还是更新本文。
2. 产生新的可复用约定时先提议，经开发者确认后再补进对应章节。
3. 每条规则都应能被「是否遵守」直接检查，不堆描述性文字。
4. 修改本文后提交信息用 `docs(agents): ...`。

### 已知债务（改动前先确认是否要一并处理）

- `TextureTranslationService.java:309` 的 `//todo: add recipe translation`：配方展示包未转译。
- `itemModelService` 标注「暂未测试」、`itemModelPaths` 为空，默认关闭。
- `item-model-overrides.yml` 未被默认配置引用。
- `PluginConfig.java` 的 `autoUpdate` 字段默认 `false`，与 `config.yml` 里的 `autoUpdate: true` 不一致（以文件为准）。
- 鬼斩资源站插件页尚未创建，ISSUE_TEMPLATE 里的 `/plugin/AdvanceTexture/versions` 目前返回 404。
- 构建已从 Maven 迁到 Gradle，`pom.xml` 已删除（git 可恢复）。
