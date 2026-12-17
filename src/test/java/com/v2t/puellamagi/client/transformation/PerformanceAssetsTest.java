package com.v2t.puellamagi.client.transformation;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.v2t.puellamagi.system.transformation.变身演出;
import org.junit.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;
import static org.junit.Assert.*;

public class PerformanceAssetsTest {
    private JsonObject load(String path) throws Exception {
        try (var stream=getClass().getResourceAsStream("/assets/puellamagi/"+path)) {
            assertNotNull(path,stream);
            return JsonParser.parseReader(new InputStreamReader(stream,StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test public void 动作时长与目标骨架一致() throws Exception {
        var model=方块模型.bake(load("geo/portrait.geo.json"),变身演出.内置);
        var names=model.bones.stream().map(角色骨架.骨::name).collect(Collectors.toSet());
        for (String phase:new String[]{"before","after"}) {
            String name="hourglass_"+phase;
            var clip=load("transformation/"+name+".animation.json").getAsJsonObject("animations").getAsJsonObject(name);
            assertEquals(变身演出.动画.normal.ticks,clip.get("animation_length").getAsFloat()*20,.001);
            if (phase.equals("after")) assertTrue(names.containsAll(clip.getAsJsonObject("bones").keySet()));
        }
    }

    @Test public void 撩发时闭眼发束散开后睁眼并收势() throws Exception {
        var tracks=load("transformation/hourglass_after.animation.json").getAsJsonObject("animations")
                .getAsJsonObject("hourglass_after").getAsJsonObject("bones");
        var eyes=tracks.getAsJsonObject("Eyelid").getAsJsonObject("scale");
        var hair=tracks.getAsJsonObject("SweptHair").getAsJsonObject("rotation");
        assertEquals(0,eyes.getAsJsonArray("9.35").get(1).getAsFloat(),.001);
        assertEquals(1,eyes.getAsJsonArray("9.75").get(1).getAsFloat(),.001);
        assertTrue(Math.abs(hair.getAsJsonArray("9.75").get(2).getAsFloat())>20);
        assertEquals(0,hair.getAsJsonArray("10.5").get(2).getAsFloat(),.001);
    }

    @Test public void 后发根随头转动且发尾保留独立动作() throws Exception {
        var model=方块模型.bake(load("geo/portrait.geo.json"),变身演出.内置);
        var bones=model.bones.stream().collect(Collectors.toMap(角色骨架.骨::name,b->b));
        var neck=bones.get("Head").pivot();
        var head=new org.joml.Matrix4f().translate(neck).rotateYXZ(1.1f,-1.45f,0)
                .translate(-neck.x,-neck.y,-neck.z);
        var swing=new org.joml.Matrix4f().rotationZ(.4f);
        for (String name:java.util.List.of("LongHair","SweptHair")) {
            boolean root=false,tail=false,transition=false;
            for (var face:bones.get(name).faces()) for (var point:face.points()) {
                var output=new org.joml.Vector3f();
                point.transform(swing,head,output,new org.joml.Vector3f());
                if (point.pos().y>=neck.y) {
                    root=true;
                    assertEquals(head.transformPosition(new org.joml.Vector3f(point.pos())),output);
                } else if (point.weight()==0) {
                    tail=true;
                    assertEquals(swing.transformPosition(new org.joml.Vector3f(point.pos())),output);
                } else transition=true;
            }
            assertTrue(name,root && tail && transition);
        }
    }

    @Test public void 独立双臂和腕表挂点() throws Exception {
        var arms=方块模型.bake(load("geo/portrait_arm.geo.json"),变身演出.内置);
        var parts=arms.bones.stream().collect(Collectors.toMap(角色骨架.骨::name,b->b));
        for (var side:java.util.List.of("Left","Right")) {
            assertFalse(parts.get(side+"Arm").faces().isEmpty());
            assertEquals(side+"Arm",parts.get(side+"ForeArm").parent());
            assertEquals(side+"ForeArm",parts.get(side+"HandLocator").parent());
        }
        assertEquals("LeftForeArm",parts.get("Timepiece").parent());
    }

    @Test public void 切镜不跨段插值且环绕方向连续() throws Exception {
        var data=load("transformation/hourglass.json");
        var shots=new 演出镜头(data.get("shots"));
        assertTrue(shots.sample(1.619f)[7]>shots.sample(1.62f)[7]);
        assertTrue(shots.sample(5.7f)[1]>360);
        for (int i=0;i<=变身演出.动画.normal.ticks;i++) {
            var frame=shots.sample(i/20f);
            for (var value:frame) assertTrue(Float.isFinite(value));
            assertTrue(frame[7]>0);
        }
    }

    @Test public void 走跑轨道由模型指定且驱动膝关节() throws Exception {
        var file=load("geo/portrait.geo.json");
        var key=file.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().get("puellamagi:motion").getAsString();
        var gait=玩家姿态.步态.parse(load("transformation/"+key+".animation.json"));
        var model=方块模型.bake(file,变身演出.内置,k->key.equals(k)?gait:null);
        assertSame(gait,model.gait);
        var names=model.bones.stream().map(角色骨架.骨::name).collect(Collectors.toSet());
        for (var clip:java.util.List.of(gait.walk(),gait.run())) {
            assertTrue(clip.duration()>0);
            assertTrue(names.containsAll(clip.tracks().keySet()));
            for (String knee:java.util.List.of("LeftLowerLeg","RightLowerLeg")) {
                var start=clip.sample(knee,"rotation",0);
                assertNotNull(start);
                assertTrue(java.util.stream.IntStream.range(1,16)
                        .anyMatch(i->clip.sample(knee,"rotation",clip.duration()*i/16).distance(start)>1));
            }
        }
    }

    @Test public void 第一人称双臂使用原版宽度() throws Exception {
        var model=方块模型.bake(load("geo/portrait_arm.geo.json"),变身演出.内置);
        for (String arm:java.util.List.of("LeftArm","RightArm")) {
            var bone=model.bones.stream().filter(b->arm.equals(b.name())).findFirst().orElseThrow();
            var width=new java.util.DoubleSummaryStatistics();
            var depth=new java.util.DoubleSummaryStatistics();
            for (var face:bone.faces()) for (var point:face.points()) {
                width.accept(point.pos().x);
                depth.accept(point.pos().z);
            }
            assertEquals(4,width.getMax()-width.getMin(),.001);
            assertEquals(4,depth.getMax()-depth.getMin(),.001);
        }
    }

    @Test public void 消散从当前换装高度单向退去() {
        for (float start:new float[]{12,角色骨架.STAGE+2}) {
            var effect=new 解除余光(变身演出.内置,0,start);
            assertEquals(start,effect.height(0),.001);
            float previous=start;
            for(int i=1;i<=解除余光.DURATION;i++) {
                float cut=effect.height((float)i/解除余光.DURATION);
                assertTrue(cut<=previous);
                previous=cut;
            }
            assertTrue(previous<0);
        }
    }

    @Test public void 步态循环首尾连续并由手腕带动持物点() throws Exception {
        var model=方块模型.bake(load("geo/portrait.geo.json"),变身演出.内置);
        var bones=model.bones.stream().collect(Collectors.toMap(角色骨架.骨::name,b->b));
        var gait=玩家姿态.步态.parse(load("transformation/portrait.animation.json"));
        for (String side:java.util.List.of("Left","Right")) {
            String wrist=side+"Wrist";
            assertEquals(side+"ForeArm",bones.get(wrist).parent());
            assertEquals(wrist,bones.get(side+"HandLocator").parent());
            for (var clip:java.util.List.of(gait.walk(),gait.run())) {
                assertNotNull(clip.sample(wrist,"rotation",0));
                clip.tracks().values().forEach(channels->channels.values().forEach(curve->
                        assertEquals(0,curve.vec(0).distance(curve.vec(clip.duration())),.001)));
            }
        }
    }

    @Test public void 切换走跑不重置步点且重复渲染不推进动作() throws Exception {
        var gait=玩家姿态.步态.parse(load("transformation/portrait.animation.json"));
        var stride=new 玩家姿态.步伐();
        stride.advance(1,1,false,gait);
        float end=stride.position(1);
        stride.advance(2,1,true,gait);
        assertEquals(end,stride.position(0),.0001);
        float mid=stride.position(.5f);
        stride.advance(2,1,true,gait);
        assertEquals(mid,stride.position(.5f),.0001);
        assertTrue(stride.sprint(.5f)>0 && stride.sprint(.5f)<1);
        for(int tick=3;tick<=8;tick++) stride.advance(tick,1,true,gait);
        assertEquals(1,stride.sprint(1),.0001);
    }

    @Test public void 空手指尖舒展且左右握姿独立() throws Exception {
        var model=方块模型.bake(load("geo/portrait.geo.json"),变身演出.内置);
        var bones=model.bones.stream().collect(Collectors.toMap(角色骨架.骨::name,b->b));
        var pose=new 玩家姿态(null,0,玩家姿态.模式.idle);
        for (String side:java.util.List.of("Left","Right")) {
            for (String digit:java.util.List.of("Thumb","Index","Middle","Ring","Little")) {
                var base=bones.get(side+digit);
                var tip=bones.get(side+digit+"Tip");
                assertEquals(side+"Wrist",base.parent());
                assertEquals(base.name(),tip.parent());
                for (var joint:java.util.List.of(base,tip)) {
                    assertEquals(side.equals("Left"),joint.grip().left());
                    assertFalse(joint.faces().isEmpty());
                }
                var open=new org.joml.Matrix4f();
                var grip=new org.joml.Matrix4f();
                for (var joint:java.util.List.of(base,tip)) {
                    pose.apply(joint,open,1,false);
                    pose.apply(joint,grip,1,true);
                }
                var end=new org.joml.Vector3f(tip.pivot()).add(0,-.6f,0);
                assertTrue(open.transformPosition(new org.joml.Vector3f(end)).distance(grip.transformPosition(end))>.25f);
            }
        }
    }

    @Test public void 手指空闲时自然活动且握持时锁定() throws Exception {
        var gait=玩家姿态.步态.parse(load("transformation/portrait.animation.json"));
        var model=方块模型.bake(load("geo/portrait.geo.json"),变身演出.内置);
        for (var joint:model.bones) {
            if (joint.grip()==null) continue;
            for (var clip:java.util.List.of(gait.walk(),gait.run(),gait.ambient())) {
                var curve=clip.tracks().get(joint.name()).get("rotation");
                assertEquals(0,curve.vec(0).distance(curve.vec(clip.duration())),.001);
                assertTrue(joint.name(),java.util.stream.IntStream.range(1,16)
                        .anyMatch(i->curve.vec(0).distance(curve.vec(clip.duration()*i/16))>1));
            }
            var idle=new 玩家姿态(gait,0,玩家姿态.模式.idle);
            var later=new 玩家姿态(gait,27,玩家姿态.模式.idle);
            var run=new 玩家姿态(gait,12,玩家姿态.模式.run);
            var start=new org.joml.Matrix4f();
            var end=new org.joml.Matrix4f();
            idle.apply(joint,start,1,false);
            later.apply(joint,end,1,false);
            assertNotEquals(start,end);
            idle.apply(joint,start.identity(),1,true);
            run.apply(joint,end.identity(),1,true);
            assertEquals(start,end);
        }
    }

    @Test public void 接触只压低局部轮廓且移开后还原() {
        var cloth=new 衣料约束(22,19,2,2,java.util.List.of(
                new 衣料约束.接触球("contact",new org.joml.Vector3f(),1)));
        var m=new org.joml.Matrix4f();
        var hand=new org.joml.Matrix4f().translation(6,18,0);
        var contacts=java.util.Map.of("contact",hand);
        var frame=cloth.solve(m,contacts,1);
        var tmp=new org.joml.Vector3f();
        var vertex=new org.joml.Vector3f(6,18,0);
        frame.apply(vertex,m,tmp);
        assertTrue(vertex.x<6 && vertex.x>=4);
        for (var fixed:java.util.List.of(new org.joml.Vector3f(-6,18,0),
                new org.joml.Vector3f(6,22,0),new org.joml.Vector3f(0,18,-6))) {
            var output=new org.joml.Vector3f(fixed);
            frame.apply(output,m,tmp);
            assertEquals(fixed,output);
        }
        hand.translation(11,18,0);
        vertex.set(6,18,0);
        cloth.solve(m,contacts,1).apply(vertex,m,tmp);
        assertEquals(new org.joml.Vector3f(6,18,0),vertex);
    }

    @Test public void 裙褶随手臂摆动有松有紧() throws Exception {
        var gait=玩家姿态.步态.parse(load("transformation/portrait.animation.json"));
        var model=方块模型.bake(load("geo/portrait.geo.json"),变身演出.内置);
        var skirt=model.bones.stream().filter(b->b.name().equals("Skirt")).findFirst().orElseThrow();
        var tmp=new org.joml.Vector3f();
        var point=new org.joml.Vector3f();
        for (var mode:玩家姿态.模式.values()) {
            var compression=new java.util.DoubleSummaryStatistics();
            float duration=switch(mode) {
                case walk -> gait.walk().duration();
                case run -> gait.run().duration();
                case idle -> gait.ambient().duration();
            };
            for (int i=0;i<48;i++) {
                var pose=new 玩家姿态(gait,duration*20*i/48,mode);
                var matrices=姿态矩阵(model,pose);
                var matrix=matrices.get(skirt.name());
                var frame=skirt.cloth().solve(matrix,matrices,1);
                float max=0;
                for (var face:skirt.faces()) for (var v:face.points()) {
                    if (v.pos().x<0) continue;
                    matrix.transformPosition(v.pos(),point);
                    float x=point.x,y=point.y,z=point.z;
                    frame.apply(point,matrix,tmp);
                    max=Math.max(max,point.distance(x,y,z));
                }
                compression.accept(max);
            }
            assertTrue(compression.getMax()-compression.getMin()>.05);
            if (mode!=玩家姿态.模式.idle)
                assertTrue(compression.getMin()<compression.getMax()*.5);
        }
    }

    private static java.util.Map<String,org.joml.Matrix4f> 姿态矩阵(角色骨架 model,玩家姿态 pose) {
        var matrices=new java.util.HashMap<String,org.joml.Matrix4f>();
        for (var bone:model.bones) {
            var matrix=new org.joml.Matrix4f(matrices.getOrDefault(bone.parent(),new org.joml.Matrix4f()));
            pose.apply(bone,matrix,1,false);
            matrices.put(bone.name(),matrix);
        }
        return matrices;
    }

    @Test public void 奔跑时腰口跟随躯干且裙褶逐渐过渡到下摆() throws Exception {
        var gait=玩家姿态.步态.parse(load("transformation/portrait.animation.json"));
        var model=方块模型.bake(load("geo/portrait.geo.json"),变身演出.内置);
        var bones=model.bones.stream().collect(Collectors.toMap(角色骨架.骨::name,b->b));
        var tmp=new org.joml.Vector3f();
        var actual=new org.joml.Vector3f();
        var expected=new org.joml.Vector3f();
        for (String name:java.util.List.of("Skirt","CoatTails")) {
            var part=bones.get(name);
            assertEquals("UpBody",model.anchors.get(name));
            var points=part.faces().stream().flatMap(f->java.util.Arrays.stream(f.points())).toList();
            assertTrue(points.stream().anyMatch(v->v.weight()==1));
            assertTrue(points.stream().anyMatch(v->v.weight()==0));
            assertTrue(points.stream().anyMatch(v->v.weight()>.25f && v.weight()<.75f));
            for(int i=0;i<48;i++) {
                var pose=new 玩家姿态(gait,gait.run().duration()*20*i/48,玩家姿态.模式.run);
                var matrices=姿态矩阵(model,pose);
                var torso=matrices.get("UpBody");
                var own=matrices.get(name);
                var cloth=part.cloth()==null?null:part.cloth().solve(own,matrices,1);
                boolean hemFree=false;
                for (var v:points) {
                    v.transform(own,torso,actual,tmp);
                    if (cloth!=null) cloth.apply(actual,own,tmp);
                    torso.transformPosition(v.pos(),expected);
                    if (v.weight()==1) assertEquals(0,actual.distance(expected),.0001);
                    if (v.weight()==0 && actual.distance(expected)>.2f) hemFree=true;
                }
                assertTrue(hemFree);
            }
        }
    }
}
