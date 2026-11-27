package cn.lunadeer.dominion.configuration;

import cn.lunadeer.dominion.Dominion;
import cn.lunadeer.dominion.api.dtos.flag.FlagGroups;
import cn.lunadeer.dominion.configuration.permission.PermissionConfigApplier;
import cn.lunadeer.dominion.configuration.permission.PermissionConfigLoader;
import cn.lunadeer.dominion.configuration.permission.PermissionSchema;
import cn.lunadeer.dominion.utils.XLogger;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;

/**
 * Owns {@code permissions.yml}, the single configuration source for permission
 * flags, groups, presets and UI metadata.
 * <p>
 * The legacy {@code flags.yml} override layer has been removed. Nothing reads
 * or writes {@code flags.yml} anymore; values declared in {@code permissions.yml}
 * are authoritative. The Java {@link cn.lunadeer.dominion.api.dtos.flag.Flags}
 * registry remains the runtime representation used by protection checks and
 * menus.
 */
public final class PermissionConfiguration {

    private PermissionConfiguration() {
    }

    public static synchronized void load() throws IOException {
        XLogger.info(Language.configurationText.loadingFlag);
        File file = new File(Dominion.instance.getDataFolder(), PermissionConfigLoader.FILE_NAME);
        boolean applied = false;
        try (InputStream template = Dominion.instance.getResource(PermissionConfigLoader.FILE_NAME)) {
            PermissionSchema schema = PermissionConfigLoader.load(file, template);
            PermissionConfigApplier.apply(schema);
            applied = true;
        } catch (Exception exception) {
            XLogger.warn("Failed to load {0}: {1}. Keeping the current permission definitions.",
                    PermissionConfigLoader.FILE_NAME, exception.getMessage());
            if (FlagGroups.getEnvFlagGroups().isEmpty() && FlagGroups.getPriFlagGroups().isEmpty()) {
                FlagGroups.replaceConfiguredGroups(
                        FlagGroups.defaultEnvironmentGroups(),
                        FlagGroups.defaultPrivilegeGroups()
                );
            }
        }
        Language.applyConfiguredTexts();
        if (applied) {
            XLogger.info(Language.configurationText.loadFlagSuccess);
        }
    }
}
