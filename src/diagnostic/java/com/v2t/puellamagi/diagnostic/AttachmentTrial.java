package com.v2t.puellamagi.diagnostic;

import com.google.gson.Gson;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Mob;
import java.nio.file.*;
import java.util.*;

/** 通过局部矩阵扰动测量真实物品变换。部件编号只在当前渲染器样本内有意义。 */
final class AttachmentTrial {
    private record Pose(boolean active,int tick,Map<Integer,String> names,FrameCapture.Reading baseline,
                        List<FrameCapture.Reading> shifts,FrameCapture.Reading restored) {}
    private record Sample(Specimens.State state,Intervention.Hands hands,List<Pose> poses) {}

    static void run(Minecraft client,Path folder) throws Exception {
        Files.createDirectories(folder);
        var samples=new LinkedHashMap<String,Sample>();
        for (var test:Specimens.partCases()) {
            Mob actor=test.create(client.level);
            var capture=new FrameCapture(client,actor,test.label());
            var poses=new ArrayList<Pose>();
            for (boolean active:List.of(false,true)) {
                actor.setAggressive(active);
                for (int i=0;i<3;i++) {
                    actor.tickCount=64+i*13;
                    actor.oAttackAnim=actor.attackAnim=active?(i+1)/4f:0;
                    var frame=capture.render(actor,"pose",i);
                    var names=new TreeMap<Integer,String>();
                    for (var part:frame.parts()) names.put(part.source(),part.label());
                    var base=capture.measure(actor,0);
                    var shifts=names.keySet().stream().map(id->capture.measure(actor,id)).toList();
                    poses.add(new Pose(active,actor.tickCount,names,base,shifts,capture.measure(actor,0)));
                }
            }
            samples.put(test.label(),new Sample(Specimens.State.observe(actor),Intervention.Hands.of(actor),poses));
        }
        Files.writeString(folder.resolve("parts.json"),new Gson().toJson(samples));
        System.out.println("BODY_ATTACHMENTS "+samples.size());
    }
}
