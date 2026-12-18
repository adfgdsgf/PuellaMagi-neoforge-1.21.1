package com.v2t.puellamagi.foundation.client.render;

import com.v2t.puellamagi.常量;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;

import org.lwjgl.opengl.GL;

import static org.lwjgl.opengl.EXTTextureFilterAnisotropic.*;
import static org.lwjgl.opengl.GL30C.*;

/** 只在本模组独立 GUI 纹理上传或重载时建一次缩小层。实际选择由片元覆盖的纹素范围决定。 */
public final class 界面纹理 {
    private 界面纹理() {}

    public static boolean 匹配(ResourceLocation id) {
        return id.getNamespace().equals(常量.MOD_ID) && id.getPath().startsWith("textures/gui/");
    }

    public static void 上传完成(AbstractTexture texture,int width,int height) {
        int 最大层 = Integer.SIZE - 1 - Integer.numberOfLeadingZeros(Math.max(width,height));
        if (最大层 <= 0) return;
        texture.bind();
        // 原版 SimpleTexture 在准备显存时将可用层级与采样范围都锁定为零。
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, 最大层);
        glTexParameterf(GL_TEXTURE_2D, GL_TEXTURE_MAX_LOD, 最大层);
        // 斜向的细线、窄进度条与九切边缘经常只沿一个方向收缩。
        if (GL.getCapabilities().GL_EXT_texture_filter_anisotropic)
            glTexParameterf(GL_TEXTURE_2D, GL_TEXTURE_MAX_ANISOTROPY_EXT,
                    Math.min(8f,glGetFloat(GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT)));
        glTexParameterf(GL_TEXTURE_2D, GL_TEXTURE_LOD_BIAS, -.55f);
        glGenerateMipmap(GL_TEXTURE_2D);
        texture.setFilter(true,true);
    }
}
