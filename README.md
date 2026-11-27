<div align="center">

# Hcdom

Private territory protection plugin for high-version Minecraft servers.

[![CI](https://github.com/HDB-Studio/Hcdom/actions/workflows/ci.yml/badge.svg)](https://github.com/HDB-Studio/Hcdom/actions/workflows/ci.yml)
[![Java](https://img.shields.io/badge/Java-21%2B-blue)](https://adoptium.net/)
[![Minecraft](https://img.shields.io/badge/Minecraft-26.2-green)](https://papermc.io/)
[![License](https://img.shields.io/badge/License-MIT-yellow)](LICENSE)

</div>

## 项目简介

Hcdom 是一个面向高版本 Minecraft 服务端的领地保护插件，基于 Dominion 架构维护，支持
Paper / Folia 26.2。插件提供领地创建与保护、环境权限、玩家权限、成员与权限组管理、
权限模板、多语言、以及多数据库支持。

权限设置模块采用结构化的 `permissions.yml` 配置框架：所有权限分类、分组、开关、
默认布尔值和 UI 展示信息都在配置文件中声明，由插件在启动时校验并自动渲染到箱子 UI。

## 主要功能

- 领地创建、重命名、调整边界、转让与删除
- 环境权限：生物生成、移动、爆炸、火焰、流体、自然变化、红石机制等
- 玩家权限：移动、建筑、容器、工作台、战斗、投掷物、农场等
- 访客权限、成员独立权限、权限组、可复用权限模板
- 权限项按分类与分组组织，支持一键批量开关
- 多语言文件与可配置的箱子 UI 布局
- SQLite / MySQL / MariaDB / PostgreSQL
- Folia 调度器支持，多服务器共享数据库
- 结构化权限配置校验，拒绝非法布尔值

## 环境要求

| 用途 | 要求 |
| --- | --- |
| 服务端 | Paper / Folia 26.2 |
| 插件运行 | Java 21+ |
| `api` / `stubs` / `core` 构建 | JDK 21，Maven 3.9+ 或 Gradle 9.1+ |
| `versions/v26_2` 构建 | JDK 25 与 Minecraft 26.2 NMS 开发包 |

## 构建

### Maven

```bash
# 构建可复用模块并运行单元测试
mvn -B -pl api,stubs,core -am -Pwith-tests test

# 构建完整插件（需要 JDK 25 与本地 NMS 开发包）
mvn -B -pl api,stubs,core,plugin -am -DskipTests package
```

完整插件输出：

```text
plugin/target/hcdom-26.2-<version>.jar
```

### Gradle

```bash
./gradlew shadowJar
```

输出位于 `build/libs/`。`versions/v26_2` 使用 Paperweight 开发包，首次构建需要联网下载。

## 安装与使用

1. 将 `hcdom-26.2-<version>.jar` 放入服务端 `plugins/` 目录。
2. 启动或重启服务器。
3. 编辑 `plugins/hcdom/config.yml` 配置数据库、语言等基础选项。
4. 使用 `/hcdom` 打开服务器菜单，进入领地管理面板。
5. 在领地管理面板中打开「权限设置」，即可配置环境权限与访客权限。

首次启动会在 `plugins/hcdom/` 下生成：

| 文件 / 目录 | 说明 |
| --- | --- |
| `config.yml` | 基础配置 |
| `permissions.yml` | 权限分类、分组、选项、默认值与 UI 定义（唯一权限配置源） |
| `languages/` | 多语言文件 |
| `languages/chest-ui/` | 箱子 UI 布局与文本 |

> 旧版的 `flags.yml` 已完全移除，不再生成、读取或写入；历史残留文件可以安全删除。

## 权限配置框架

权限设置完全由 [`permissions.yml`](core/src/main/resources/permissions.yml) 驱动：

- `categories` 定义环境权限与玩家权限两大分类
- `groups` 对应箱子 UI 的分组页面
- `options` 定义每个开关的标识、显示名称、说明、默认布尔值、材质与图标
- `value-types` 定义值类型与合法值范围

详细字段、校验规则和扩展方式见 [权限配置字段说明](docs/permissions-config.md)。

## 项目结构

```text
Hcdom/
├── api/                  # 对外 API 模块
├── core/                 # 插件核心实现
├── stubs/                # 编译期依赖桩
├── versions/v26_2/       # Minecraft 26.2 NMS 实现
├── plugin/               # 最终插件打包模块
├── languages/            # 多语言与箱子 UI 配置
├── docs/                 # 项目文档
├── .github/workflows/    # GitHub Actions CI
├── pom.xml               # Maven 多模块构建
└── build.gradle.kts      # Gradle 构建
```

## 文档

- [权限配置字段说明](docs/permissions-config.md)
- [开发与仓库约定](AGENTS.md)
- [贡献指南](CONTRIBUTING.md)

## 持续集成

[`.github/workflows/ci.yml`](.github/workflows/ci.yml) 在 `push`、`pull_request` 和手动触发时运行：

1. **Validate configuration**：校验全部 YAML 文件与 `pom.xml` 语法。
2. **Build and test core modules**：使用 JDK 21 编译 `api`、`stubs`、`core`，执行单元测试并打包可复用模块。
3. **Build full plugin artifact**：在 `push` 到 `master` 或手动触发时，使用 JDK 25 + Gradle
   `shadowJar -PBuildFull=true` 构建**完整版**插件，并上传 `hcdom-plugin-full` artifact
   （`hcdom-26.2-<version>.jar`）。该 JAR 已包含全部运行时依赖与 `v26_2` NMS 实现，可直接部署。

PR 只执行前两项检查；完整版产物在合并到 `master` 或手动运行工作流后生成。

## 许可证

本项目采用 [MIT License](LICENSE)。上游 Dominion 项目版权归其原作者所有。
