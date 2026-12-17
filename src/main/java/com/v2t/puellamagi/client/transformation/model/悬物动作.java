package com.v2t.puellamagi.client.transformation.model;

import com.google.gson.JsonObject;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.UseAnim;
import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

/** 持有物品只改变挂点。使用时手势保持，物品独立采样原版挥动和持续使用进度。 */
public record 悬物动作(String anchor, Vector3f rest, Vector3f reach, Vector3f mouth, int color, float period,
                   骨骼动作.动作 gesture) {
    static 悬物动作 parse(JsonObject data) {
        if (data == null) return null;
        var rest = 方块模型.vec(data, "rest");
        var reach = 方块模型.vec(data, "reach");
        float period = data.get("period").getAsFloat();
        if (!rest.isFinite() || !reach.isFinite() || !(period > 0) || !Float.isFinite(period))
            throw new IllegalArgumentException("Invalid suspension track");
        return new 悬物动作(data.get("anchor").getAsString(), rest, reach, 方块模型.vec(data, "mouth"),
                Integer.parseInt(data.get("color").getAsString(), 16), period,
                骨骼动作.parse(data.getAsJsonObject("gesture")));
    }

    /** 短暂的挥动间隔不会反复收手。每个游戏刻推进一次，渲染只读。 */
    static final class 手势 {
        private static final int HOLD_TICKS = 5;
        private float previous, current;
        private int hold;
        private UseAnim animation = UseAnim.NONE;
        private float previousUse, use, elapsed;
        private 操作目标 target, previousTarget;
        private boolean releasing, returning;
        private float travel, previousTravel;

        void aim(操作目标 hit) {
            if (hit == null) {
                returning = true;
                return;
            }
            if (target == null) previousTravel = 1;
            target = hit;
            returning = false;
            travel = 1;
        }

        void update(boolean swing, boolean using, UseAnim type, int ticks) {
            previousTarget = target;
            previousTravel = travel;
            tick(swing || using);
            // 目标消失（如方块碎裂）后继续在世界坐标收丝，手势和物品距离分开回落。
            if (returning) travel = Math.max(0, travel - .20f);
            if ((current == 0 && previous == 0) || (using && type != UseAnim.BRUSH)
                    || (travel == 0 && previousTravel == 0)) target = null;
            previousUse = use;
            releasing = !using;
            if (using) {
                animation = type;
                elapsed = ticks;
                use = Math.min(1, use + .20f);
            } else {
                use = Math.max(0, use - .20f);
                if (previousUse == 0) { animation = UseAnim.NONE; elapsed = 0; }
            }
        }

        帧 frame(boolean left, float age, float swing, float partial) {
            float weight = sample(partial);
            var hit = target;
            if (target != null && previousTarget != null && previousTarget != target)
                hit = new 操作目标(previousTarget.point().lerp(target.point(), partial), target.entity());
            float range = returning ? smooth(Mth.lerp(partial, previousTravel, travel)) : 1;
            float extension = hit == null ? 0 : weight * range;
            return new 帧(left, age, weight, swing, animation, elapsed + (releasing ? 0 : partial),
                    Mth.lerp(partial, previousUse, use), releasing, extension > 0 ? hit : null, extension);
        }

        private void tick(boolean active) {
            previous = current;
            if (active) hold = HOLD_TICKS;
            else if (hold > 0) hold--;
            current = hold > 0 ? Math.min(1, current + 1f / 3) : Math.max(0, current - .16f);
        }

        private float sample(float partial) {
            return smooth(Mth.lerp(partial, previous, current));
        }

        private static float smooth(float t) {
            return t*t*(3-2*t);
        }
    }

    private record 双手(手势 left, 手势 right) {
        双手() { this(new 手势(), new 手势()); }
        手势 get(boolean isLeft) { return isLeft ? left : right; }
    }

    private static final Map<AbstractClientPlayer, 双手> players = new WeakHashMap<>();

    public static void tick(AbstractClientPlayer player) {
        var hands = players.computeIfAbsent(player, ignored -> new 双手());
        for (var hand : InteractionHand.values()) {
            boolean swing = player.swinging && player.swingingArm == hand;
            boolean using = player.isUsingItem() && player.getUsedItemHand() == hand;
            var item = player.getItemInHand(hand);
            var state = hands.get(isLeft(player, hand));
            var type = using ? player.getUseItem().getUseAnimation() : UseAnim.NONE;
            state.update(swing && !item.isEmpty(), using, type, using ? player.getTicksUsingItem() : 0);
            if (!item.isEmpty() && (swing && !using || type == UseAnim.BRUSH))
                state.aim(操作目标.pick(player));
        }
    }

    public static void forget(AbstractClientPlayer player) { players.remove(player); }

    static boolean isLeft(AbstractClientPlayer player, InteractionHand hand) {
        return (player.getMainArm() == HumanoidArm.LEFT) == (hand == InteractionHand.MAIN_HAND);
    }

    record 帧(boolean left, float age, float gesture, float swing, UseAnim use, float elapsed, float intensity,
             boolean releasing, 操作目标 target, float extension) {
        float strike() { return Mth.sin(swing * Mth.PI); }
        float sway(float period) { return Mth.sin(age * Mth.TWO_PI / (20 * period) + (left ? 1.2f : 0)); }
    }

    static 帧 sample(AbstractClientPlayer player, boolean left, float partial) {
        var hands = players.get(player);
        float age = player.tickCount + partial;
        if (hands == null) return new 帧(left, age, 0, 0, UseAnim.NONE, 0, 0, false, null, 0);
        boolean swinging = player.swingingArm != null && isLeft(player, player.swingingArm) == left;
        return hands.get(left).frame(left, age, swinging ? player.getAttackAnim(partial) : 0, partial);
    }

    Vector3f target(帧 frame) {
        var target = new Vector3f(rest).lerp(reach, frame.gesture);
        target.x *= frame.left ? 1 : -1;
        return target;
    }
}
