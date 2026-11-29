<div align="center">

<img src="logos/logo3.png" alt="" width="30%">

[![Documentation](https://img.shields.io/badge/在线文档-点击跳转-70f3ff?logo=readthedocs)](https://dominion.lunadeer.cn/)
[![GitHub Repository](https://img.shields.io/badge/开源地址-GitHub-blue?logo=github)](https://github.com/LunaDeerMC/Dominion)
[![bStats](https://img.shields.io/badge/bStats-Statistics-eacd76?logo=google-analytics)](https://bstats.org/plugin/bukkit/Dominion/21445)

[![Latest Build](https://img.shields.io/github/v/release/LunaDeerMC/Dominion?label=%E6%9C%80%E6%96%B0%E6%9E%84%E5%BB%BA%E4%B8%8B%E8%BD%BD&logo=github&color=0aa344)](https://github.com/LunaDeerMC/Dominion/releases/latest)

[![Hangar](https://img.shields.io/badge/To-Hangar-004ee9)](https://hangar.papermc.io/zhangyuheng/Dominion)
[![Modrinth](https://img.shields.io/badge/To-Modrinth-1bd96a)](https://modrinth.com/plugin/lunadeer-dominion)
[![Spigot](https://img.shields.io/badge/To-Spigot-ed8106)](https://www.spigotmc.org/resources/dominion.119514/)

![](https://img.shields.io/github/downloads/LunaDeerMC/Dominion/total?logo=github&label=Github%E4%B8%8B%E8%BD%BD%E9%87%8F)
[![Ask DeepWiki](https://deepwiki.com/badge.svg)](https://deepwiki.com/LunaDeerMC/Dominion)

</div>

---

中文（简体） | [English](README.md)

## 简介

Dominion 是一个完全开源、免费，专为高版本开发，面向未来的全新领地保护插件。插件目前处于快速的开发、迭代阶段，我们会尽力保证插件的稳定性和功能性。

关于本插件的功能特性，您可以查看 [功能介绍](intro/intro_zh-cn.md)。

## 支持版本

- 1.20.1+ (Bukkit、Spigot、Paper、Folia)

> 虽然本插件支持 Spigot，但是我们强烈建议您将您的核心升级到 Paper 或其分支核心（如 Purpur）以获得更好的性能体验。

## 权限开关语义

`permissions.yml` 中每个权限项都有 `default` 与 `enabled` 两个字段：

- `default`：新建领地/成员时该开关的默认值。
- `enabled: false`：该项从 Chest UI 中隐藏，并且运行时不参与拦截（视为放行或按 `default` 处理）。
  它不是“强制关闭功能”。若要全局关闭某个功能（例如传送），请使用权限组的 `teleportation.enable`
  等限制项，而不是把对应 flag 的 `enabled` 改成 `false`。

当前内置模板（服务器预设）中默认隐藏的开关包括：`teleport`、`nether_portal_create`、
`show_border`、`animal_move`、`monster_move`、`ender_man_teleport`、`monster_damage`、
`mob_drop_item`、`allay_pickup_item`、`gravity_block`、`burn_entity_fire`、`burn_entity_lava`、
`trig_pressure_proj`、`trig_pressure_mob`、`trig_pressure_drop` 等。需要时把它们改成
`enabled: true` 并重载配置即可。

## 帮助我们不断改进

如果您在使用过程中遇到任何问题，或者有任何建议，欢迎在 [GitHub ISSUE](https://github.com/LunaDeerMC/Dominion/issues)
提交您的问题或想法。

详细的参与贡献指南请查看 [CONTRIBUTING](CONTRIBUTING.md)。

交流QQ群：309428300

### 贡献者

<a href="https://github.com/LunaDeerMC/Dominion/graphs/contributors">
  <img src="https://contrib.rocks/image?repo=LunaDeerMC/Dominion" />
</a>

## 开发者指南

- 如果您想为 Dominion 的开发做出贡献，请参阅 [CONTRIBUTING](CONTRIBUTING.md)
- 如果您想基于 Dominion 开发插件，请参阅 [DominionAPI](https://dominion.lunadeer.cn/notes/api/)
  - [已支持的附属列表](https://dominion.lunadeer.cn/notes/doc/owner/addons/)

## Special Thanks

[<img src="https://user-images.githubusercontent.com/21148213/121807008-8ffc6700-cc52-11eb-96a7-2f6f260f8fda.png" alt="" width="150">](https://www.jetbrains.com)

[JetBrains](https://www.jetbrains.com/)，IntelliJ IDEA 的开发者，通过其[开源许可证](https://www.jetbrains.com/opensource/)
支持了本项目。IntelliJ IDEA 是开发 Dominion 的推荐 IDE，它提供了强大的代码补全、重构和调试工具，可以极大提升您的开发体验。如果您是开发者，我们强烈推荐您使用
IntelliJ IDEA 进行 Dominion 的开发。

## 整个烂活儿

|         | Dominion | R插件 | G插件 |
|---------|----------|-----|-----|
| 纳秒级索引   | 😊       | 😑  | 😭  |
| 权限组快捷配置 | 😊       | 😭  | 😑  |
| 开源可信    | 😊       | 😑  | 😑  |
| 高版本快速跟进 | 😊       | 😭  | 😑  |
| 完全免费    | 😊       | 😑  | 😑  |

## 统计

<div align="center">
<img src="https://bstats.org/signatures/bukkit/Dominion.svg" alt="" width="100%">
</div>

<a href="https://star-history.com/#LunaDeerMC/Dominion&Date">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/svg?repos=LunaDeerMC/Dominion&type=Date&theme=dark" />
    <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/svg?repos=LunaDeerMC/Dominion&type=Date" />
    <img alt="" src="https://api.star-history.com/svg?repos=LunaDeerMC/Dominion&type=Date" />
  </picture>
</a>