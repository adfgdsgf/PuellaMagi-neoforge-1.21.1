package com.v2t.puellamagi.client.transformation.model;

import com.google.gson.JsonObject;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.*;

/** 由模型声明接触球和固定区。每帧在衣料骨的局部空间求解，不修改原始顶点。 */
record 衣料约束(float waist,float free,float spread,float limit,List<接触球> contacts) {
    enum 作用 { press, support, gather }
    record 接触球(String bone,Vector3f center,float radius,作用 mode) {
        接触球(String bone,Vector3f center,float radius) { this(bone,center,radius,作用.press); }
    }

    static 衣料约束 parse(JsonObject data,Map<String,Vector3f> pivots) {
        float waist=data.get("waist").getAsFloat(),free=data.get("free").getAsFloat();
        float spread=data.get("spread").getAsFloat(),limit=data.get("limit").getAsFloat();
        var items=data.getAsJsonArray("contacts");
        if (!(waist>free && spread>0 && limit>0) || items.size()>32)
            throw new IllegalArgumentException("Invalid cloth constraints");
        var contacts=new ArrayList<接触球>();
        for (var item:items) {
            var obj=item.getAsJsonObject();
            String bone=方块模型.name(obj.get("bone").getAsString());
            float radius=obj.get("radius").getAsFloat();
            var pivot=pivots.get(bone);
            if (pivot==null || !(radius>0)) throw new IllegalArgumentException("Invalid cloth contact "+bone);
            var center=new Vector3f(pivot).add(方块模型.vec(obj,"offset"));
            var mode=obj.has("mode")?作用.valueOf(obj.get("mode").getAsString()):作用.press;
            contacts.add(new 接触球(bone,center,radius,mode));
        }
        return new 衣料约束(waist,free,spread,limit,List.copyOf(contacts));
    }

    private static float smooth(float t) {
        t=Math.clamp(t,0,1);
        return t*t*(3-2*t);
    }

    final class 形变 {
        private final 接触球[] local;
        private final Matrix4f inverse;
        private final float sx,sy,sz;
        形变(Matrix4f cloth,Map<String,Matrix4f> matrices,float unit) {
            inverse=new Matrix4f(cloth).invert();
            var scale=cloth.getScale(new Vector3f()).div(unit);
            sx=scale.x; sy=scale.y; sz=scale.z;
            local=new 接触球[contacts.size()];
            for (int i=0;i<local.length;i++) {
                var source=contacts.get(i);
                var pos=matrices.get(source.bone).transformPosition(new Vector3f(source.center));
                local[i]=new 接触球(source.bone,inverse.transformPosition(pos),source.radius,source.mode);
            }
        }

        void apply(Vector3f vertex,Matrix4f cloth,Vector3f scratch) {
            var p=inverse.transformPosition(vertex,scratch);
            if (p.y>=waist) return;
            float x=p.x*sx,z=p.z*sz;
            float distance=(float)Math.sqrt(x*x+z*z);
            if (distance<1e-5f) return;
            float nx=x/distance,nz=z/distance;
            float push=0,support=0,lift=0,flare=0;
            for (int i=0;i<local.length;i++) {
                var contact=local[i];
                var c=contact.center;
                float cx=c.x*sx,cz=c.z*sz;
                float along=nx*cx+nz*cz;
                if (along<=0) continue;
                float dy=(p.y-c.y)*sy,tangent=nz*cx-nx*cz;
                float extent=contact.radius+spread;
                float d2=dy*dy+tangent*tangent;
                if (contact.mode==作用.gather) {
                    // 抓点可沿提起方向移动。只对脱离抓取范围的位移衰减，避免越提越松。
                    var rest = contacts.get(i).center;
                    float pull = (c.y - rest.y) * sy;
                    if (pull <= 0) continue;
                    float dx = (c.x - rest.x) * sx, dz = (c.z - rest.z) * sz;
                    float over = Math.max(0, pull - extent);
                    float grip = smooth(1 - (dx*dx + dz*dz + over*over) / (extent*extent));
                    float fold = smooth(1 - tangent*tangent / (extent*extent));
                    float weight = grip * fold;
                    lift = Math.max(lift, Math.min(extent, pull) * weight);
                    // 径向位移沿同一束褶传至下摆；手松开时不再拖动布料。
                    float outward = nx * dx + nz * dz;
                    flare = Math.max(flare, Math.min(outward, pull) * weight);
                    continue;
                }
                if (d2>=extent*extent) continue;
                if (contact.mode==作用.support) {
                    // 从内侧撑开布料，半径之外的边缘仅作平滑衰减。
                    float depth=along+contact.radius-distance;
                    support=Math.max(support,Math.min(limit,depth)*smooth(1-d2/(extent*extent)));
                    continue;
                }
                float depth=distance-along+contact.radius;
                if (depth<=0) continue;
                float influence=smooth(1-d2/(extent*extent))*smooth(along/limit);
                push=Math.max(push,Math.min(limit,depth*.89f)*influence);
            }
            if (push<=0 && lift<=0 && support<=0) return;
            float weight=smooth((waist-p.y)/(waist-free))*smooth(distance/limit);
            float radial=(Math.max(support,flare)-push)*weight;
            p.x+=nx*radial/sx;
            p.z+=nz*radial/sz;
            p.y+=(lift+.16f*push)*weight/sy;
            cloth.transformPosition(p,vertex);
        }
    }

    形变 solve(Matrix4f cloth,Map<String,Matrix4f> matrices,float unit) {
        return Math.abs(cloth.determinant3x3())<1e-8f?null:new 形变(cloth,matrices,unit);
    }
}
