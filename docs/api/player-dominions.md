# 查询玩家加入的领地与角色（Player Dominions API）

## 1. 能力说明

`DominionAPI#getPlayerJoinedDominions(UUID)` 一次返回玩家在本服的全部领地关系，并给出角色：

- `OWNER`：玩家是该领地拥有者
- `ADMIN`：玩家是成员，且生效的 `ADMIN` 权限为 `true`（有分组时取分组旗标，否则取成员旗标）
- `MEMBER`：玩家是普通成员

同一个领地只会出现一次；拥有者身份优先于成员身份。

## 2. 前置条件

```gradle
repositories {
    maven("https://repo.papermc.io/repository/maven-public/")
    mavenCentral()
}

dependencies {
    compileOnly("cn.lunadeer:DominionAPI:1.0.2") // 本仓库 api 模块；不要 shade 进自己的 jar
}
```

`plugin.yml` 声明依赖（插件名已是 `hcdom`，旧名 `Dominion` 由 `provides` 兼容）：

```yaml
depend: [ hcdom ]
# 或保留旧写法，Paper 会通过 hcdom 的 provides 解析：
# depend: [ Dominion ]
```

插件主类中拿到实例：

```java
DominionAPI api = DominionAPI.getInstance();
```

## 3. 接口签名

```java
public abstract @NotNull List<PlayerDominionDTO> getPlayerJoinedDominions(@NotNull UUID player);
```

`PlayerDominionDTO`（不可变）：

| 方法 | 类型 | 说明 |
|---|---|---|
| `getDominion()` | `DominionDTO` | 领地数据（ID、名称、边界、拥有者、serverId 等） |
| `getMember()` | `MemberDTO?` | 成员记录；仅拥有领地时为 `null` |
| `getGroup()` | `GroupDTO?` | 成员所属分组；未分组或非成员时为 `null` |
| `getRole()` | `Role` | `OWNER` / `ADMIN` / `MEMBER` |
| `isOwner()` / `isAdmin()` / `isMember()` | `boolean` | 角色便捷判断 |

## 4. 接入示例

### 4.1 列出玩家全部领地与角色

```java
import cn.lunadeer.dominion.api.DominionAPI;
import cn.lunadeer.dominion.api.dtos.PlayerDominionDTO;

import java.util.List;
import java.util.UUID;

public void printRelations(UUID uuid) {
    List<PlayerDominionDTO> relations = DominionAPI.getInstance().getPlayerJoinedDominions(uuid);
    for (PlayerDominionDTO relation : relations) {
        String line = relation.getDominion().getName()
                + " -> " + relation.getRole();
        if (relation.getGroup() != null) {
            line += " (group: " + relation.getGroup().getNamePlain() + ")";
        }
        System.out.println(line);
    }
}
```

### 4.2 只取“我管理的领地”

```java
List<PlayerDominionDTO> manageable = DominionAPI.getInstance()
        .getPlayerJoinedDominions(uuid)
        .stream()
        .filter(r -> r.isOwner() || r.isAdmin())
        .toList();
```

### 4.3 做一个「玩家领地数量」占位符

```java
// 例：PlaceholderAPI 扩展内部
long owned  = DominionAPI.getInstance().getPlayerJoinedDominions(uuid).stream()
        .filter(PlayerDominionDTO::isOwner).count();
long joined = DominionAPI.getInstance().getPlayerJoinedDominions(uuid).size();
return owned + "/" + joined;
```

### 4.4 事件驱动：玩家上线时打印一次

```java
@EventHandler
public void onJoin(PlayerJoinEvent event) {
    DominionAPI.getInstance().getPlayerJoinedDominions(event.getPlayer().getUniqueId())
            .forEach(r -> event.getPlayer().sendMessage(
                    r.getDominion().getName() + " : " + r.getRole()));
}
```

## 5. 行为与边界

| 项目 | 说明 |
|---|---|
| 数据来源 | 本服缓存；多服模式开启时会包含其它服同步过来的领地 |
| 拥有者 | 来自 `getPlayerOwnDominionDTOs`，`getMember()` 恒为 `null` |
| 成员 | 来自 `MemberCache#getMemberBelongedDominions`；领地已不在缓存时跳过 |
| ADMIN 判定 | 有分组读分组 `ADMIN` 旗标，否则读成员 `ADMIN` 旗标；`groupId == -1` 即未分组 |
| 去重 | 按领地 ID 去重，拥有者优先 |
| 线程 | 只读缓存，可在异步线程调用；不要在其返回值上做写操作 |
| 空结果 | 返回空列表，不返回 `null` |

## 6. 与其他接口的关系

- `getPlayerOwnDominionDTOs(uuid)`：仅拥有者领地
- `getPlayerAdminDominionDTOs(uuid)`：仅 ADMIN 成员领地
- `getMember(dominion, uuid)`：单个领地的成员记录
- `getPlayerJoinedDominions(uuid)`：**以上两者的合并结果 + 角色**，适合“我的领地”列表类需求

## 7. 版本

- 插件版本：`hcdom 26.2-1.0.2`（API 模块版本 `1.0.2`）
- 自本版本起提供；旧版本需升级插件与 API 依赖
