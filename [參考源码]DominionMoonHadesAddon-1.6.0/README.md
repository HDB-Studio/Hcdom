# DominionMoonHadesAddon

官方 Dominion 4.9.4 的无独立数据目录附属，当前版本 1.6.0。Java 25 编译，输出 Java 21 字节码，目标 API 固定为 Paper/Folia 26.2.build.116-stable。

## 构建

把与测试服一致的官方 `Dominion-4.9.4-release-full.jar` 放在工程根目录（SHA-256 见 `UPGRADE_NOTES.md`）。不得换成 Maven Central 上不同内容的同名 API 版本。成品只包含附属代码，不包含这个官方 JAR。

具备 Gradle 与相应仓库访问条件时运行：

```powershell
gradle regressionTest jar
```

本机还有已核验可运行的离线构建脚本：

```powershell
.\build-local.ps1
# 需要把通过检查的成品发布到本项目 outputs 时：
.\build-local.ps1 -Publish
```

离线脚本依赖本机 `build/manual-libs` 缓存，以及 `build/test-libs` 中的 Mockito 5.20.0、Byte Buddy/Agent 1.17.7 和 Objenesis 3.3。具体依赖文件名固定在脚本中，不混用旧版本缓存；脚本本身不联网下载。源码 ZIP 不包含依赖缓存，可使用 Gradle 获取测试依赖。

每次构建使用新的 `build/release-版本-时间戳` 子目录，不删除旧构建。`-Publish` 遇到同名成品会拒绝覆盖。编译、149 项回归检查与 JAR 内容核验全部通过后才允许发布。

## 修改边界

- 优先使用 Dominion 和 Paper 的公开 API，不改本体 JAR，不转发控制台指令。
- 版本敏感桥接仅精确处理 Dominion 4.9.4 的下落方块监听器和火球对风弹的类型误判，停用时恢复本体监听。
- 药水投掷权限不替代边界权限；风弹环境红石权限不替代玩家发射/命中/爆炸权限。
- 载具边界为事件与 entity scheduler 的碰撞箱校正，不是核心级碰撞墙；实机空载/载人复测仍不可省略。
- 本地测试模拟服务器依赖，不能标记服务器启动、联网客户端行为或其他插件组合已经实测通过。

## 后续适配

维护 `UPGRADE_NOTES.md`，并同步到工作区 `outputs/[领地附属]本体升级适配记录.md`。保持用户实测通过、失败、未测三类状态分离。

风弹问题的直接依据是工程使用的 Paper API 中 `AbstractWindCharge extends Fireball` 与官方本体 `ExplosionSource.FIREBALL.matches`；回归测试会用实际官方类复现这条匹配。

辅助参考：[Paper 的载具创建事件](https://jd.papermc.io/paper/1.21.8/org/bukkit/event/vehicle/VehicleCreateEvent.html)、[Paper 爆炸事件列表处理实现](https://github.com/PaperMC/Paper/blob/main/paper-server/patches/sources/net/minecraft/world/level/ServerExplosion.java.patch)。网页跟随上游变化，升级时仍须复核目标服对应版本，不能只按最新网页照搬。
