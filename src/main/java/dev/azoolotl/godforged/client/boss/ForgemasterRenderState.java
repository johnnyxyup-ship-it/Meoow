package dev.azoolotl.godforged.client.boss;

import net.minecraft.client.render.entity.state.LivingEntityRenderState;

/** Everything the model needs to animate, copied from the (server-synced) entity once per frame. */
public class ForgemasterRenderState extends LivingEntityRenderState {
    public int phase = 1;
    public int action;
    public int flags;
    public int actionTicks;
    public int state;        // 0 awakening, 1 idle, 2 attack, 3 recover, 4 transition, 5 dying
    public int stateTicks;
}
