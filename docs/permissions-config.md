# 权限设置配置文件（permissions.yml）

`permissions.yml` 是权限设置模块的结构化定义文件。它集中描述权限分类、分组、选项、默认布尔值和 UI 展示信息；插件启动时会解析、校验并把它应用到运行时权限注册表，箱子 UI 因此可以自动渲染对应的开关控件。

- 模板位置：`core/src/main/resources/permissions.yml`
- 运行时位置：`plugins/<插件目录>/permissions.yml`（首次启动自动释放）
- 结构模型：`cn.lunadeer.dominion.configuration.permission.*`
- 加载入口：`PermissionConfiguration.load()` → `PermissionConfigLoader` → `PermissionConfigValidator` → `PermissionConfigApplier`

## 1. 文件结构

```yaml
schema-version: 1
defaults:
  type: boolean
value-types:
  boolean:
    widget: toggle
    allowed-values: [true, false]
categories:
  environment:
    flag-type: environment
    display-name: Environment Permissions
    description: ...
    groups:
      spawning:
        display-name: Creature Spawning and Breeding
        description: ...
        material: SPAWNER
        icon: minecraft:blocks/block/spawner
        options:
          animal_spawn:
            display-name: Animal Spawn
            description: Whether animals can spawn ...
            type: boolean
            default: true
            enabled: true
            material: COW_SPAWN_EGG
            icon: minecraft:items/item/cow_spawn_egg
```

层级关系固定为：`categories → groups → options`。分类对应运行时 Flag 类型，分组对应箱子 UI 的一个分组页面，选项对应一个权限开关。

## 2. 字段说明

### 2.1 根节点

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `schema-version` | int | 是 | 文件结构版本，必须大于 0。 |
| `defaults` | section | 否 | 默认值配置。 |
| `defaults.type` | string | 否 | 选项省略 `type` 时使用的值类型，默认 `boolean`。 |
| `value-types` | section | 是 | 可复用的值类型定义。 |
| `categories` | section | 是 | 权限分类，按声明顺序渲染。 |

### 2.2 值类型 `value-types.<type>`

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `widget` | string | 否 | UI 控件类型，默认 `toggle`（开关）。 |
| `allowed-values` | list | 是 | 合法值范围。`boolean` 类型必须且只能为 `[true, false]`。 |

### 2.3 分类 `categories.<category>`

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `flag-type` | string | 是 | 运行时注册表：`environment` 或 `privilege`。 |
| `display-name` | string | 是 | 分类显示名称。 |
| `description` | string | 否 | 分类说明。 |
| `icon` | string | 否 | 原生图标路径，格式 `namespace:path`。 |
| `groups` | section | 是 | 分组定义。 |

### 2.4 分组 `categories.<category>.groups.<group>`

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `display-name` | string | 是 | 分组英文兜底名称；运行时由语言文件覆盖。 |
| `description` | string | 否 | 分组英文兜底说明；运行时由语言文件覆盖。 |
| `material` | string | 否 | 分组物品材质，默认 `BUNDLE`。必须是有效 Bukkit Material。 |
| `icon` | string | 否 | 原生图标路径。 |
| `options` | section | 是 | 分组内的权限选项，按声明顺序渲染。 |

> `ungrouped` 是运行时动态兜底分组，不能作为配置分组 id 使用。

### 2.5 选项 `...options.<option>`

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `display-name` | string | 是 | 开关英文兜底名称；运行时由语言文件覆盖。 |
| `description` | string | 是 | 开关英文兜底说明；运行时由语言文件覆盖。 |
| `type` | string | 否 | 值类型 id，默认取 `defaults.type`。当前仅支持 `boolean`。 |
| `default` | boolean | 是 | 新领地的预设值，必须严格为 YAML 布尔值。 |
| `enabled` | boolean | 否 | 是否在 UI 中提供该开关，默认 `true`。 |
| `material` | string | 否 | 开关物品材质，默认 `STONE`。必须是有效 Bukkit Material。 |
| `icon` | string | 否 | 原生图标路径。 |

选项的 key（如 `animal_spawn`）就是运行时 Flag 的稳定 id。

## 3. 默认值与覆盖优先级

1. `permissions.yml` 是权限配置的**唯一来源**，提供分类、分组、顺序、`default`、`enabled`、材质、图标、英文兜底文本和预设值。
2. 旧的 `flags.yml` 配置层已完全移除，不再读取或写入。历史残留的 `flags.yml` 可以安全删除，不会影响任何权限。
3. 如果 `permissions.yml` 缺失或校验失败，加载器会回退到内置的 `Flags` / `FlagGroups` 默认定义，并在控制台输出校验错误。
4. 权限分组的成员关系和顺序以 `permissions.yml` 为准。
5. **界面文本以语言文件为唯一运行时来源。** `permissions.yml` 中的 `display-name` / `description` 只是英文兜底；权限定义应用完成后，`Language.applyConfiguredTexts()` 会重新应用当前语言文件：
   - 权限项：`flags.<option-id>.display-name` / `.description`
   - 分组：`flag-groups.<environment|privilege>.<group-id>.display-name` / `.description`
6. 语言文件缺少对应键时，会优先使用插件内置语言文本，其次使用 `permissions.yml` 的英文兜底，自动补全后再应用到界面。因此同一个权限 id 只会有一个生效的运行时词条。

## 4. 校验规则

`PermissionConfigValidator` 会在应用前收集全部问题并抛出 `PermissionConfigException`：

- `schema-version` 必须是大于 0 的整数。
- `value-types.boolean` 必须存在，`allowed-values` 必须严格为 `[true, false]`。
- 分类、分组、选项 id 必须匹配 `[a-z0-9_-]+`，且同一层级内唯一；选项 id 全局唯一。
- 分组 id 不能是保留字 `ungrouped`。
- 选项 `type` 必须已在 `value-types` 中声明，且当前只接受 `boolean`。
- `default` 必须是真正的 YAML 布尔值，字符串 `"yes"`、数字 `1` 等非法值会被拒绝。
- `default` 必须落在对应值类型的 `allowed-values` 内。
- `enabled` 如出现必须是布尔值。
- `material` 必须是有效 Bukkit Material。
- `icon` 如出现必须是 `namespace:path` 形式。
- `display-name`、`description` 等必填文本不能为空。

校验失败时不会静默纠正非法布尔值，而是拒绝整份文件并回退到内置定义。

## 5. 扩展新权限项

新增一个已有 Flag 的配置项：在对应分组的 `options` 下增加条目即可，无需修改加载器、校验器或 UI。

新增一个插件自定义 Flag：

1. 通过 API 注册自定义 Flag（`Flags.registerEnvFlag` / `Flags.registerPriFlag`）。
2. 在 `permissions.yml` 的对应分组中加入相同 id 的选项。
3. 若自定义 Flag 在启动时尚未注册，加载器会把它保留为待解析项，并在自定义 Flag 应用阶段自动补齐。

新增分类或分组同样只需编辑 YAML；`flag-type` 决定它进入环境权限还是玩家权限注册表。

## 6. 结构定义

| 类 | 职责 |
| --- | --- |
| `PermissionSchema` | 校验后的不可变根模型，提供 `option(id)`、`options()` 查询。 |
| `PermissionCategory` | 分类模型，包含 `FlagType`（`ENVIRONMENT` / `PRIVILEGE`）。 |
| `PermissionGroup` | 分组模型，保存显示信息与有序选项列表。 |
| `PermissionOption` | 选项模型，保存 id、显示名称、说明、类型、默认布尔值、enabled、材质、图标。 |
| `PermissionValueType` | 值类型模型，保存控件类型与合法值范围。 |
| `PermissionConfigValidator` | 严格解析与校验，收集全部错误。 |
| `PermissionConfigLoader` | 释放模板、读取文件、调用校验器。 |
| `PermissionConfigApplier` | 把模型写入 `Flags` / `FlagGroups`，并处理待注册的自定义 Flag。 |
| `PermissionConfigException` | 携带完整问题列表的校验异常。 |

## 7. 与现有 UI 的对应关系

- `environment` 分类 → 领地「环境权限」菜单。
- `privilege` 分类 → 访客 / 成员 / 权限组 / 权限模板共用的玩家权限菜单。
- 分组顺序与分组内选项顺序即 UI 列表顺序。
- 选项的 `material`、`icon`、`display-name`、`description`、`enabled` 会同步到对应 Flag，箱子 UI 直接读取并渲染开关。

## 8. OP 悬停行号提示

当查看权限页面的玩家是 OP 时，权限项与分组物品的 lore 会额外显示：

- 配置项 / 配置分组 id
- 该项在 `permissions.yml` 中的当前行号范围

行号由 `PermissionSourceIndex` 在每次配置加载或 `/hcdom reload config` 时从真实文件重新计算，不是硬编码。修改 `permissions.yml` 后重载即可看到新的行号。
