package com.yulinlin.data.repository.proxy;

import com.yulinlin.data.core.anno.ConditionEnum;
import com.yulinlin.data.lang.reflection.ProxyUtil;
import com.yulinlin.data.lang.util.StringUtil;
import com.yulinlin.data.core.wrapper.IConditionWrapper;
import com.yulinlin.data.lang.util.GenericClass;
import com.yulinlin.data.repository.dao.BaseRepository;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;


public class WhereParseUtil {

    private static Pattern pattern;
    private static List<String> ignore = Arrays.asList("","All","List","One","Batch");
    private static List<String> symbols = Arrays.asList("And","Or","Not");
    private static List<Class> baseTypes = Arrays.asList(int.class,Long.class,Object.class);
    private static String regex="";
    static {


        for (ConditionEnum conditionEnum : ConditionEnum.values()) {

            if(regex.length() > 0){
                regex+="|";
            }
            regex+=StringUtil.toUpperCaseFirstOne( conditionEnum.name());
        }
        for (String symbol : symbols) {

            if(regex.length() > 0){
                regex+="|";
            }
            regex+=StringUtil.toUpperCaseFirstOne(symbol);
        }

        // 长的关键字优先：否则 Gte/Lte/LikeRight 会先被 Gt/Lt/Like 截走，剩下的 "e"/"Right" 被静默丢弃，条件变错
        regex = Arrays.stream(regex.split("\\|"))
                .sorted(Comparator.comparingInt(String::length).reversed())
                .collect(Collectors.joining("|"));
        pattern= Pattern.compile(regex);
    }

    /**
     * 获取方法返回类型
     * @param method
     * @param obj
     * @return
     */
    public static Class forMethodReturnType(Method method, Object obj) {

        Class returnType =  method.getReturnType();


        Class clazz;
        Class root =  ProxyUtil.getProxyClass(obj.getClass());


        GenericClass genericClass = GenericClass.newInstance(root);


                if (Collection.class.isAssignableFrom(returnType)) {

                    clazz = genericClass.asMethod(method)

                            .asMethodReturnType()
                            .getGeneric(0)
                            .getRawType();
                }else {


                    if(baseTypes.contains(returnType )){
                        Class  asClass =  method.getDeclaringClass();
                        if(asClass == root){
                            asClass = BaseRepository.class;
                        }
                        clazz = entityGeneric(genericClass, asClass);
                        if (clazz == null && asClass != BaseRepository.class) {
                            // 子接口自己声明的 int deleteByXxx(...) 等方法：声明类没有泛型，实体类型来自 BaseRepository<E>
                            clazz = entityGeneric(genericClass, BaseRepository.class);
                        }
                    }else {
                        clazz = returnType;

                    }




                }

        if(clazz == null){
            throw new RuntimeException("获取类型失败,请使用具体泛型或继承BaseRepository");
        }

        return clazz;

    }
    private static Class entityGeneric(GenericClass genericClass, Class target) {
        GenericClass node = genericClass.as(target);
        if (node == null) return null;
        var generic = node.getGeneric(0);
        return generic == null ? null : generic.getRawType();
    }

    /**
     * 方法名条件：Field+条件 依次排列，用 And / Or 连接，And 优先级高于 Or（A And B Or C = (A and B) or C），
     * Not 放在条件前面取反（NotNameEq）。IsNull 不消耗参数，其余条件按顺序各消耗一个参数。
     */
    public static void parseWhere(String whereSql,Object[] args,IConditionWrapper wrapper){

        Matcher matcher =  pattern.matcher(whereSql);
        boolean hasOr = false;
        while (matcher.find()) {
            if ("Or".equals(matcher.group())) hasOr = true;
        }
        matcher.reset();

        // or()/and()/not() 返回的是新加进去的子分组，条件必须写进返回值里，否则分组是空的、条件全都落在外层 AND 上
        IConditionWrapper orGroup = hasOr ? wrapper.or() : null;
        IConditionWrapper current = hasOr ? orGroup.and() : wrapper;
        boolean negateNext = false;
        int start = 0;
        int conditions = 0;
        int i = 0;
        while (matcher.find()){
            String raw = whereSql.substring(start, matcher.start());
            String field  =  raw.isEmpty() ? raw : StringUtil.toLowerCaseFirstOne(raw);
            String condition =  matcher.group();
            start = matcher.end();

            if(symbols.contains(condition)){
                if (!field.isEmpty()) {
                    throw new RuntimeException("条件语法异常,"+condition+" 前面的 "+field+" 缺少条件关键字,请检查:"+whereSql);
                }
                if(condition.equals("Or")){
                    current = orGroup.and();
                }else if(condition.equals("Not")){
                    negateNext = true;
                }
                continue;
            }
            if (field.isEmpty()) {
                throw new RuntimeException("条件语法异常,"+condition+" 前面缺少字段名,请检查:"+whereSql);
            }
            IConditionWrapper target = negateNext ? current.not() : current;
            negateNext = false;
            conditions++;
            ConditionEnum conditionEnum = ConditionEnum.valueOf(StringUtil.toLowerCaseFirstOne(condition));
            if(conditionEnum == ConditionEnum.isNull){
                target.isNull(field);
            }else {
                if (i >= args.length) {
                    throw new RuntimeException("条件参数不足,"+field+condition+" 没有对应的参数,请检查:"+whereSql);
                }
                target.condition(field,conditionEnum,args[i++]);
            }
        }

        if (start < whereSql.length() && !ignore.contains(whereSql)) {
            throw new RuntimeException("条件语法异常,结尾的 "+whereSql.substring(start)+" 没有条件关键字,请检查:"+whereSql);
        }
        if (negateNext) {
            throw new RuntimeException("条件语法异常,Not 后面缺少条件,请检查:"+whereSql);
        }
        if(!ignore.contains(whereSql)){
            if(conditions == 0){
                throw new RuntimeException("条件语法异常,至少一个条件匹配,请检查:"+whereSql);
            }
        }


    }

}
