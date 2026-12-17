package com.yulinlin.data.mcp.tools.ops.task;

/** 一段合并的 stdout/stderr 输出，偏移按字节计算。 */
public record TaskOutput(String text, String base64, long nextOffset, boolean hasMore, boolean truncated) { }
