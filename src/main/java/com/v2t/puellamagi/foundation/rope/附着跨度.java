package com.v2t.puellamagi.foundation.rope;

/** 同一根线的几何全长与两端离体后的有效摆臂。 */
public record 附着跨度(受载路径 完整,受载路径 自由,double 贴附长,int 根段,int 头段) {
    public static 附着跨度 分开(受载路径 path,int left,int right) {
        var bends=path.支点();
        int end=bends.size()-right;
        if(left<0 || right<0 || end<left) throw new IllegalArgumentException("无效的贴附范围");
        if(left+right==0) return new 附着跨度(path,path,0,0,0);
        double length=0;
        for(int i=0;i<left;i++) length+=path.点(i).distanceTo(path.点(i+1));
        for(int i=end+1;i<=bends.size();i++) length+=path.点(i).distanceTo(path.点(i+1));
        var free=受载路径.空载(path.点(left),path.点(end+1),bends.subList(left,end));
        return new 附着跨度(path,free,length,left,right);
    }
}
