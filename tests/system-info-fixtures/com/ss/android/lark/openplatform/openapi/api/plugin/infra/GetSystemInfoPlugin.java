package com.ss.android.lark.openplatform.openapi.api.plugin.infra;
public class GetSystemInfoPlugin {
    public static class GetSystemInfoSyncHandlerResponse extends fixture.SystemInfoBase {
        public String model="REAL_MODEL",brand="REAL_BRAND",system="Android 16",language="en";
        public int screenWidth=411;
        public Object safeArea=new Object();
    }
    public Object lastRequest;
    public GetSystemInfoSyncHandlerResponse getSystemInfoSyncHandlerAsync(Object request){lastRequest=request;return new GetSystemInfoSyncHandlerResponse();}
    public GetSystemInfoSyncHandlerResponse getSystemInfoSyncHandlerAsync(int request){return new GetSystemInfoSyncHandlerResponse();}
}
