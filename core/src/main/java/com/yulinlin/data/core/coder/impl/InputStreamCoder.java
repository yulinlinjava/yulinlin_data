package com.yulinlin.data.core.coder.impl;

import com.yulinlin.data.core.coder.ICoder;
import com.yulinlin.data.core.coder.IDataBuffer;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.Base64;
import java.util.List;


public class InputStreamCoder implements ICoder<InputStream,String> {


    @Override
    public String encode(IDataBuffer buffer, String key, InputStream value) {
        // available() 只是“不阻塞可读”的估计值，单次 read 也可能读不满；必须完整读取整个流。
        try {
            return Base64.getEncoder().encodeToString(value.readAllBytes());
        } catch (IOException e) {
            throw new UncheckedIOException("读取 InputStream 字段失败：" + key, e);
        }
    }

    @Override
    public InputStream decode(IDataBuffer buffer , Field field, Object value) {
        if(value instanceof String){
            String str = (String) value;
            byte[] vs =  Base64.getDecoder().decode(str);
            return new ByteArrayInputStream(vs);
        }
        return (InputStream)value;
    }




}
