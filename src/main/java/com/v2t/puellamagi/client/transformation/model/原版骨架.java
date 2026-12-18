package com.v2t.puellamagi.client.transformation.model;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

import java.util.*;

import static com.v2t.puellamagi.client.transformation.model.角色骨架.*;

/** 使用游戏烘焙的宽臂/细臂模型与第二层皮肤，独立实例不污染 PlayerRenderer。 */
public final class 原版骨架 implements VertexConsumer {
    private final List<骨> bones = new ArrayList<>();
    private List<面> faces;
    private 点[] points = new 点[4];
    private int count;
    private int layer;
    private Vector3f position;
    private float u,v;

    public static 角色骨架 bake(boolean slim, ResourceLocation texture) {
        var layer = slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER;
        var m = new PlayerModel<AbstractClientPlayer>(Minecraft.getInstance().getEntityModels().bakeLayer(layer),slim);
        var builder = new 原版骨架();
        builder.bones.add(new 骨("AllBody",null,new Vector3f(0,12,0),new Vector3f(),List.of()));
        builder.part("UpBody","AllBody",m.body,m.jacket);
        builder.part("Head","UpBody",m.head,m.hat);
        builder.part("RightArm","UpBody",m.rightArm,m.rightSleeve);
        builder.part("LeftArm","UpBody",m.leftArm,m.leftSleeve);
        builder.part("LeftLeg","AllBody",m.leftLeg,m.leftPants);
        builder.part("RightLeg","AllBody",m.rightLeg,m.rightPants);
        return new 角色骨架(builder.bones,32,texture);
    }

    private void part(String name,String parent,ModelPart base,ModelPart outer) {
        faces = new ArrayList<>();
        var pose = new PoseStack();
        pose.translate(0,24,0);
        pose.scale(16,-16,16);
        layer=0;
        base.render(pose,this,0,0);
        outer.copyFrom(base);
        layer=1;
        outer.render(pose,this,0,0);
        var pivot = name.equals("UpBody") ? new Vector3f(0,12,0) : new Vector3f(base.x,24-base.y,base.z);
        bones.add(new 骨(name,parent,pivot,new Vector3f(),faces));
    }
    public VertexConsumer addVertex(float x,float y,float z) { position=new Vector3f(x,y,z); return this; }
    public VertexConsumer setColor(int r,int g,int b,int a) { return this; }
    public VertexConsumer setUv(float u,float v) { this.u=u; this.v=v; return this; }
    public VertexConsumer setUv1(int u,int v) { return this; }
    public VertexConsumer setUv2(int u,int v) { return this; }
    public VertexConsumer setNormal(float x,float y,float z) {
        points[count++] = new 点(position,u,v);
        if (count==4) {
            faces.add(new 面(points,new Vector3f(x,y,z),layer));
            points = new 点[4];
            count=0;
        }
        return this;
    }
}
