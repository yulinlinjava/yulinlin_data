package com.yulinlin.data.starter.controller;

import com.yulinlin.data.common.domain.TreeEntity;
import com.yulinlin.data.common.domain.po.PagePo;
import com.yulinlin.data.common.domain.vo.PageVo;
import com.yulinlin.data.common.service.ITreeService;
import com.yulinlin.data.starter.domain.R;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PostMapping;

import java.util.List;

public abstract class TreeController<E extends TreeEntity<E>, Q extends PagePo> extends SuperController<E,Q> {

    @Autowired
    private ITreeService<E> service;



    @Operation(summary = "获取树")
    @PostMapping("getTree")
    public R<PageVo<E>> getTree(@RequestBody E po) {
        List<E> tree =  service.getTree(po);
        return R.ok(PageVo.newInstance(tree));
    }





}
