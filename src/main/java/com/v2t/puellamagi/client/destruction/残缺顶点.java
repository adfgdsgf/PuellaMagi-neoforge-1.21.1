// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/残缺顶点.java

package com.v2t.puellamagi.client.destruction;

/**
 * 残缺顶点——通用肢体破坏系统的裁剪顶点（客户端）
 *
 * 一个模型顶点的最小渲染信息：位置(部件本地空间，单位格) + UV。
 * 用于 Sutherland-Hodgman 顶点裁剪与裁剪后的定型网格存储。
 *
 * 独立于旧斩切系统的 {@code 裁剪顶点}：旧整套随旧系统删除，新系统不耦合它。
 * 不可变。
 */
public final class 残缺顶点 {

    public final float x;
    public final float y;
    public final float z;
    public final float u;
    public final float v;

    public 残缺顶点(float x, float y, float z, float u, float v) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.u = u;
        this.v = v;
    }

    /**
     * 沿本顶点到另一顶点的连线按比例 t 插值，生成切割平面交点。
     * 位置与 UV 都线性插值，保证切口边缘贴图连续。
     *
     * @param 另一个 连线另一端顶点
     * @param t      插值比例（0=本顶点，1=另一顶点）
     * @return 插值后的新顶点
     */
    public 残缺顶点 插值(残缺顶点 另一个, float t) {
        return new 残缺顶点(
                this.x + t * (另一个.x - this.x),
                this.y + t * (另一个.y - this.y),
                this.z + t * (另一个.z - this.z),
                this.u + t * (另一个.u - this.u),
                this.v + t * (另一个.v - this.v));
    }

    @Override
    public String toString() {
        return String.format("残缺顶点[pos=(%.3f,%.3f,%.3f), uv=(%.3f,%.3f)]", x, y, z, u, v);
    }
}
