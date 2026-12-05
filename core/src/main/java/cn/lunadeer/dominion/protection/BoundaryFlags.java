package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;

/**
 * Reads boundary flags with their declared default when a dominion has no stored value.
 * <p>
 * {@link DominionDTO#getEnvFlagValue(EnvFlag)} returns {@code false} for missing values,
 * which would silently deny a newly added boundary flag (for example the dropped-item
 * boundary) on existing dominions. Boundary switches default to {@code true} (allow), so
 * the declared default must be used instead.
 */
final class BoundaryFlags {

    private BoundaryFlags() {
    }

    static boolean allows(DominionDTO dominion, EnvFlag flag) {
        if (dominion == null || flag == null) {
            return true;
        }
        Boolean stored = dominion.getEnvironmentFlagValue().get(flag);
        return stored == null ? flag.getDefaultValue() : stored;
    }
}
