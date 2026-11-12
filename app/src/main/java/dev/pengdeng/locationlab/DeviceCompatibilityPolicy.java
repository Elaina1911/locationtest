package dev.pengdeng.locationlab;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/** Runtime structure validation only; installed app versions are diagnostic metadata. */
public final class DeviceCompatibilityPolicy {
    private DeviceCompatibilityPolicy() {}
    public static Method deliveryMethod(Class<?> contract) {
        if(!contract.isInterface())throw new IllegalArgumentException("CALLBACK_NOT_INTERFACE");
        Method found=null;int abstractMethods=0;
        for(Method method:contract.getMethods()) {
            if(!Modifier.isAbstract(method.getModifiers())||Modifier.isStatic(method.getModifiers()))continue;
            abstractMethods++;
            Class<?>[] args=method.getParameterTypes();
            if(method.getReturnType()==void.class&&args.length==1&&args[0]==Object.class)found=method;
        }
        if(abstractMethods!=1||found==null)throw new IllegalArgumentException("CALLBACK_CONTRACT_MISMATCH");
        found.setAccessible(true);return found;
    }
    public static boolean successCallback(Class<?> type) {
        boolean success=false;
        for(Method method:type.getDeclaredMethods()) {
            Class<?>[] args=method.getParameterTypes();
            if("onSuccess".equals(method.getName())&&!Modifier.isStatic(method.getModifiers())&&method.getReturnType()==void.class
                    &&args.length==1&&(args[0]==String.class||"com.ss.android.lark.passport.signinsdk_api.entity.DeviceId".equals(args[0].getName())))success=true;
        }
        return success;
    }
    public static Field callbackField(Class<?> type) {
        if(!successCallback(type))throw new IllegalArgumentException("SUCCESS_CALLBACK_MISSING");
        Field found=null;
        for(Field field:type.getDeclaredFields()) {
            if(Modifier.isStatic(field.getModifiers())||!field.getType().isInterface())continue;
            try { deliveryMethod(field.getType()); }
            catch(IllegalArgumentException mismatch){continue;}
            if(found!=null)throw new IllegalArgumentException("AMBIGUOUS_CALLBACK_FIELD");
            found=field;
        }
        if(found==null)throw new IllegalArgumentException("CALLBACK_FIELD_MISSING");
        found.setAccessible(true);return found;
    }
    public static void response(Class<?> type) throws NoSuchFieldException {
        if(!type.getName().endsWith("$LarkApiGetDeviceIdCtrlResponse"))throw new IllegalArgumentException("RESPONSE_TYPE_MISMATCH");
        Field field=type.getDeclaredField("mDeviceId");
        if(field.getType()!=String.class||Modifier.isStatic(field.getModifiers())||Modifier.isFinal(field.getModifiers()))
            throw new IllegalArgumentException("RESPONSE_FIELD_MISMATCH");
    }
}

