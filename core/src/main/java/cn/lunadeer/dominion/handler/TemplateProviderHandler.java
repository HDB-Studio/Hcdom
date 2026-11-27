package cn.lunadeer.dominion.handler;

import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.GroupDTO;
import cn.lunadeer.dominion.api.dtos.MemberDTO;
import cn.lunadeer.dominion.api.dtos.TemplateDTO;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import cn.lunadeer.dominion.cache.CacheManager;
import cn.lunadeer.dominion.cache.server.ServerCache;
import cn.lunadeer.dominion.configuration.Language;
import cn.lunadeer.dominion.doos.MemberDOO;
import cn.lunadeer.dominion.doos.TemplateDOO;
import cn.lunadeer.dominion.misc.DominionException;
import cn.lunadeer.dominion.providers.TemplateProvider;
import cn.lunadeer.dominion.utils.Notification;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static cn.lunadeer.dominion.misc.Asserts.assertDominionAdmin;
import static cn.lunadeer.dominion.misc.Asserts.assertDominionOwner;
import static cn.lunadeer.dominion.misc.Asserts.assertMemberBelongDominion;

public final class TemplateProviderHandler extends TemplateProvider {

    /** How long a snapshot is served before it is refreshed in the background. */
    private static final long TEMPLATE_CACHE_TTL_MILLIS = 30_000L;

    private record CachedTemplates(List<TemplateDTO> templates, long loadedAt, boolean loading) {
    }

    /**
     * Template lists are read by the chest UI on the tick thread. Serving a snapshot keeps a
     * database round trip out of the tick, and a miss only triggers a background refresh.
     */
    private final java.util.concurrent.ConcurrentHashMap<UUID, CachedTemplates> templateCache =
            new java.util.concurrent.ConcurrentHashMap<>();

    public TemplateProviderHandler() {
        instance = this;
    }

    @Override
    public @NotNull List<TemplateDTO> getTemplates(@NotNull UUID creator) {
        CachedTemplates cached = templateCache.get(creator);
        if (cached != null) {
            return cached.templates();
        }
        try {
            // Nothing cached yet (first use after a restart): load once and publish.
            List<TemplateDTO> loaded = List.copyOf(TemplateDOO.selectAll(creator));
            templateCache.put(creator, new CachedTemplates(loaded, System.currentTimeMillis(), false));
            return loaded;
        } catch (Exception e) {
            return List.of();
        }
    }

    /** Whether a snapshot is already available, so a menu can avoid the synchronous load. */
    public boolean hasCachedTemplates(@NotNull UUID creator) {
        CachedTemplates cached = templateCache.get(creator);
        return cached != null && !cached.loading();
    }

    /**
     * The last known snapshot without touching the database. Used by the tick-thread UI, which
     * renders the current snapshot immediately and asks for a refresh instead of blocking.
     */
    public @NotNull List<TemplateDTO> cachedTemplates(@NotNull UUID creator) {
        CachedTemplates cached = templateCache.get(creator);
        return cached == null ? List.of() : cached.templates();
    }

    /** Whether the cached snapshot is older than the TTL and should be refreshed. */
    public boolean isTemplateCacheStale(@NotNull UUID creator) {
        CachedTemplates cached = templateCache.get(creator);
        return cached == null || System.currentTimeMillis() - cached.loadedAt() > TEMPLATE_CACHE_TTL_MILLIS;
    }

    /**
     * Refreshes the snapshot in the background and runs {@code onLoaded} afterwards. The callback
     * runs on the background thread, so callers that touch the player must schedule it back.
     */
    public void refreshTemplates(@NotNull UUID creator, @Nullable Runnable onLoaded) {
        CachedTemplates existing = templateCache.get(creator);
        if (existing != null && existing.loading()) {
            return;
        }
        templateCache.put(creator, new CachedTemplates(
                existing == null ? List.of() : existing.templates(), 0L, true));
        CompletableFuture.runAsync(() -> {
            List<TemplateDTO> loaded;
            try {
                loaded = List.copyOf(TemplateDOO.selectAll(creator));
            } catch (Exception e) {
                loaded = existing == null ? List.of() : existing.templates();
            }
            templateCache.put(creator, new CachedTemplates(loaded, System.currentTimeMillis(), false));
            if (onLoaded != null) {
                onLoaded.run();
            }
        });
    }

    /** Drops the snapshot after a write so the next read reflects the change. */
    public void invalidateTemplates(@NotNull UUID creator) {
        templateCache.remove(creator);
    }

    @Override
    public @Nullable TemplateDTO getTemplate(@NotNull UUID creator, @NotNull String name) {
        try {
            return TemplateDOO.select(creator, name);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public @Nullable TemplateDTO getTemplate(@NotNull UUID creator, @NotNull Integer id) {
        return getTemplates(creator).stream().filter(template -> template.getId().equals(id)).findFirst().orElse(null);
    }

    @Override
    public CompletableFuture<TemplateDTO> createTemplate(@NotNull Player operator, @NotNull String name) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                validateName(name);
                if (TemplateDOO.select(operator.getUniqueId(), name) != null) {
                    throw new DominionException(Language.templateCommandText.templateNameExist, name);
                }
                TemplateDTO result = TemplateDOO.create(operator.getUniqueId(), name);
                Notification.info(operator, Language.templateCommandText.createTemplateSuccess, name);
                return result;
            } catch (Exception e) {
                Notification.error(operator, Language.templateCommandText.createTemplateFail, e.getMessage());
                return null;
            }
        });
    }

    @Override
    public CompletableFuture<TemplateDTO> renameTemplate(@NotNull Player operator,
                                                          @NotNull TemplateDTO template,
                                                          @NotNull String newName) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                assertOwner(operator, template);
                validateName(newName);
                TemplateDTO existing = TemplateDOO.select(operator.getUniqueId(), newName);
                if (existing != null && !existing.getId().equals(template.getId())) {
                    throw new DominionException(Language.templateCommandText.templateNameExist, newName);
                }
                TemplateDTO result = ((TemplateDOO) template).setName(newName);
                Notification.info(operator, Language.templateCommandText.renameTemplateSuccess, newName);
                return result;
            } catch (Exception e) {
                Notification.error(operator, Language.templateCommandText.renameTemplateFail, e.getMessage());
                return null;
            }
        });
    }

    @Override
    public CompletableFuture<TemplateDTO> deleteTemplate(@NotNull Player operator, @NotNull TemplateDTO template) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                assertOwner(operator, template);
                TemplateDOO.delete(operator.getUniqueId(), template.getName());
                Notification.info(operator, Language.templateCommandText.deleteTemplateSuccess, template.getName());
                return template;
            } catch (Exception e) {
                Notification.error(operator, Language.templateCommandText.deleteTemplateFail, e.getMessage());
                return null;
            }
        });
    }

    @Override
    public CompletableFuture<TemplateDTO> setTemplateFlag(@NotNull Player operator,
                                                           @NotNull TemplateDTO template,
                                                           @NotNull PriFlag flag,
                                                           boolean value) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                assertOwner(operator, template);
                TemplateDTO result = ((TemplateDOO) template).setFlagValue(flag, value);
                Notification.info(operator, Language.templateCommandText.setFlagSuccess,
                        flag.getFlagName(), template.getName(), value);
                return result;
            } catch (Exception e) {
                Notification.error(operator, Language.templateCommandText.setFlagFail, e.getMessage());
                return null;
            }
        });
    }

    @Override
    public CompletableFuture<MemberDTO> applyTemplate(@NotNull Player operator,
                                                       @NotNull DominionDTO dominion,
                                                       @NotNull MemberDTO member,
                                                       @NotNull TemplateDTO template) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                assertOwner(operator, template);
                // The target must belong to the dominion being edited. Without this check an
                // add-on could pass a member of another dominion and edit it indirectly.
                assertMemberBelongDominion(member, dominion);
                // Group members inherit their flags from the group, so per-member flags are
                // meaningless for them. The single-flag path rejects this too.
                Integer groupId = member.getGroupId();
                if (groupId != null && groupId != -1) {
                    throw new DominionException(Language.memberProviderHandlerText.groupAlready,
                            groupName(dominion, groupId));
                }
                // Applying a template rewrites every flag at once, so an ADMIN identity change
                // must be authorised exactly like the single-flag path: only the owner may
                // grant or revoke administrator rights. Otherwise a dominion admin could strip
                // another admin by applying an ADMIN=false template.
                if (requiresOwnerForTemplate(member, template)) {
                    assertDominionOwner(operator, dominion);
                } else {
                    assertDominionAdmin(operator, dominion);
                }
                ((MemberDOO) member).applyTemplate((TemplateDOO) template);
                Notification.info(operator, Language.templateCommandText.applyTemplateSuccess,
                        template.getName(), member.getPlayer().getLastKnownName());
                return member;
            } catch (Exception e) {
                Notification.error(operator, Language.templateCommandText.applyTemplateFail, e.getMessage());
                return null;
            }
        });
    }

    /**
     * A template rewrites every flag at once, so it may only change the ADMIN flag when the
     * caller is the dominion owner. This mirrors the single-flag rule: granting or revoking
     * administrator rights always requires the owner.
     *
     * @return {@code true} when applying the template would change the target's ADMIN flag
     */
    static boolean requiresOwnerForTemplate(@NotNull MemberDTO member, @NotNull TemplateDTO template) {
        return !Objects.equals(member.getFlagValue(Flags.ADMIN), template.getFlagValue(Flags.ADMIN));
    }

    private static String groupName(DominionDTO dominion, int groupId) {
        ServerCache cache = CacheManager.instance.getCache(dominion.getServerId());
        GroupDTO group = cache == null ? null : cache.getGroupCache().getGroup(groupId);
        return group == null ? String.valueOf(groupId) : group.getNamePlain();
    }

    private static void assertOwner(Player operator, TemplateDTO template) {
        if (!operator.getUniqueId().equals(template.getCreator())) {
            throw new DominionException(Language.templateCommandText.templateNotExist, template.getName());
        }
    }

    private static void validateName(String name) {
        if (name.isBlank() || name.contains(" ")) {
            throw new DominionException(Language.templateCommandText.nameNotValid);
        }
    }
}
