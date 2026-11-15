package com.ss.android.lark.appstrategy.clockin.state;
import com.larksuite.framework.callback.IGetDataCallback;import com.larksuite.framework.callback.Entity.ErrorResult;
public final class SpeedClockInModel {
public static class requestConfig$$inlined$sendHttpRequest$1 implements IGetDataCallback<String>{public String last;public int calls;public RuntimeException failure;public void onSuccess(String value){last=value;calls++;if(failure!=null)throw failure;}public void onError(ErrorResult error){calls++;if(failure!=null)throw failure;}}
public static class requestSpeedClockIn$$inlined$sendHttpRequest$1 implements IGetDataCallback<String>{public String last;public int calls;public RuntimeException failure;public void onSuccess(String value){last=value;calls++;if(failure!=null)throw failure;}public void onError(ErrorResult error){calls++;if(failure!=null)throw failure;}}}
