package com.myblog.myblog.controller;

import com.myblog.myblog.model.Experience;
import com.myblog.myblog.model.ExperienceRequest;
import com.myblog.myblog.model.Result;
import com.myblog.myblog.model.YearGroup;
import com.myblog.myblog.service.ExperienceService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 岁月足迹 API：全部经 Result 包装，与 Article/Ai 接口同构。 */
@RestController
@RequestMapping("/experiences")
public class ExperienceController {

    private final ExperienceService service;

    public ExperienceController(ExperienceService service) {
        this.service = service;
    }

    /** 按年份降序分组的时间轴数据。 */
    @GetMapping
    public Result<List<YearGroup>> grouped() {
        return Result.ok(service.grouped());
    }

    @GetMapping("/{id}")
    public Result<Experience> findById(@PathVariable Long id) {
        return Result.ok(service.findById(id));
    }

    @PostMapping
    public Result<Experience> create(@RequestBody ExperienceRequest req) {
        return Result.ok(service.create(req));
    }

    @PutMapping("/{id}")
    public Result<Experience> update(@PathVariable Long id, @RequestBody ExperienceRequest req) {
        return Result.ok(service.update(id, req));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return Result.ok(null);
    }
}
