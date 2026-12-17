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
}
