package com.yulinlin.data.jdbc.sql;

import com.yulinlin.data.core.node.INode;

/** Pagination fragment shared by SELECT and GROUP parsers. */
public record SqlPage(int page, int size) implements INode {}
