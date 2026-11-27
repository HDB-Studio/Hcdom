package cn.lunadeer.dominion.api.dtos;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Immutable view of a player's relationship to one dominion.
 * <p>
 * Returned by {@link cn.lunadeer.dominion.api.DominionAPI#getPlayerJoinedDominions(java.util.UUID)}.
 * The role is resolved from ownership and the member's effective {@code ADMIN} flag
 * (group flag when the member belongs to a group, member flag otherwise).
 */
public final class PlayerDominionDTO {

    /**
     * How the player relates to the dominion.
     */
    public enum Role {
        /**
         * The player owns the dominion.
         */
        OWNER,
        /**
         * The player is a member with the effective ADMIN privilege.
         */
        ADMIN,
        /**
         * The player is a regular member.
         */
        MEMBER
    }

    private final DominionDTO dominion;
    private final MemberDTO member;
    private final GroupDTO group;
    private final Role role;

    public PlayerDominionDTO(@NotNull DominionDTO dominion,
                             @Nullable MemberDTO member,
                             @Nullable GroupDTO group,
                             @NotNull Role role) {
        this.dominion = dominion;
        this.member = member;
        this.group = group;
        this.role = role;
    }

    /**
     * @return the dominion the player belongs to
     */
    public @NotNull DominionDTO getDominion() {
        return dominion;
    }

    /**
     * @return the member record, or {@code null} when the player only owns the dominion
     */
    public @Nullable MemberDTO getMember() {
        return member;
    }

    /**
     * @return the group the member belongs to, or {@code null} when ungrouped or not a member
     */
    public @Nullable GroupDTO getGroup() {
        return group;
    }

    /**
     * @return the resolved role of the player in this dominion
     */
    public @NotNull Role getRole() {
        return role;
    }

    public boolean isOwner() {
        return role == Role.OWNER;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    public boolean isMember() {
        return role == Role.MEMBER;
    }
}
