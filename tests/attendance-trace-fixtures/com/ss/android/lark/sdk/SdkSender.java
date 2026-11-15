package com.ss.android.lark.sdk;
import com.bytedance.lark.pb.basic.v1.Command;import com.squareup.wire.Message;import com.larksuite.framework.callback.IGetDataCallback;
public class SdkSender {public interface IParser{}public static int calls;public static Object lastBuilder,lastCallback;public static RuntimeException failure;
public static void asynSendRequestNonWrap(Command c,Message.Builder builder,IGetDataCallback callback,IParser parser){calls++;lastBuilder=builder;lastCallback=callback;if(failure!=null)throw failure;}}
