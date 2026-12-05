package cn.moonhades.dominionaddon;

import cn.lunadeer.dominion.api.DominionAPI;
import cn.lunadeer.dominion.api.dtos.CuboidDTO;
import cn.lunadeer.dominion.events.dominion.DominionCreateEvent;
import cn.lunadeer.dominion.events.dominion.DominionDeleteEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Locale;

public final class DominionMoonHadesAddon extends JavaPlugin implements Listener {

    private static final String DOMINION_PLUGIN_NAME = "Dominion";
    private static final String REQUIRED_DOMINION_VERSION = "4.9.4";
    private static final String SIMPLIFIED_CHINESE = "zh_cn";
    private static final String CANCEL_HINT = "<gray>[输入 <white>HC</white> 取消。]";
    private static final List<String> CANCEL_KEYWORDS = List.of("HC");
    private static final Component SUBDOMINION_DISABLED_MESSAGE = Component.text(
            "[领地] 子领地功能已被禁用。", NamedTextColor.RED
    );
    private static final Component DELETE_DISABLED_MESSAGE = Component.text(
            "[领地] 领地和子领地删除功能已被禁用。", NamedTextColor.RED
    );
    private static final List<String> CHINESE_UI_TEXT_FILES = List.of(
            "languages/chest-ui/texts/zh_cn.yml",
            "languages/dialog-ui/texts/zh_cn.yml"
    );

    private LanguageResult loadResult;
    private boolean inputTextPatchedOnLoad;
    private boolean fullHeightLimitPatchedOnLoad;
    private boolean uiLayoutPatchedOnLoad;
    private Exception loadFailure;
    private final DominionGravityBlockBridge gravityBlockBridge =
            new DominionGravityBlockBridge();
    private final DominionWindChargeBridge windChargeBridge = new DominionWindChargeBridge();

    @Override
    public void onLoad() {
        try {
            AddonFlags.register(this);
            JavaPlugin dominion = findLoadedDominion();
            loadResult = enforceDominionLanguage(dominion);
            inputTextPatchedOnLoad = patchChineseInputText(dominion);
            fullHeightLimitPatchedOnLoad = patchFullHeightLimitations(dominion);
            uiLayoutPatchedOnLoad = DominionUiLayoutPatcher.patch(dominion);
        } catch (Exception exception) {
            loadFailure = exception;
        }
    }

    @Override
    public void onEnable() {
        if (loadFailure != null) {
            disable("无法在 Dominion 启用前设置简体中文", loadFailure);
            return;
        }

        try {
            JavaPlugin dominion = findEnabledDominion();
            validateDominionVersion(dominion);
            DominionAPI api = requireDominionApi();
            DominionIceSnowVerifier.verify(dominion);
            DominionCreatureBehaviorVerifier.verify(dominion);
            BoundaryEntityCatalog.reportStartupCoverage(
                    getLogger()::info,
                    getLogger()::warning
            );
            BoundaryProtectionService boundaryProtection =
                    new BoundaryProtectionService(this, api);
            boundaryProtection.start();
            getServer().getPluginManager().registerEvents(this, this);
            getServer().getPluginManager().registerEvents(boundaryProtection, this);
            getServer().getPluginManager().registerEvents(new DominionUiCustomizer(this), this);
            getServer().getPluginManager().registerEvents(new DominionCommandGuard(this), this);
            getServer().getPluginManager().registerEvents(
                    new BoundaryEntityGuard(this, boundaryProtection),
                    this
            );
            getServer().getPluginManager().registerEvents(
                    new BoundaryEffectGuard(boundaryProtection),
                    this
            );
            getServer().getPluginManager().registerEvents(new PlayerEnvironmentActionGuard(api), this);
            getServer().getPluginManager().registerEvents(new PlayerPotionGuard(api), this);
            getServer().getPluginManager().registerEvents(new ExplosionEntityDamageGuard(api), this);
            getServer().getPluginManager().registerEvents(new WindChargeRedstoneGuard(api), this);
            getServer().getPluginManager().registerEvents(new CreatureBehaviorGuard(api), this);
            LanguageResult enableResult = enforceDominionLanguage(dominion);
            boolean inputTextPatchedOnEnable = patchChineseInputText(dominion);
            boolean fullHeightLimitPatchedOnEnable = patchFullHeightLimitations(dominion);
            boolean uiLayoutPatchedOnEnable = DominionUiLayoutPatcher.patch(dominion);
            if (enableResult == LanguageResult.CHANGED
                    || inputTextPatchedOnEnable
                    || fullHeightLimitPatchedOnEnable
                    || uiLayoutPatchedOnEnable) {
                api.reloadConfig();
            }
            AddonFlags.disableSupersededOriginalFlags();
            int removedDuplicateEnvironmentFlags = DominionFlagGroupPatcher.organizeFlagGroups();
            gravityBlockBridge.takeOver(dominion);
            windChargeBridge.install(dominion);
            if (loadResult == LanguageResult.CHANGED || enableResult == LanguageResult.CHANGED) {
                getLogger().info("已将 Dominion 4.9.4 默认语言设为简体中文（zh_cn）。");
            } else {
                getLogger().info("Dominion 4.9.4 已使用简体中文（zh_cn）。");
            }
            if (inputTextPatchedOnLoad || inputTextPatchedOnEnable) {
                getLogger().info("已将 Dominion 聊天输入的取消词改为 HC，并同步更新中文提示。");
            } else {
                getLogger().info("Dominion 聊天输入已使用 HC 作为取消词。");
            }
            if (fullHeightLimitPatchedOnLoad || fullHeightLimitPatchedOnEnable) {
                getLogger().info("已解除 Dominion 领地 Y 轴高度上限，主领地可覆盖世界完整高度。");
            }
            if (uiLayoutPatchedOnLoad || uiLayoutPatchedOnEnable) {
                getLogger().info("已应用领地列表、权限模板、领地管理及边界调整界面布局。");
            }
            if (removedDuplicateEnvironmentFlags > 0) {
                getLogger().info("已整理环境设置分类并移除重复展示；原“生物破坏”分组已并入“生物行为”。");
            }
            getLogger().info("环境权限启动校验通过：保留项目可用、替代项目停用、目标分组无重复。");
            getLogger().info("生物行为已整理为 31 项：死亡掉落、特殊行为、耕作、20 种独立拾取、其他生物兜底及铜傀儡整理。");
            getLogger().warning("Paper/Folia 26.2 未提供硫方怪自动吞食地面方块的可取消事件；本版明确不显示无效开关。");
            getLogger().info("已拆分冰霜行者结冰：非玩家实体归环境设置；玩家冰霜行者和耕地破坏归玩家建造设置。");
            getLogger().info("已验证并恢复自然结冰、冰融化、积雪堆积与积雪融化权限。");
            getLogger().info("已新增环境权限“风弹影响红石”，只控制风弹触发红石机关。");
            getLogger().info("已分离风弹与原生火球爆炸判断；新增玩家喷溅/滞留药水投掷权限。");
            getLogger().info("爆炸实体伤害已按 8 种来源统一：每种来源只使用一个开关，并覆盖全部实体类型。");
            getLogger().info("外界实体边界已启用：66 种实体分为 6 类，末影之眼固定放行；范围效果按每个目标位置裁切。");
            getLogger().info("已接管 Dominion 4.9.4 的下落方块落地监听，关闭边界权限时不会转成掉落物。");
            getLogger().info("领地附属已启用；本插件不创建独立数据文件夹。");
        } catch (Exception exception) {
            disable("领地附属启动失败", exception);
        }
    }

    @Override
    public void onDisable() {
        windChargeBridge.restore();
        gravityBlockBridge.restore();
    }

    private JavaPlugin findLoadedDominion() throws IOException {
        Plugin plugin = getServer().getPluginManager().getPlugin(DOMINION_PLUGIN_NAME);
        if (!(plugin instanceof JavaPlugin dominion)) {
            throw new IOException("未找到已加载的 Dominion 主插件。");
        }
        return dominion;
    }

    private JavaPlugin findEnabledDominion() throws IOException {
        JavaPlugin dominion = findLoadedDominion();
        if (!dominion.isEnabled()) {
            throw new IOException("Dominion 主插件尚未成功启用。");
        }
        return dominion;
    }

    private void validateDominionVersion(JavaPlugin dominion) throws IOException {
        String version = dominion.getPluginMeta().getVersion();
        if (!version.startsWith(REQUIRED_DOMINION_VERSION)) {
            throw new IOException("需要 Dominion 4.9.4，当前版本为 " + version + "。");
        }
    }

    private DominionAPI requireDominionApi() throws IOException {
        DominionAPI api = DominionAPI.getInstance();
        if (api == null) {
            throw new IOException("Dominion API 尚未初始化。");
        }
        return api;
    }

    private LanguageResult enforceDominionLanguage(JavaPlugin dominion) throws IOException {
        File dominionFolder = dominion.getDataFolder();
        Files.createDirectories(dominionFolder.toPath());
        File configFile = new File(dominionFolder, "config.yml");
        YamlConfiguration config = YamlConfiguration.loadConfiguration(configFile);
        String current = config.getString("language", "en_us");
        if (SIMPLIFIED_CHINESE.equalsIgnoreCase(current == null ? "" : current.trim())) {
            return LanguageResult.ALREADY_CHINESE;
        }
        config.set("language", SIMPLIFIED_CHINESE);
        config.save(configFile);
        return LanguageResult.CHANGED;
    }

    private boolean patchChineseInputText(JavaPlugin dominion) throws IOException {
        boolean changed = false;
        for (String relativePath : CHINESE_UI_TEXT_FILES) {
            File textFile = new File(dominion.getDataFolder(), relativePath);
            if (!textFile.isFile()) {
                continue;
            }

            YamlConfiguration text = YamlConfiguration.loadConfiguration(textFile);
            boolean fileChanged = false;
            if (!CANCEL_HINT.equals(text.getString("input.cancel-hint"))) {
                text.set("input.cancel-hint", CANCEL_HINT);
                fileChanged = true;
            }
            if (!CANCEL_KEYWORDS.equals(text.getStringList("input.cancel-keywords"))) {
                text.set("input.cancel-keywords", CANCEL_KEYWORDS);
                fileChanged = true;
            }
            if (fileChanged) {
                text.save(textFile);
                changed = true;
            }
        }
        return changed;
    }

    private boolean patchFullHeightLimitations(JavaPlugin dominion) throws IOException {
        File limitationsFolder = new File(dominion.getDataFolder(), "limitations");
        File[] limitationFiles = limitationsFolder.listFiles((folder, name) ->
                name.toLowerCase(Locale.ROOT).endsWith(".yml")
        );
        if (limitationFiles == null) {
            return false;
        }

        boolean changed = false;
        for (File limitationFile : limitationFiles) {
            YamlConfiguration limitation = YamlConfiguration.loadConfiguration(limitationFile);
            ConfigurationSection worlds = limitation.getConfigurationSection("world-limitations");
            if (worlds == null) {
                continue;
            }

            boolean fileChanged = false;
            for (String worldKey : worlds.getKeys(false)) {
                String path = "world-limitations." + worldKey + ".size-max-y";
                if (limitation.getInt(path, 64) != -1) {
                    limitation.set(path, -1);
                    fileChanged = true;
                }
            }
            if (fileChanged) {
                limitation.save(limitationFile);
                changed = true;
            }
        }
        return changed;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void centerPrimaryDominionOnPlayerChunk(DominionCreateEvent event) {
        CuboidDTO requested = event.getCuboid();
        int requestedCenterX = (int) Math.floorDiv((long) requested.x1() + requested.x2(), 2L);
        int requestedCenterZ = (int) Math.floorDiv((long) requested.z1() + requested.z2(), 2L);
        int requestedCenterY = Math.max(
                event.getWorld().getMinHeight(),
                Math.min(
                        event.getWorld().getMaxHeight() - 1,
                        (int) Math.floorDiv((long) requested.y1() + requested.y2(), 2L)
                )
        );

        // Dominion 4.9.4 创建事件没有正确携带 parent，因此同时检查请求
        // 中心是否已在现有领地内，拦截全部公开 API 和指令入口的子领地创建。
        Location requestedCenter = new Location(
                event.getWorld(), requestedCenterX, requestedCenterY, requestedCenterZ
        );
        if (event.getParent() != null
                || DominionAPI.getInstance().getDominion(requestedCenter) != null) {
            event.setCancelled(true);
            event.getOperator().sendMessage(SUBDOMINION_DISABLED_MESSAGE);
            return;
        }

        if (!(event.getOperator() instanceof Player player)) {
            return;
        }

        Location playerLocation = player.getLocation();
        int centerChunkX = Math.floorDiv(playerLocation.getBlockX(), 16);
        int centerChunkZ = Math.floorDiv(playerLocation.getBlockZ(), 16);
        int minX = (centerChunkX - 1) * 16;
        int minZ = (centerChunkZ - 1) * 16;
        int maxX = (centerChunkX + 2) * 16;
        int maxZ = (centerChunkZ + 2) * 16;

        event.setCuboid(new CuboidDTO(
                minX, event.getWorld().getMinHeight(), minZ,
                maxX, event.getWorld().getMaxHeight(), maxZ
        ));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void disableDominionDeletion(DominionDeleteEvent event) {
        event.setCancelled(true);
        event.getOperator().sendMessage(DELETE_DISABLED_MESSAGE);
    }

    private void disable(String message, Exception exception) {
        getLogger().severe(message + "：" + exception.getMessage());
        getServer().getPluginManager().disablePlugin(this);
    }

    private enum LanguageResult {
        ALREADY_CHINESE,
        CHANGED
    }
}
