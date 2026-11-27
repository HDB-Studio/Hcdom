package cn.lunadeer.dominion.misc;

import cn.lunadeer.dominion.api.dtos.CuboidDTO;
import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.GroupDTO;
import cn.lunadeer.dominion.api.dtos.MemberDTO;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.cache.CacheManager;
import cn.lunadeer.dominion.configuration.Configuration;
import cn.lunadeer.dominion.configuration.Language;
import cn.lunadeer.dominion.configuration.Limitation;
import cn.lunadeer.dominion.doos.DominionDOO;
import cn.lunadeer.dominion.economy.EconomyLedger;
import cn.lunadeer.dominion.managers.HooksManager;
import cn.lunadeer.dominion.utils.Notification;
import cn.lunadeer.dominion.utils.configuration.ConfigurationPart;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import static cn.lunadeer.dominion.misc.Converts.toWorld;
import static cn.lunadeer.dominion.misc.Others.bypassLimit;
import static cn.lunadeer.dominion.misc.Others.checkPrivilegeFlag;
import static cn.lunadeer.dominion.misc.Others.checkPrivilegeFlagSilence;
import static cn.lunadeer.dominion.utils.Misc.formatString;

/**
 * Asserts class.
 * <p>
 * This class provides some static methods to assert some conditions.
 */
public class Asserts {

    public static class AssertsText extends ConfigurationPart {
        public String domNameShouldNotEmpty = "Dominion name should not be empty.";
        public String domNameInvalid = "Dominion name should not contain space, dot, §, &, ~ or ,.";
        public String domNameExist = "Dominion name: {0} already exists.";

        public String groupNameShouldNotEmpty = "Group name should not be empty.";
        public String groupNameInvalid = "Group name should not contain space or dot.";
        public String groupNameExist = "Group name: {0} already exists.";

        public String notAllowDomInWorld = "Player {0} is not allowed to create dominions in world {1}.";
        public String exceedMaxAmount = "Player {0} can not create more dominions (max: {1}).";
        public String exceedMaxAmountOfWorld = "Player {0} can not create more dominions in world {1} (max: {2}).";

        public String xLengthTooShort = "West-East(X) length {0} should more than {1}.";
        public String yLengthTooShort = "Down-Up(Y) length {0} should more than {1}.";
        public String zLengthTooShort = "South-North(Z) length {0} should more than {1}.";
        public String xLengthTooLong = "West-East(X) length {0} should less than {1}.";
        public String yLengthTooLong = "Down-Up(Y) length {0} should less than {1}.";
        public String zLengthTooLong = "South-North(Z) length {0} should less than {1}.";
        public String yTooHigh = "The highest point of the dominion {0} should less than {1}.";
        public String yTooLow = "The lowest point of the dominion {0} should more than {1}.";

        public String notOwner = "Only {0}'s owner can perform this command/operation.";
        public String notAdmin = "Only {0}'s admin can perform this command/operation.";
        public String noPermission = "You do not have {0} permission to perform this command/operation.";

        public String intersectWithDom = "Dominion {0} intersects with dominion {1}.";
        public String intersectWithSpawn = "Dominion {0} intersects with the spawn protection area.";

        public String withDrawMoney = "Successfully paid {0} for dominion.";
        public String depositMoney = "Successfully refunded {0} from dominion.";
        public String refundPending = "The refund of {0} could not be completed and was recorded for manual settlement.";
        public String claimCost = "This claim covers {0} chunks and costs {1}, withdrawing now...";
        public String expandCost = "This expansion adds {0} chunks and costs {1}, withdrawing now...";
        public String invalidPrice = "Invalid economy price {0}, check price-per-chunk in the limitation configuration.";

        public String groupNotBelongDominion = "Group {0} does not belong to dominion {1}.";
        public String memberNotBelongDominion = "Member {0} does not belong to dominion {1}.";
    }

    /**
     * Asserts that the given dominion name is valid.
     *
     * @param dominionName the name of the dominion to check
     * @throws DominionException if the dominion name is empty, contains spaces or dots, or already exists
     */
    public static void assertDominionName(String dominionName) throws DominionException, SQLException {
        if (dominionName.isEmpty()) {
            throw new DominionException(Language.assertsText.domNameShouldNotEmpty);
        }
        if (dominionName.contains(" ") || dominionName.contains(".")
                || dominionName.contains("§") || dominionName.contains("&")
                || dominionName.contains("~") || dominionName.contains(",")) {
            throw new DominionException(Language.assertsText.domNameInvalid);
        }
        if (DominionDOO.select(dominionName) != null) {
            throw new DominionException(Language.assertsText.domNameExist, dominionName);
        }
    }

    public static void assertGroupName(@NotNull DominionDTO dominion, String groupNamePlain) throws DominionException, SQLException {
        if (groupNamePlain.isEmpty()) {
            throw new DominionException(Language.assertsText.groupNameShouldNotEmpty);
        }
        if (groupNamePlain.contains(" ") || groupNamePlain.contains(".")) {
            throw new DominionException(Language.assertsText.groupNameInvalid);
        }
        if (dominion.getGroups().stream().anyMatch(group -> group.getNamePlain().equals(groupNamePlain))) {
            throw new DominionException(Language.assertsText.groupNameExist, groupNamePlain);
        }
    }

    /**
     * Asserts that the player has not exceeded the maximum number of dominions they can create.
     * <p>
     * This method checks both the total number of dominions the player owns
     * and the number of dominions in the specified world.
     *
     * @param operator           the command sender (usually a player)
     * @param associatedWorldUid the world in which the dominion is located
     * @throws DominionException if the player has exceeded the maximum number of dominions they can create
     */
    public static void assertPlayerDominionAmount(@NotNull CommandSender operator, @NotNull UUID associatedWorldUid) throws DominionException {
        if (!(operator instanceof Player associatedPlayer)) {
            return;
        }
        if (bypassLimit(associatedPlayer)) {
            return;
        }
        List<DominionDTO> dominions = CacheManager.instance.getCache().getDominionCache().getPlayerOwnDominionDTOs(associatedPlayer.getUniqueId());
        int allOverTheWorld = Configuration.getPlayerLimitation(associatedPlayer).amountAllOverTheWorld;
        if (dominions.size() >= allOverTheWorld && allOverTheWorld >= 0) {
            throw new DominionException(Language.assertsText.exceedMaxAmount, associatedPlayer.getName(), allOverTheWorld);
        }
        World associatedWorld = toWorld(associatedWorldUid);
        int amountOfWorld = Configuration.getPlayerLimitation(associatedPlayer).getWorldSettings(associatedWorld.getName()).amount;
        if (amountOfWorld == 0) {
            throw new DominionException(Language.assertsText.notAllowDomInWorld, associatedPlayer.getName(), associatedWorld.getName());
        }
        if (dominions.stream().filter(dom -> dom.getWorldUid().equals(associatedWorld.getUID())).count() >= amountOfWorld
                && amountOfWorld >= 0) {
            throw new DominionException(Language.assertsText.exceedMaxAmountOfWorld, associatedPlayer.getName(), associatedWorld.getName(), amountOfWorld);
        }
    }

    /**
     * Asserts that the size of the given dominion is within the allowed limits.
     *
     * @param operator           the command operator (usually a player)
     * @param associatedWorldUid the world in which the dominion is located
     * @param cuboid             the cuboid representing the dominion's size
     * @throws DominionException if the dominion size is outside the allowed limits
     */
    public static void assertDominionSize(@NotNull CommandSender operator, @NotNull UUID associatedWorldUid, CuboidDTO cuboid) throws DominionException {
        if (!(operator instanceof Player associatedPlayer)) {
            return;
        }
        if (bypassLimit(associatedPlayer)) {
            return;
        }

        String associatedWorld = toWorld(associatedWorldUid).getName();
        int sizeMinX = Configuration.getPlayerLimitation(associatedPlayer).getWorldSettings(associatedWorld).sizeMinX;
        if (cuboid.xLength() < sizeMinX) {
            throw new DominionException(Language.assertsText.xLengthTooShort, cuboid.xLength(), sizeMinX);
        }
        int sizeMinZ = Configuration.getPlayerLimitation(associatedPlayer).getWorldSettings(associatedWorld).sizeMinZ;
        if (cuboid.zLength() < sizeMinZ) {
            throw new DominionException(Language.assertsText.zLengthTooShort, cuboid.zLength(), sizeMinZ);
        }
        int sizeMaxX = Configuration.getPlayerLimitation(associatedPlayer).getWorldSettings(associatedWorld).sizeMaxX;
        if (sizeMaxX > 0 && cuboid.xLength() > sizeMaxX) {
            throw new DominionException(Language.assertsText.xLengthTooLong, cuboid.xLength(), sizeMaxX);
        }
        int sizeMaxZ = Configuration.getPlayerLimitation(associatedPlayer).getWorldSettings(associatedWorld).sizeMaxZ;
        if (sizeMaxZ > 0 && cuboid.zLength() > sizeMaxZ) {
            throw new DominionException(Language.assertsText.zLengthTooLong, cuboid.zLength(), sizeMaxZ);
        }
        // The Y axis is fixed to the full world height in claim mode, so height is never user-controlled.
    }

    /**
     * Asserts that the given player is the owner of the specified dominion.
     * Server operators are allowed to bypass this check.
     *
     * @param associatedPlayer the player to check
     * @param dominion         the dominion to check ownership of
     * @throws DominionException if the player is not the owner of the dominion
     */
    public static void assertDominionOwner(@NotNull Player associatedPlayer, @NotNull DominionDTO dominion) throws DominionException {
        if (bypassLimit(associatedPlayer)) {
            return;
        }
        if (!dominion.getOwner().equals(associatedPlayer.getUniqueId())) {
            throw new DominionException(Language.assertsText.notOwner, dominion.getName());
        }
    }

    /**
     * Asserts that the given command sender is the owner of the specified dominion.
     * If the sender is a player, it delegates the check to the player-specific method.
     * Server operators are allowed to bypass this check.
     *
     * @param sender   the command sender to check
     * @param dominion the dominion to check ownership of
     * @throws DominionException if the sender is a player and is not the owner of the dominion
     */
    public static void assertDominionOwner(@NotNull CommandSender sender, @NotNull DominionDTO dominion) throws DominionException {
        if (sender instanceof Player player) {
            assertDominionOwner(player, dominion);
        }
    }

    /**
     * Checks if the given player is an admin of the specified dominion.
     * <p>
     * Returns true if the player is a server operator (bypass limit), the owner of the dominion,
     * or a member with the admin flag in their group or as an individual.
     * Returns false if the player is not a member or does not have admin privileges.
     *
     * @param associatedPlayer the player to check
     * @param dominion         the dominion to check admin status of
     * @return true if the player is an admin of the dominion, false otherwise
     */
    public static boolean checkDominionAdmin(@NotNull Player associatedPlayer, @NotNull DominionDTO dominion) {
        if (bypassLimit(associatedPlayer)) {
            return true;
        }
        if (dominion.getOwner().equals(associatedPlayer.getUniqueId())) {
            return true;
        }
        MemberDTO member = CacheManager.instance.getMember(dominion, associatedPlayer);
        if (member == null) {
            return false; // not a member of the dominion
        }
        GroupDTO group = CacheManager.instance.getGroup(member.getGroupId());
        if (group != null && group.getFlagValue(Flags.ADMIN)) {
            return true;
        }
        return member.getFlagValue(Flags.ADMIN);
    }

    /**
     * Asserts that the given player is an admin of the specified dominion.
     * Server operators are allowed to bypass this check.
     *
     * @param associatedPlayer the player to check
     * @param dominion         the dominion to check admin status of
     * @throws DominionException if the player is not an admin of the dominion
     */
    public static void assertDominionAdmin(@NotNull Player associatedPlayer, @NotNull DominionDTO dominion) throws DominionException {
        if (checkDominionAdmin(associatedPlayer, dominion)) {
            return;
        }
        throw new DominionException(Language.assertsText.notAdmin, dominion.getName());
    }

    public static void assertDominionAdmin(@NotNull CommandSender sender, @NotNull DominionDTO dominion) throws DominionException {
        if (sender instanceof Player) {
            assertDominionAdmin((Player) sender, dominion);
        }
    }

    /**
     * Asserts that the specified dominion does not intersect with other dominions or the spawn protection area.
     *
     * @param operator the command operator (usually a player)
     * @param dominion the dominion to check for intersections
     * @param domCuboid the cuboid representing the dominion's size
     * @throws DominionException if the dominion intersects with another dominion or the spawn protection area
     */
    public static void assertDominionIntersect(@NotNull CommandSender operator, @NotNull DominionDTO dominion, @NotNull CuboidDTO domCuboid) throws DominionException {
        CuboidDTO cuboid = new CuboidDTO(
                domCuboid.x1() - Configuration.minimumDominionDistance,
                domCuboid.y1() - Configuration.minimumDominionDistance,
                domCuboid.z1() - Configuration.minimumDominionDistance,
                domCuboid.x2() + Configuration.minimumDominionDistance,
                domCuboid.y2() + Configuration.minimumDominionDistance,
                domCuboid.z2() + Configuration.minimumDominionDistance
            );
        List<DominionDTO> dominions = CacheManager.instance.getCache().getDominionCache().getAllDominions();
        for (DominionDTO dom : dominions) {
            if (dom.getId().equals(dominion.getId())) {
                continue;
            }
            if (!dom.getWorldUid().equals(dominion.getWorldUid())) {
                continue;
            }
            if (cuboid.intersectWith(dom.getCuboid())) {
                throw new DominionException(Language.assertsText.intersectWithDom, dominion.getName(), dom.getName());
            }
        }
        if (!(operator instanceof Player associatedPlayer)) {
            return;
        }
        if (bypassLimit(associatedPlayer)) {
            return;
        }
        World world = dominion.getWorld();
        if (world == null) {
            return;
        }
        if (HooksManager.isConflictWithWorldGuard(cuboid, world)) {
            throw new DominionException(Language.assertsText.intersectWithDom, dominion.getName(), "WorldGuard");
        }
        int spawnProtection = Configuration.serverSpawnProtectionRadius;
        if (spawnProtection <= 0) {
            return;
        }
        if (world.getEnvironment() == World.Environment.NORMAL) {
            // only check spawn protection in overworld
            Location spawn = world.getSpawnLocation();
            // CuboidDTO takes (x1, y1, z1, x2, y2, z2); keeping the axes in order matters.
            CuboidDTO spawnCuboid = new CuboidDTO(spawn.getBlockX() - spawnProtection,
                    spawn.getBlockY() - spawnProtection,
                    spawn.getBlockZ() - spawnProtection,
                    spawn.getBlockX() + spawnProtection,
                    spawn.getBlockY() + spawnProtection,
                    spawn.getBlockZ() + spawnProtection);
            if (cuboid.intersectWith(spawnCuboid)) {
                throw new DominionException(Language.assertsText.intersectWithSpawn, dominion.getName());
            }
        }
    }

    /**
     * Refunds money when a dominion is contracted (shrunk).
     * <p>
     * Only chunks that were paid for can be refunded: the master economy switch and the
     * expansion billing switch must both be enabled. Otherwise a free territory would
     * produce currency out of nothing when it is shrunk.
     *
     * @param operator the command sender (usually a player)
     * @param before   the cuboid before contracting
     * @param after    the cuboid after contracting
     * @throws Exception if the refund transaction fails
     */
    public static String assertContractEconomy(@NotNull CommandSender operator,
                                               CuboidDTO before,
                                               CuboidDTO after) throws Exception {
        return refundChunks(operator, before.getChunkCount() - after.getChunkCount(), false);
    }

    /**
     * Refunds money when a dominion is deleted.
     * <p>
     * Only chunks that were paid for can be refunded: the master economy switch and the
     * claim billing switch must both be enabled.
     *
     * @param operator the command sender (usually a player)
     * @param cuboid   the cuboid of the deleted dominion
     * @throws Exception if the refund transaction fails
     */
    public static String assertDeleteEconomy(@NotNull CommandSender operator, @NotNull CuboidDTO cuboid) throws Exception {
        return refundChunks(operator, cuboid.getChunkCount(), true);
    }

    private static String refundChunks(@NotNull CommandSender operator, long chunks, boolean claimRefund) throws Exception {
        if (!(operator instanceof Player associatedPlayer)) {
            // do nothing if command sender is not a player
            return null;
        }
        Limitation.Economy ecoConf = Configuration.getPlayerLimitation(associatedPlayer).economy;
        if (!ecoConf.enable) {
            return null;
        }
        // A territory that was free to claim/expand must never produce a refund.
        if (claimRefund ? !ecoConf.chargeCreate : !ecoConf.chargeExpand) {
            return null;
        }
        if (bypassLimit(associatedPlayer)) {
            return null;
        }
        if (chunks <= 0) {
            return null;
        }
        double refund = chunks * ecoConf.pricePerChunk * ecoConf.refundRate;
        if (!Double.isFinite(refund) || refund <= 0) {
            return null;
        }
        // A deletion refund happens after the territory row is gone, so a rejected deposit can
        // only be recorded for manual settlement instead of aborting a delete that already ran.
        String operationId = EconomyLedger.refund(associatedPlayer,
                claimRefund ? EconomyLedger.Kind.DELETE : EconomyLedger.Kind.CONTRACT,
                chunks, refund, null, claimRefund);
        if (operationId != null) {
            Notification.info(associatedPlayer, Language.assertsText.depositMoney, refund);
        } else {
            Notification.warn(associatedPlayer, Language.assertsText.refundPending, refund);
        }
        return operationId;
    }

    /**
     * Charges the player for a new claim (dominion creation).
     * <p>
     * The cost is the chunk count of the claim multiplied by the configured price per chunk.
     * The amount is shown to the player before the money is withdrawn.
     *
     * @param operator the command sender (usually a player)
     * @param cuboid   the claimed cuboid
     * @throws Exception if the economy plugin is unavailable, the price is invalid or the player cannot pay
     */
    public static String assertClaimEconomy(@NotNull CommandSender operator, @NotNull CuboidDTO cuboid) throws Exception {
        return assertChunkEconomy(operator, 0, cuboid.getChunkCount(), true);
    }

    /**
     * Charges the player for expanding a dominion.
     * <p>
     * The cost is the number of chunks added by the expansion multiplied by the configured
     * price per chunk. The amount is shown to the player before the money is withdrawn.
     *
     * @param operator the command sender (usually a player)
     * @param before   the cuboid before expanding
     * @param after    the cuboid after expanding
     * @throws Exception if the economy plugin is unavailable, the price is invalid or the player cannot pay
     */
    public static String assertExpandEconomy(@NotNull CommandSender operator,
                                             @NotNull CuboidDTO before, @NotNull CuboidDTO after) throws Exception {
        return assertChunkEconomy(operator, before.getChunkCount(), after.getChunkCount(), false);
    }

    private static String assertChunkEconomy(@NotNull CommandSender operator, long beforeChunks, long afterChunks,
                                             boolean claim) throws Exception {
        if (!(operator instanceof Player associatedPlayer)) {
            return null;
        }
        Limitation.Economy ecoConf = Configuration.getPlayerLimitation(associatedPlayer).economy;
        // The master switch decides whether the economy feature exists at all; the two charge
        // switches only select which actions are billed.
        if (!ecoConf.enable) {
            return null;
        }
        if (claim ? !ecoConf.chargeCreate : !ecoConf.chargeExpand) {
            return null;
        }
        if (bypassLimit(associatedPlayer)) {
            return null;
        }
        long chunks = afterChunks - beforeChunks;
        if (chunks <= 0) {
            return null;
        }
        double price = chunks * ecoConf.pricePerChunk;
        if (!Double.isFinite(price) || price <= 0) {
            throw new DominionException(Language.assertsText.invalidPrice, String.valueOf(price));
        }
        Notification.info(associatedPlayer,
                claim ? Language.assertsText.claimCost : Language.assertsText.expandCost, chunks, price);
        return EconomyLedger.charge(associatedPlayer,
                claim ? EconomyLedger.Kind.CLAIM : EconomyLedger.Kind.EXPAND, chunks, price, null);
    }

    /**
     * Asserts that the given group belongs to the specified dominion.
     *
     * @param group    the group to check
     * @param dominion the dominion to check against
     * @throws DominionException if the group does not belong to the specified dominion
     */
    public static void assertGroupBelongDominion(@NotNull GroupDTO group, @NotNull DominionDTO dominion) throws DominionException {
        if (!group.getDomID().equals(dominion.getId())) {
            throw new DominionException(Language.assertsText.groupNotBelongDominion, group.getNamePlain(), dominion.getName());
        }
    }

    /**
     * Asserts that the given member belongs to the specified dominion.
     *
     * @param member   the member to check
     * @param dominion the dominion to check against
     * @throws DominionException if the member does not belong to the specified dominion
     */
    public static void assertMemberBelongDominion(@NotNull MemberDTO member, @NotNull DominionDTO dominion) throws DominionException {
        if (!member.getDomID().equals(dominion.getId())) {
            throw new DominionException(Language.assertsText.memberNotBelongDominion, member.getPlayer().getLastKnownName(), dominion.getName());
        }
    }

    public static void assertDominionManageFlag(@NotNull CommandSender operator, @NotNull DominionDTO dominion, @NotNull PriFlag flag) throws DominionException {
        if (operator instanceof Player associatedPlayer) {
            assertDominionManageFlag(associatedPlayer, dominion, flag);
        }
    }

    public static void assertDominionManageFlag(@NotNull Player associatedPlayer, @NotNull DominionDTO dominion, @NotNull PriFlag flag) throws DominionException {
        if (flag != Flags.RENAME && flag != Flags.RESIZE) {
            throw new DominionException("Invalid flag for dominion management assertion.");
        }
        if (bypassLimit(associatedPlayer)) {
            return;
        }
        boolean isOwner = dominion.getOwner().equals(associatedPlayer.getUniqueId());
        boolean hasPrivilege = checkPrivilegeFlagSilence(dominion, flag, associatedPlayer, null);
        if (!isOwner && !hasPrivilege) {
            String errorMessage = !hasPrivilege ? 
             formatString(Language.assertsText.notOwner, dominion.getName()) :
             formatString(Language.assertsText.noPermission, flag.getDisplayName());
            throw new DominionException(errorMessage);
        }
    }
}
