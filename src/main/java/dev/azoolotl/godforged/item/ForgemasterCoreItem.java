package dev.azoolotl.godforged.item;

import dev.azoolotl.godforged.gem.Gem;
import dev.azoolotl.godforged.gem.Gems;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.Item;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/** The Forgemaster's Core: the boss's only reward. Right-click to open a menu and pick any one gem. */
public class ForgemasterCoreItem extends Item {
    public ForgemasterCoreItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult use(World world, PlayerEntity user, Hand hand) {
        if (user instanceof ServerPlayerEntity sp) {
            List<Gem> gems = new ArrayList<>(Gems.ALL.values());
            SimpleInventory menu = GemSelectHandler.buildMenu(sp, gems);
            sp.openHandledScreen(new SimpleNamedScreenHandlerFactory(
                    (syncId, inv, player) -> new GemSelectHandler(syncId, inv, menu, gems),
                    Text.literal("Forgemaster's Core - choose your gem")));
        }
        return ActionResult.SUCCESS;
    }
}
