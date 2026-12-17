package com.yulinlin.data.mcp.api.resource;

/** resources/read 的一段文本内容。 */
public record ResourceContent(String uri, String mimeType, String text) { }
