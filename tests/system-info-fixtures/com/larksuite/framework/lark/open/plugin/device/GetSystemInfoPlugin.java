package com.larksuite.framework.lark.open.plugin.device;
public class GetSystemInfoPlugin {
    public final GetSystemInfoResponse cached=new GetSystemInfoResponse();
    public RuntimeException failure;
    public GetSystemInfoResponse getSystemInfoSync(){if(failure!=null)throw failure;return cached;}
    public GetSystemInfoResponse getSystemInfoSync(int ignored){return new GetSystemInfoResponse();}
    public static GetSystemInfoResponse wrong(){return new GetSystemInfoResponse();}
}
