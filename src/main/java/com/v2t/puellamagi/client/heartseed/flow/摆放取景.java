package com.v2t.puellamagi.client.heartseed.flow;

import com.v2t.puellamagi.foundation.client.surface.正交取景;
import com.v2t.puellamagi.foundation.geometry.球形摆放;
import com.v2t.puellamagi.foundation.geometry.球体扫掠;
import com.v2t.puellamagi.foundation.geometry.相对布置;
import com.v2t.puellamagi.foundation.geometry.空间参照;
import com.v2t.puellamagi.foundation.geometry.预览视角;
import com.v2t.puellamagi.system.heartseed.flow.魔力构思;
import com.v2t.puellamagi.system.heartseed.flow.魔力造型;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;

/** 自由拖动保留起笔深度。表面吸附只影响选中结果，不改变拖动坐标系。 */
public final class 摆放取景 {
    private final 空间参照 基准;
    private double 范围;
    private final double 单位上限;
    private final double 画幅;
    private 魔力造型 造型;
    private 正交取景 镜头;
    // 指针的原始位置供连续滚轮和拖动积分。已选落点单独保存，避免每帧把吸附结果当成新输入。
    private Vec3 指针;
    private Vec3 已选点;
    private boolean 贴面;
    private Vec3 抓取;
    private boolean 随位置,随方向,视线;

    public 摆放取景(空间参照 物体, 魔力构思 原稿, double 画幅) {
        this.画幅=画幅;
        造型=原稿.造型();
        基准=new 空间参照(Vec3.ZERO,物体.半轴(),0,0);
        var 边=基准.半轴();
        var 关系=原稿.布置().orElseGet(()->new 相对布置(
                基准.记录(new Vec3(边.x+魔力造型.初始半径*1.8,边.y*.45,0)),true,false));
        已选点=关系.落点();
        贴面=关系.贴面();
        指针=关系.目标偏移(基准,造型.半径());
        随位置=关系.随位置();
        随方向=关系.随方向();
        视线=原稿.使用视线();
        单位上限=画幅/(max(边.x,max(边.y,边.z))+魔力造型.初始半径*3);
        镜头=new 正交取景(预览视角.正面,单位上限);
        适配();
    }

    public 魔力造型 造型() {return 造型;}
    public Vec3 支点() {return 结果().目标偏移(基准,造型.半径());}
    public void 设造型(魔力造型 新) {
        if(!新.有效()) return;
        boolean 变径=造型.半径()!=新.半径();
        造型=新;
        if(变径) 指针=支点();
    }

    public void 恢复(相对布置 关系,魔力造型 新) {
        已选点=关系.落点();
        贴面=关系.贴面();
        设造型(新);
        指针=支点();
        适配();
    }

    /** 按下期间镜头比例固定。松开后再让所有控制点和光环回到画幅内。 */
    public void 适配() {
        var 中=支点();
        double 外=中.length()+造型.半径()+造型.展幅();
        for(var 点:造型.截点()) 外=max(外,中.add(点.偏移()).length()+点.半径());
        double 比=min(单位上限,画幅/max(外,1e-6));
        镜头=new 正交取景(镜头.视角(),比);
        范围=画幅-造型.半径()*比;
    }

    public 空间参照 基准() {return 基准;}
    public 正交取景 镜头() {return 镜头;}
    public Vec3 屏幕点() {return 镜头.投影(支点());}
    public double 球半径() {return 造型.半径()*镜头.单位();}
    public boolean 视线() {return 视线;}
    public boolean 随方向() {return 随方向;}
    public boolean 随位置() {return 随位置;}
    public void 随位置(boolean 值) {随位置=值;}
    public void 朝向(boolean 转身, boolean 看向) {
        if (!看向) 随方向=转身;
        视线=看向;
    }

    public double 相对深度() { return 屏幕点().z/范围; }
    public boolean 贴面() { return 贴面; }
    public Vec3 贴面法向() {
        return 球体扫掠.离盒向量(支点(),基准.局部边界()).normalize();
    }
    public 相对布置 结果() {return new 相对布置(已选点,随位置,随方向,贴面);}

    // 拖到轮廓外侧时，从屏幕上可辨认的面心中选最近的一个。端视的面互相遮挡，留给深度控制。
    private Vec3 靠近面心(Vec3 屏) {
        var 边=基准.半轴();
        double 径=造型.半径();
        if(!基准.局部边界().inflate(2*径).contains(指针)) return 指针;
        double 最近=球半径()*球半径();
        var 选中=指针;
        for(var 向:Direction.values()) {
            var 轴=向.getAxis();
            var 法=Vec3.atLowerCornerOf(向.getNormal());
            var 投影=镜头.投影(法);
            double 长方=投影.x*投影.x+投影.y*投影.y;
            if(长方<1e-8 || 屏.x*投影.x+屏.y*投影.y<边.get(轴)*长方) continue;
            var 点=法.scale(边.get(轴)+径);
            var 差=镜头.投影(点).subtract(屏);
            double 距=差.x*差.x+差.y*差.y;
            if(距<最近) {
                最近=距;
                选中=点;
            }
        }
        return 选中;
    }

    private void 放置(Vec3 屏,boolean 自由,boolean 拖动) {
        指针=镜头.还原(屏);
        var 接触=自由 ? java.util.Optional.<Vec3>empty()
                : 球形摆放.选取表面(拖动?靠近面心(屏):指针,造型.半径(),基准.局部边界());
        贴面=接触.isPresent();
        已选点=基准.记录(接触.orElse(指针));
    }

    public void 开始(double x,double y,boolean 自由) {
        var 点=屏幕点();
        boolean 按住球=hypot(x-点.x,y-点.y)<=max(8,球半径());
        抓取=按住球 ? 点.subtract(x,y,0) : new Vec3(0,0,点.z);
        if (!按住球) 拖动(x,y,自由);
    }

    public void 拖动(double x,double y,boolean 自由) {
        if (抓取==null) return;
        var 目标=抓取.add(x,y,0);
        double 最大=sqrt(max(0,范围*范围-目标.z*目标.z));
        double 比=最大/max(1e-8,hypot(目标.x,目标.y));
        放置(比<1 ? 目标.multiply(比,比,1) : 目标,自由,true);
    }

    public void 松开() {
        if (抓取!=null) 指针=结果().目标偏移(基准,造型.半径());
        抓取=null;
    }

    public void 调深(double 步,boolean 自由) {
        var 点=镜头.投影(指针);
        double 最大=sqrt(max(0,范围*范围-点.x*点.x-点.y*点.y));
        double 深=clamp(点.z+步*球半径()/3,-最大,最大);
        放置(new Vec3(点.x,点.y,深),自由,false);
        if(抓取!=null) 抓取=new Vec3(抓取.x,抓取.y,深);
    }

    public void 旋转(double dx,double dy,double 周长) {
        镜头=new 正交取景(镜头.视角().拖动(dx,dy,周长),镜头.单位());
    }
}
