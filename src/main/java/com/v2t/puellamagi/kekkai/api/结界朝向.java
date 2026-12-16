// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/api/结界朝向.java

package com.v2t.puellamagi.kekkai.api;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;

/**
 * 「内容的正面朝哪」这件事的唯一定义处——内容坐标与格局部坐标之间的旋转。
 *
 * <h2>它解决的需求</h2>
 * 「我不管进去之前朝着哪，进去之后标志性建筑一定在我要它出现的方向上。」
 *
 * <p>做法是：内容作者一律<b>按面朝南（+Z）</b>摆放（见 {@code I结界内容} 的坐标约定），
 * 展开时记下施法者的水平朝向，生成区块时把局部坐标<b>反向</b>旋转回内容坐标去问方块。
 * 于是同一份内容能以四个朝向出现，而作者只写一遍。</p>
 *
 * <h2>为什么只有四档，而不是任意角度</h2>
 * 方块是轴对齐的。MC 的 {@link Rotation} 只有 0/90/180/270 四个值，
 * 没有任何办法把一座建筑转 37°——转了之后每个方块该放在哪里根本无解。
 *
 * <p>所以「朝向」被拆成了两件不同的事，需求里通常只需要前者：</p>
 * <ul>
 *   <li><b>建筑在我正前方</b> = 位置偏移，任意角度都能做（把内容摆在 +Z 上，
 *       再吸附到最近的 90°，偏差最多 45°，而人眼对「正前方」的容差远大于此）。</li>
 *   <li><b>建筑正面正对着我</b> = 方块朝向，只有四档，必须吸附。</li>
 * </ul>
 *
 * <h2>为什么不转玩家视角来代替</h2>
 * {@code 结界坐标系} 是纯平移，注释里写明了理由：换维度那一瞬若视角被扭，
 * 主观上等于「被人扭了一下脖子」。更要紧的是走进窗口面那条路径——
 * 人正往前走，视角突然转 90° 而位移方向没转，会当场失去控制感。
 *
 * <p>故视角永不旋转，「方向感」由内容跟着施法者转来满足。</p>
 */
public final class 结界朝向 {

    private 结界朝向() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /** 内容作者约定的正面。改它等于让所有已有内容集体转向，故写死在此。 */
    public static final Direction 标准正面 = Direction.SOUTH;

    /**
     * 把任意水平视角（yRot，度）吸附到最近的四个基本方向之一。
     *
     * <p>直接用原版的 {@code Direction#fromYRot}：那是「玩家正面朝哪」的
     * 唯一权威换算，自己写一遍角度区间判断只会在边界上与原版差一点，
     * 而那种差异表现为「有时候建筑在左前方而不是正前方」。</p>
     */
    public static Direction 由视角(float yRot) {
        return Direction.fromYRot(yRot);
    }

    /**
     * 内容 → 局部 的旋转量。
     *
     * <p>即「把按标准正面摆好的内容，转到 {@code 正面} 去」需要转多少。</p>
     *
     * <h3>推导</h3>
     * {@link Rotation#CLOCKWISE_90} 从上往下看是 北→东→南→西→北。
     * 标准正面是南，故：南→南 = 不转，南→西 = 顺 90°，南→北 = 180°，南→东 = 逆 90°。
     *
     * <p>非水平方向（上/下）不该出现在这里；真出现了按不转处理，
     * 而不是抛异常——一个朝向数据异常不值得让整个区块生成失败，
     * 后果只是内容没转，肉眼可见且无害。</p>
     */
    public static Rotation 求旋转(Direction 正面) {
        return switch (正面) {
            case SOUTH -> Rotation.NONE;
            case WEST -> Rotation.CLOCKWISE_90;
            case NORTH -> Rotation.CLOCKWISE_180;
            case EAST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    /**
     * 局部 X → 内容 X（<b>反</b>向旋转）。
     *
     * <h3>为什么是反向</h3>
     * 生成器手里拿着的是「世界里这一格坐标」，要问的是「内容在这个位置放了什么」。
     * 内容是被<b>正向</b>转过去的，所以查询必须反着转回来。
     * 写成正向会得到一个镜像加转向的地形，且症状很隐蔽——
     * 对称的内容看起来完全正常，只有不对称的建筑才暴露。
     *
     * <p>四个分支由 {@link #求旋转} 的对应关系逐一取逆：</p>
     * <ul>
     *   <li>南（不转）：{@code 内容 = 局部}</li>
     *   <li>西（顺 90°：{@code lx=-cz, lz=cx}）：{@code cx=lz, cz=-lx}</li>
     *   <li>北（180°）：{@code cx=-lx, cz=-lz}</li>
     *   <li>东（逆 90°：{@code lx=cz, lz=-cx}）：{@code cx=-lz, cz=lx}</li>
     * </ul>
     */
    public static int 局部到内容X(int 局部X, int 局部Z, Direction 正面) {
        return switch (正面) {
            case SOUTH -> 局部X;
            case WEST -> 局部Z;
            case NORTH -> -局部X;
            case EAST -> -局部Z;
            default -> 局部X;
        };
    }

    /** 局部 Z → 内容 Z（反向旋转）。推导见 {@link #局部到内容X}。 */
    public static int 局部到内容Z(int 局部X, int 局部Z, Direction 正面) {
        return switch (正面) {
            case SOUTH -> 局部Z;
            case WEST -> -局部X;
            case NORTH -> -局部Z;
            case EAST -> 局部X;
            default -> 局部Z;
        };
    }
}
