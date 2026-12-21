// 文件路径: src/main/java/com/v2t/puellamagi/core/network/模组网络.java

package com.v2t.puellamagi.core.network;

import com.v2t.puellamagi.core.network.packets.c2s.*;
import com.v2t.puellamagi.core.network.packets.s2c.*;
import com.v2t.puellamagi.常量;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class 模组网络 {
    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(常量.网络协议版本);

        // ==================== C2S 包 ====================
        registrar.playToServer(变身请求包.TYPE,
                StreamCodec.ofMember(变身请求包::encode, 变身请求包::decode), 变身请求包::handle);

        registrar.playToServer(光幕编辑包.TYPE, 光幕编辑包.编码, 光幕编辑包::handle);
        registrar.playToServer(试样操纵包.TYPE, 试样操纵包.编码, 试样操纵包::handle);
        registrar.playToServer(魔力调色包.TYPE, 魔力调色包.编码, 魔力调色包::接收);
        registrar.playToServer(放出方案包.TYPE, 放出方案包.CODEC, 放出方案包::handle);
        registrar.playToServer(强化方案包.TYPE, 强化方案包.CODEC, 强化方案包::handle);
        registrar.playToServer(临场塑造包.TYPE, 临场塑造包.编码, 临场塑造包::接收);
        registrar.playToServer(魔力作品包.TYPE, 魔力作品包.CODEC, 魔力作品包::handle);
        registrar.playToServer(飞行调配包.TYPE, 飞行调配包.CODEC, 飞行调配包::handle);
        registrar.playToServer(丝线开发包.TYPE,
                StreamCodec.ofMember(丝线开发包::encode, 丝线开发包::decode), 丝线开发包::handle);
        registrar.playToServer(环绕方案包.TYPE,
                StreamCodec.ofMember(环绕方案包::encode, 环绕方案包::decode), 环绕方案包::handle);
        registrar.playToServer(技能交互请求包.TYPE,
                StreamCodec.ofMember(技能交互请求包::encode, 技能交互请求包::decode), 技能交互请求包::handle);

        registrar.playToServer(技能按下请求包.TYPE,
                StreamCodec.ofMember(技能按下请求包::encode, 技能按下请求包::decode), 技能按下请求包::handle);

        registrar.playToServer(武器交换请求包.TYPE,
                StreamCodec.ofMember(武器交换请求包::encode, 武器交换请求包::decode), 武器交换请求包::handle);
        registrar.playToServer(面板技能请求包.TYPE,
                StreamCodec.ofMember(面板技能请求包::encode, 面板技能请求包::decode), 面板技能请求包::handle);

        registrar.playToServer(技能松开请求包.TYPE,
                StreamCodec.ofMember(技能松开请求包::encode, 技能松开请求包::decode), 技能松开请求包::handle);

        registrar.playToServer(预设切换请求包.TYPE,
                StreamCodec.ofMember(预设切换请求包::encode, 预设切换请求包::decode), 预设切换请求包::handle);

        registrar.playToServer(布局更新请求包.TYPE,
                StreamCodec.ofMember(布局更新请求包::encode, 布局更新请求包::decode), 布局更新请求包::handle);

        registrar.playToServer(槽位配置请求包.TYPE,
                StreamCodec.ofMember(槽位配置请求包::encode, 槽位配置请求包::decode), 槽位配置请求包::handle);

        registrar.playToServer(预设管理请求包.TYPE,
                StreamCodec.ofMember(预设管理请求包::encode, 预设管理请求包::decode), 预设管理请求包::handle);

        registrar.playToServer(掉落物拾取请求包.TYPE,
                StreamCodec.ofMember(掉落物拾取请求包::encode, 掉落物拾取请求包::decode), 掉落物拾取请求包::handle);

        registrar.playToServer(投射物拾取请求包.TYPE,
                StreamCodec.ofMember(投射物拾取请求包::encode, 投射物拾取请求包::decode), 投射物拾取请求包::handle);

        registrar.playToServer(灵魂宝石损坏请求包.TYPE,
                StreamCodec.ofMember(灵魂宝石损坏请求包::encode, 灵魂宝石损坏请求包::decode), 灵魂宝石损坏请求包::handle);

        registrar.playToServer(创造模式删除绑定物品包.TYPE,
                StreamCodec.ofMember(创造模式删除绑定物品包::encode, 创造模式删除绑定物品包::decode), 创造模式删除绑定物品包::handle);

        registrar.playToServer(搜身请求包.TYPE,
                StreamCodec.ofMember(搜身请求包::encode, 搜身请求包::decode), 搜身请求包::handle);

        registrar.playToServer(搜身翻页请求包.TYPE,
                StreamCodec.ofMember(搜身翻页请求包::encode, 搜身翻页请求包::decode), 搜身翻页请求包::handle);

        registrar.playToServer(队伍操作请求包.TYPE,
                StreamCodec.ofMember(队伍操作请求包::encode, 队伍操作请求包::decode), 队伍操作请求包::handle);

        registrar.playToServer(队伍邀请请求包.TYPE,
                StreamCodec.ofMember(队伍邀请请求包::encode, 队伍邀请请求包::decode), 队伍邀请请求包::handle);

        registrar.playToServer(队伍邀请响应包.TYPE,
                StreamCodec.ofMember(队伍邀请响应包::encode, 队伍邀请响应包::decode), 队伍邀请响应包::handle);

        registrar.playToServer(录制输入上报包.TYPE,
                StreamCodec.ofMember(录制输入上报包::encode, 录制输入上报包::decode), 录制输入上报包::handle);

        registrar.playToServer(按键状态上报包.TYPE,
                StreamCodec.ofMember(按键状态上报包::encode, 按键状态上报包::decode), 按键状态上报包::handle);

        registrar.playToServer(划动请求包.TYPE,
                StreamCodec.ofMember(划动请求包::encode, 划动请求包::decode), 划动请求包::handle);

        registrar.playToServer(残肢物化请求包.TYPE,
                StreamCodec.ofMember(残肢物化请求包::encode, 残肢物化请求包::decode), 残肢物化请求包::handle);


        // ==================== S2C 包 ====================
        registrar.playToClient(丝线断裂包.TYPE,
                StreamCodec.ofMember(丝线断裂包::encode, 丝线断裂包::decode), 丝线断裂包::handle);
        registrar.playToClient(造物显现包.TYPE, 造物显现包.编码, 造物显现包::接收);
        registrar.playToClient(受力显现包.TYPE, 受力显现包.编码, 受力显现包::接收);
        registrar.playToClient(魔力回声包.TYPE, 魔力回声包.编码, 魔力回声包::接收);
        registrar.playToClient(魔力回馈包.TYPE,
                StreamCodec.ofMember(魔力回馈包::encode, 魔力回馈包::decode), 魔力回馈包::handle);
        registrar.playToClient(放出流光包.TYPE,
                StreamCodec.ofMember(放出流光包::encode, 放出流光包::decode), 放出流光包::handle);
        registrar.playToClient(魔力弹事件包.TYPE,
                StreamCodec.ofMember(魔力弹事件包::encode, 魔力弹事件包::decode), 魔力弹事件包::handle);

        registrar.playToClient(变身同步包.TYPE,
                StreamCodec.ofMember(变身同步包::encode, 变身同步包::decode), 变身同步包::handle);

        registrar.playToClient(契约能力同步包.TYPE,
                StreamCodec.ofMember(契约能力同步包::encode, 契约能力同步包::decode), 契约能力同步包::handle);

        registrar.playToClient(技能能力同步包.TYPE,
                StreamCodec.ofMember(技能能力同步包::encode, 技能能力同步包::decode), 技能能力同步包::handle);

        // 技能"开启中"状态：服务端权威状态的客户端镜像，供技能栏开启反馈/蓄力判断读取
        registrar.playToClient(技能开启状态同步包.TYPE,
                StreamCodec.ofMember(技能开启状态同步包::encode, 技能开启状态同步包::decode), 技能开启状态同步包::handle);

        registrar.playToClient(时停状态同步包.TYPE,
                StreamCodec.ofMember(时停状态同步包::encode, 时停状态同步包::decode), 时停状态同步包::handle);

        // 时删命运虚影：只发真实线观察者（时删者），载命运身帧 + 命运方块分歧
        registrar.playToClient(命运虚影同步包.TYPE,
                StreamCodec.ofMember(命运虚影同步包::encode, 命运虚影同步包::decode), 命运虚影同步包::handle);

        registrar.playToClient(假死状态同步包.TYPE,
                StreamCodec.ofMember(假死状态同步包::encode, 假死状态同步包::decode), 假死状态同步包::handle);

        registrar.playToClient(队伍数据同步包.TYPE,
                StreamCodec.ofMember(队伍数据同步包::encode, 队伍数据同步包::decode), 队伍数据同步包::handle);

        registrar.playToServer(配置请求包.TYPE,
                StreamCodec.ofMember(配置请求包::encode, 配置请求包::decode), 配置请求包::handle);
        registrar.playToClient(配置响应包.TYPE,
                StreamCodec.ofMember(配置响应包::encode, 配置响应包::decode), 配置响应包::handle);

        registrar.playToClient(玩家设置同步包.TYPE,
                StreamCodec.ofMember(玩家设置同步包::encode, 玩家设置同步包::decode), 玩家设置同步包::handle);

        registrar.playToServer(玩家设置更新包.TYPE,
                StreamCodec.ofMember(玩家设置更新包::encode, 玩家设置更新包::decode), 玩家设置更新包::handle);

        // 屏障接触涟漪：自绘环形特效的触发事件（不带时刻，客户端收包打戳）
        registrar.playToClient(屏障波纹包.TYPE,
                StreamCodec.ofMember(屏障波纹包::encode, 屏障波纹包::decode), 屏障波纹包::handle);

        registrar.playToClient(队伍邀请通知包.TYPE,
                StreamCodec.ofMember(队伍邀请通知包::encode, 队伍邀请通知包::decode), 队伍邀请通知包::handle);

        registrar.playToClient(队伍成员更新包.TYPE,
                StreamCodec.ofMember(队伍成员更新包::encode, 队伍成员更新包::decode), 队伍成员更新包::handle);

        registrar.playToClient(队友位置同步包.TYPE,
                StreamCodec.ofMember(队友位置同步包::encode, 队友位置同步包::decode), 队友位置同步包::handle);

        registrar.playToClient(灾厄标记同步包.TYPE,
                StreamCodec.ofMember(灾厄标记同步包::encode, 灾厄标记同步包::decode), 灾厄标记同步包::handle);

        // 通用资源（魔力值等）：只发给本人，资源余额属私人信息
        registrar.playToClient(资源同步包.TYPE,
                StreamCodec.ofMember(资源同步包::encode, 资源同步包::decode), 资源同步包::handle);

        registrar.playToClient(复刻帧同步包.TYPE,
                StreamCodec.ofMember(复刻帧同步包::encode, 复刻帧同步包::decode), 复刻帧同步包::handle);

        registrar.playToClient(录制状态通知包.TYPE,
                StreamCodec.ofMember(录制状态通知包::encode, 录制状态通知包::decode), 录制状态通知包::handle);

        registrar.playToClient(方块批量更新包.TYPE,
                StreamCodec.ofMember(方块批量更新包::encode, 方块批量更新包::decode), 方块批量更新包::handle);

        registrar.playToClient(背包同步包.TYPE,
                StreamCodec.ofMember(背包同步包::encode, 背包同步包::decode), 背包同步包::handle);

        registrar.playToClient(时删方块忽略包.TYPE,
                StreamCodec.ofMember(时删方块忽略包::encode, 时删方块忽略包::decode), 时删方块忽略包::handle);

        // 死亡抑制结论：发给追踪者和本人（倒地/泛红是所有人都看得见的表现）
        registrar.playToClient(死亡抑制同步包.TYPE,
                StreamCodec.ofMember(死亡抑制同步包::encode, 死亡抑制同步包::decode), 死亡抑制同步包::handle);

        // 力场护盾·连续状态：耐久度，发给追踪者和本人（所有人可见）。
        // 会被按间隔补发，故只装幂等的量。
        registrar.playToClient(护盾状态同步包.TYPE,
                StreamCodec.ofMember(护盾状态同步包::encode, 护盾状态同步包::decode), 护盾状态同步包::handle);

        // 力场护盾·离散事件：一次受击一个脉冲，绝不补发。
        // 与状态包分成两个包而非合并成一个"状态+事件"包，是因为补发状态包会让
        // 里面的事件被重复触发一次；判据见 护盾受击包 类注释。
        registrar.playToClient(护盾受击包.TYPE,
                StreamCodec.ofMember(护盾受击包::encode, 护盾受击包::decode), 护盾受击包::handle);

        // 力场护盾·崩解事件：耐久耗尽，整面盾从落点开始逐格瓦解。
        // 单独一个包而非塞进状态包，除了"补发会重播事件"这条通用判据，还有个时序原因：
        // 崩解时护盾同时失效，状态包会发"已关闭"而客户端据此清掉护盾缓存——
        // 动画若依附在护盾状态上会在播放前一瞬被连带清掉。详见 护盾崩解包 类注释。
        registrar.playToClient(护盾崩解包.TYPE,
                StreamCodec.ofMember(护盾崩解包::encode, 护盾崩解包::decode), 护盾崩解包::handle);

        // 通用受控投射物：告知客户端"这发被接管了/放开了"。
        // 这个包不是锦上添花——客户端不知道投射物被冻住时会照常自行模拟，
        // 画面上就是"飞出去→被拽回→再飞出去"，服务端修得再对也没用。
        // 内容幂等（只有一个布尔），故可按间隔重播给中途进入视野的玩家。
        registrar.playToClient(受控投射物同步包.TYPE,
                StreamCodec.ofMember(受控投射物同步包::encode, 受控投射物同步包::decode), 受控投射物同步包::handle);

        // 通用肢体破坏系统（重建）：推送实体完整残缺数据给跟踪客户端
        registrar.playToClient(残缺数据同步包.TYPE,
                StreamCodec.ofMember(残缺数据同步包::encode, 残缺数据同步包::decode), 残缺数据同步包::handle);
        registrar.playToClient(切割死亡确认包.TYPE,
                StreamCodec.ofMember(切割死亡确认包::encode, 切割死亡确认包::decode), 切割死亡确认包::handle);

        // ==================== 结界（kekkai）====================
        //
        // 结界的包不放在 packets/s2c 与 packets/c2s 下，而是留在 kekkai/net：
        // 该系统被设计为可整包摘出（见 kekkai/package-info），若把包散进公共目录，
        // 摘的时候就得逐个文件挑。此处只是登记，不构成耦合。
        //
        // NeoForge 通过各包的资源 ID 区分消息。
        注册结界包(registrar);

        registrar.playToServer(探索新解法请求包.TYPE,
                StreamCodec.ofMember(探索新解法请求包::encode, 探索新解法请求包::decode), 探索新解法请求包::handle);
        registrar.playToServer(适应出力请求包.TYPE,
                StreamCodec.ofMember(适应出力请求包::encode, 适应出力请求包::decode), 适应出力请求包::handle);
        registrar.playToServer(适应界面请求包.TYPE,
                StreamCodec.ofMember(适应界面请求包::encode, 适应界面请求包::decode), 适应界面请求包::handle);
        registrar.playToClient(火焰遮罩状态包.TYPE,
                StreamCodec.ofMember(火焰遮罩状态包::encode, 火焰遮罩状态包::decode), 火焰遮罩状态包::handle);
        registrar.playToClient(法轮旋转包.TYPE,
                StreamCodec.ofMember(法轮旋转包::encode, 法轮旋转包::decode), 法轮旋转包::handle);
        registrar.playToClient(法轮状态包.TYPE,
                StreamCodec.ofMember(法轮状态包::encode, 法轮状态包::decode), 法轮状态包::handle);
        registrar.playToClient(适应界面同步包.TYPE,
                StreamCodec.ofMember(适应界面同步包::encode, 适应界面同步包::decode), 适应界面同步包::handle);
    }

    /**
     * 登记结界系统的全部网络包。
     *
     * <p>单独一个方法而不是平铺在 {@link #register} 里：结界共 9 个包，
     * 平铺会让本已很长的注册方法更难扫读，而它们在生命周期上是一组
     * （要么整套在，要么整套不在）。</p>
     */
    private static void 注册结界包(net.neoforged.neoforge.network.registration.PayloadRegistrar registrar) {
        // ---- 无缝切换三步握手 ----
        // ① 预热：请客户端建好目标维度的 ClientLevel（不切过去）
        registrar.playToClient(com.v2t.puellamagi.kekkai.net.世界预热包.TYPE,
                StreamCodec.ofMember(com.v2t.puellamagi.kekkai.net.世界预热包::encode, com.v2t.puellamagi.kekkai.net.世界预热包::decode), com.v2t.puellamagi.kekkai.net.世界预热包::handle);

        // ① 区块：把目标维度的区块推过去（原版区块包 + 维度标签）
        registrar.playToClient(com.v2t.puellamagi.kekkai.net.跨维度区块包.TYPE,
                StreamCodec.ofMember(com.v2t.puellamagi.kekkai.net.跨维度区块包::encode, com.v2t.puellamagi.kekkai.net.跨维度区块包::decode), com.v2t.puellamagi.kekkai.net.跨维度区块包::handle);

        // ② 询问：区块收齐了吗（带序号，用于丢弃过期答复）
        registrar.playToClient(com.v2t.puellamagi.kekkai.net.就绪询问包.TYPE,
                StreamCodec.ofMember(com.v2t.puellamagi.kekkai.net.就绪询问包::encode, com.v2t.puellamagi.kekkai.net.就绪询问包::decode), com.v2t.puellamagi.kekkai.net.就绪询问包::handle);

        // ② 回报（C2S）：收齐了
        registrar.playToServer(com.v2t.puellamagi.kekkai.net.区块就绪回报包.TYPE,
                StreamCodec.ofMember(com.v2t.puellamagi.kekkai.net.区块就绪回报包::encode, com.v2t.puellamagi.kekkai.net.区块就绪回报包::decode), com.v2t.puellamagi.kekkai.net.区块就绪回报包::handle);

        // ③ 切换：换指针。本包是原版 ClientboundRespawnPacket 的替代品，
        // 也是"看不见加载地形"这个卖点的落点。
        registrar.playToClient(com.v2t.puellamagi.kekkai.net.无缝切换包.TYPE,
                StreamCodec.ofMember(com.v2t.puellamagi.kekkai.net.无缝切换包::encode, com.v2t.puellamagi.kekkai.net.无缝切换包::decode), com.v2t.puellamagi.kekkai.net.无缝切换包::handle);

        // ---- 结界状态 ----
        // 同步：全量重发而非增量（结界状态变化次数是个位数，见包类注释）
        registrar.playToClient(com.v2t.puellamagi.kekkai.net.结界同步包.TYPE,
                StreamCodec.ofMember(com.v2t.puellamagi.kekkai.net.结界同步包::encode, com.v2t.puellamagi.kekkai.net.结界同步包::decode), com.v2t.puellamagi.kekkai.net.结界同步包::handle);

        // 移除：结界已回收，清客户端缓存
        registrar.playToClient(com.v2t.puellamagi.kekkai.net.结界移除包.TYPE,
                StreamCodec.ofMember(com.v2t.puellamagi.kekkai.net.结界移除包::encode, com.v2t.puellamagi.kekkai.net.结界移除包::decode), com.v2t.puellamagi.kekkai.net.结界移除包::handle);

        // 归属：只发本人的"我在哪个结界里"。与同步包分开的理由见其类注释
        // （成员名单属私人信息，不该随广播下发）。
        registrar.playToClient(com.v2t.puellamagi.kekkai.net.结界归属包.TYPE,
                StreamCodec.ofMember(com.v2t.puellamagi.kekkai.net.结界归属包::encode, com.v2t.puellamagi.kekkai.net.结界归属包::decode), com.v2t.puellamagi.kekkai.net.结界归属包::handle);

        // ---- 客户端预测穿越（C2S）----
        // 穿越上报：客户端每帧自己判定撞面并已当帧切了世界，事后把那一段位移告知服务端。
        //
        // 之所以由客户端做判定、服务端事后校验（而不是反过来），是因为"看到的世界"必须
        // 和"所在的世界"在同一帧一致；等服务端回包的那一个 RTT 里，摄像机已经在盒子里、
        // 而客户端还在按宿主世界画，那段真空期就是肉眼可见的"闪回"。
        // 这和原版移动的权威模型是同一套：客户端先动，服务端事后否决。
        registrar.playToServer(com.v2t.puellamagi.kekkai.net.穿越上报包.TYPE,
                StreamCodec.ofMember(com.v2t.puellamagi.kekkai.net.穿越上报包::encode, com.v2t.puellamagi.kekkai.net.穿越上报包::decode), com.v2t.puellamagi.kekkai.net.穿越上报包::handle);

    }

}
