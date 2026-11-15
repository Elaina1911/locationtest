package dev.pengdeng.locationlab;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/** Two verified device-info DTO contracts; never rewrites arbitrary JSON or global Build fields. */
public final class MiniappSystemInfoPolicy {
    public static final String LEGACY="com.larksuite.framework.lark.open.plugin.device.GetSystemInfoPlugin";
    public static final String OPEN="com.ss.android.lark.openplatform.openapi.api.plugin.infra.GetSystemInfoPlugin";
    public static final String LEGACY_RESPONSE="com.larksuite.framework.lark.open.plugin.device.GetSystemInfoResponse";
    public static final String OPEN_RESPONSE=OPEN+"$GetSystemInfoSyncHandlerResponse";
    private MiniappSystemInfoPolicy() {}
    public static boolean candidate(String name){return LEGACY.equals(name)||OPEN.equals(name);}
    public static int route(Method method){
        if(Modifier.isStatic(method.getModifiers())||!Modifier.isPublic(method.getModifiers()))return -1;
        Class<?> owner=method.getDeclaringClass(),result=method.getReturnType();
        int route=LEGACY.equals(owner.getName())&&"getSystemInfoSync".equals(method.getName())
                &&method.getParameterTypes().length==0&&LEGACY_RESPONSE.equals(result.getName())?0:
                OPEN.equals(owner.getName())&&"getSystemInfoSyncHandlerAsync".equals(method.getName())
                &&method.getParameterTypes().length==1&&!method.getParameterTypes()[0].isPrimitive()
                &&OPEN_RESPONSE.equals(result.getName())?1:-1;
        if(route<0)return -1;
        try{checkType(result);return route;}catch(ReflectiveOperationException|IllegalArgumentException invalid){return -1;}
    }
    private static void checkType(Class<?> type)throws ReflectiveOperationException{
        type.getDeclaredConstructor();
        for(String key:new String[]{"model","brand","system","language"}){
            Field f=type.getField(key);
            if(f.getType()!=String.class||Modifier.isStatic(f.getModifiers())||Modifier.isFinal(f.getModifiers()))
                throw new IllegalArgumentException("INVALID_SYSTEM_INFO_FIELD");
        }
    }
    public static final class Values{
        final String model,brand,system,language;
        public Values(String model,String brand,String os,String language){
            this.model=DeviceProfilePolicy.validValue("device_model",model)?model:null;
            this.brand=DeviceRegistrationPolicy.brandValid(brand)?brand:null;
            this.system=DeviceProfilePolicy.validValue("os_version",os)?"Android "+os:null;
            this.language=DeviceProfilePolicy.validValue("language",language)?language:null;
        }
        String value(String key){switch(key){case "model":return model;case "brand":return brand;case "system":return system;case "language":return language;default:return null;}}
        public boolean eligible(){return model!=null;}
    }
    public static Object copy(Object source,Values values)throws ReflectiveOperationException{
        if(source==null||values==null||!values.eligible())return source;
        Class<?> type=source.getClass();
        if(!LEGACY_RESPONSE.equals(type.getName())&&!OPEN_RESPONSE.equals(type.getName()))return source;
        checkType(type);
        Object model=type.getField("model").get(source);
        if(!(model instanceof String)||((String)model).isEmpty())return source;
        Object result=type.getDeclaredConstructor().newInstance();
        // Preserve every field, including base error/status and layout object references.
        for(Class<?> current=type;current!=null&&current!=Object.class;current=current.getSuperclass())
            for(Field f:current.getDeclaredFields())if(!Modifier.isStatic(f.getModifiers())){
                f.setAccessible(true);f.set(result,f.get(source));
            }
        for(String key:new String[]{"model","brand","system","language"}){
            String value=values.value(key);if(value!=null)type.getField(key).set(result,value);
        }
        return result;
    }
    public static boolean matches(Object value,Values target)throws ReflectiveOperationException{
        if(value==null||target==null||!target.eligible())return false;
        Class<?> type=value.getClass();
        if(!LEGACY_RESPONSE.equals(type.getName())&&!OPEN_RESPONSE.equals(type.getName()))return false;
        checkType(type);
        for(String key:new String[]{"model","brand","system","language"}){
            String expected=target.value(key);if(expected!=null&&!expected.equals(type.getField(key).get(value)))return false;
        }
        return true;
    }
    public static String coverage(int hooks,long reads,boolean currentMatch){
        if(hooks<=0)return "尚未找到匹配接口";
        if(reads<=0)return "已挂接，尚未观察调用";
        return currentMatch?"本次返回已匹配目标":"已观察调用，尚无本次目标匹配证据";
    }
}
