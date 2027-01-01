package dev.azoolotl.godforged.client.boss;

import dev.azoolotl.godforged.GodForged;
import dev.azoolotl.godforged.entity.boss.LastShogunEntity;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.util.Identifier;

/** First pass: a vanilla biped (player layout) with a custom 64x64 armour skin. A bespoke multi-cuboid model can replace it later. */
public class LastShogunRenderer extends BipedEntityRenderer<LastShogunEntity, BipedEntityRenderState, BipedEntityModel<BipedEntityRenderState>> {
    private static final Identifier TEXTURE = GodForged.id("textures/entity/last_shogun.png");

    public LastShogunRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER)), 0.6f);
    }

    @Override
    public BipedEntityRenderState createRenderState() {
        return new BipedEntityRenderState();
    }

    @Override
    public Identifier getTexture(BipedEntityRenderState state) {
        return TEXTURE;
    }
}
