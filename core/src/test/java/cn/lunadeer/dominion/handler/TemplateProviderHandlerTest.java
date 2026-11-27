package cn.lunadeer.dominion.handler;

import cn.lunadeer.dominion.api.dtos.MemberDTO;
import cn.lunadeer.dominion.api.dtos.PlayerDTO;
import cn.lunadeer.dominion.api.dtos.TemplateDTO;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TemplateProviderHandlerTest {

    @Test
    void revokingAdminWithTemplateRequiresOwner() {
        // The reported escalation: an existing admin target plus an ADMIN=false template.
        assertTrue(TemplateProviderHandler.requiresOwnerForTemplate(member(true), template(false)));
    }

    @Test
    void grantingAdminWithTemplateRequiresOwner() {
        assertTrue(TemplateProviderHandler.requiresOwnerForTemplate(member(false), template(true)));
    }

    @Test
    void unchangedAdminFlagUsesTheRegularAdminCheck() {
        assertFalse(TemplateProviderHandler.requiresOwnerForTemplate(member(false), template(false)));
        assertFalse(TemplateProviderHandler.requiresOwnerForTemplate(member(true), template(true)));
    }

    private static MemberDTO member(boolean admin) {
        UUID uuid = UUID.nameUUIDFromBytes("member".getBytes());
        return new MemberDTO() {
            public Integer getId() { return 1; }
            public UUID getPlayerUUID() { return uuid; }
            public Integer getDomID() { return 1; }
            public Integer getGroupId() { return -1; }
            public Boolean getFlagValue(PriFlag flag) {
                return flag == Flags.ADMIN ? admin : false;
            }
            public Map<PriFlag, Boolean> getFlagsValue() { return Map.of(); }
            public MemberDTO setFlagValue(PriFlag flag, Boolean value) { return this; }
            public PlayerDTO getPlayer() { return PlayerDTO.UNKNOWN; }
        };
    }

    private static TemplateDTO template(boolean admin) {
        return new TemplateDTO() {
            public Integer getId() { return 1; }
            public UUID getCreator() { return UUID.nameUUIDFromBytes("owner".getBytes()); }
            public String getName() { return "template"; }
            public Boolean getFlagValue(PriFlag flag) {
                return flag == Flags.ADMIN ? admin : false;
            }
            public Map<PriFlag, Boolean> getFlagsValue() { return Map.of(); }
            public TemplateDTO setFlagValue(PriFlag flag, Boolean value) { return this; }
        };
    }
}
