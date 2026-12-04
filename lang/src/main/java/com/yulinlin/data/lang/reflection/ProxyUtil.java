package com.yulinlin.data.lang.reflection;

import org.springframework.cglib.proxy.Callback;
import org.springframework.cglib.proxy.Enhancer;

public class ProxyUtil {




    public static Object getProxyInstance(Class clazz, Callback... callbacks) {
        //1.工具类
        Enhancer en = new Enhancer();
        //2.设置父类
        en.setSuperclass(clazz);
        //3.设置回调函数
        en.setCallbacks(callbacks);
        Object source = en.create();

        //4.创建子类(代理对象)
        return source;
    }

    //得到代理类型
    public static Class getProxyClass(Class clazz) {
        String name = clazz.getName();
        int i = name.indexOf("$$");
        if(i == -1){
            return clazz;
        }

        name =  name.substring(0,i);
        try {
            // 使用代理类自身的类加载器，避免在多类加载器（如 DevTools、容器）中找不到原类。
            return Class.forName(name, false, clazz.getClassLoader());
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("无法从代理类解析原始类型：" + clazz.getName(), e);
        }

    }


}
