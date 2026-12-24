package dev.oculifelis.hyphae;

import dev.complicatedtrees.TreeWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

import java.util.Optional;

/**
 * Used on any block of a Complicated Trees tree: that tree joins a web, or starts one when none is in range. A tree already
 * in a web is fed and takes another mating type. Used on any other log a web reaches, it sets that log rotting.
 */
public class SporeItem extends Item {
    public SporeItem(Properties properties) {
        super(properties);
    }

    /** The root of the Complicated Trees tree that owns pos. Empty when Complicated Trees cannot be read. */
    public static Optional<BlockPos> rootOf(ServerLevel level, BlockPos pos) {
        long key = pos.asLong();
        try {
            for (TreeWorld.Tree tree : TreeWorld.of(level).trees()) {
                if (tree.root == key || tree.logs.contains(key) || tree.leaves.contains(key)) return Optional.of(BlockPos.of(tree.root));
            }
        } catch (LinkageError | RuntimeException e) {
            // an unexpected Complicated Trees build: no tree is found here
        }
        return Optional.empty();
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        Player player = context.getPlayer();
        Optional<BlockPos> root = rootOf(level, context.getClickedPos());
        if (root.isEmpty() && Config.rotWood() && Rot.familyFor(level, level.getBlockState(context.getClickedPos())).isPresent()) {
            boolean had = WebGraph.graph(level).site(context.getClickedPos().asLong()) != null;
            Optional<RotSite> site = Rot.startLog(level, context.getClickedPos(), true);
            if (site.isEmpty() || had) {
                if (player != null) player.sendOverlayMessage(Component.translatable(!site.isEmpty() ? "hyphae.spore.already_rotting"
                        : Rot.colonisers(level, context.getClickedPos(), Rot.rules(level)).isEmpty() ? "hyphae.spore.no_web" : "hyphae.spore.full"));
                return InteractionResult.FAIL;
            }
            if (player == null || !player.getAbilities().instabuild) context.getItemInHand().shrink(1);
            if (player != null) player.sendOverlayMessage(Component.translatable("hyphae.spore.rotting"));
            return InteractionResult.SUCCESS;
        }
        if (root.isEmpty()) {
            if (player != null) player.sendOverlayMessage(Component.translatable("hyphae.spore.not_a_tree"));
            return InteractionResult.FAIL;
        }
        boolean was = WebGraph.node(level, root.get().asLong()).isPresent();
        Optional<Web.Node> node = WebGraph.join(level, root.get(), WebGraph.settings(level), true);
        if (node.isEmpty()) {
            if (player != null) player.sendOverlayMessage(Component.translatable("hyphae.spore.refused"));
            return InteractionResult.FAIL;
        }
        if (was) return again(level, context, player, node.get());
        if (player == null || !player.getAbilities().instabuild) context.getItemInHand().shrink(1);
        if (player != null) player.sendOverlayMessage(Component.translatable(node.get().mother() ? "hyphae.spore.started" : "hyphae.spore.joined", node.get().links().size()));
        return InteractionResult.SUCCESS;
    }

    /** A spore on a tree already in a web feeds it and gives it another mating type. */
    private static InteractionResult again(ServerLevel level, UseOnContext context, Player player, Web.Node node) {
        Settings s = WebGraph.settings(level);
        Optional<Identifier> type = Breeding.otherType(level, node.mating(), level.getRandom());
        boolean fed = WebGraph.feed(level, node.root(), s.vigour().spore(), s);
        type.ifPresent(t -> Breeding.setType(level, node.root(), t));
        if (player != null) {
            player.sendOverlayMessage(type.map(t -> Component.translatable("hyphae.spore.retyped", Breeding.typeName(t)))
                    .orElseGet(() -> Component.translatable(fed ? "hyphae.spore.fed" : "hyphae.spore.already")));
        }
        if (type.isEmpty() && !fed) return InteractionResult.FAIL;
        if (player == null || !player.getAbilities().instabuild) context.getItemInHand().shrink(1);
        return InteractionResult.SUCCESS;
    }
}
