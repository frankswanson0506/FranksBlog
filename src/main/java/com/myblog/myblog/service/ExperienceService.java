package com.myblog.myblog.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.myblog.myblog.mapper.ExperienceMapper;
import com.myblog.myblog.model.Experience;
import com.myblog.myblog.model.ExperienceRequest;
import com.myblog.myblog.model.YearGroup;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.stream.Collectors;

@Service
public class ExperienceService {

    private final ExperienceMapper mapper;

    public ExperienceService(ExperienceMapper mapper) {
        this.mapper = mapper;
    }

    /** 所有经历：年份降序、同年按 id 降序（最新在前）。 */
    public List<Experience> list() {
        LambdaQueryWrapper<Experience> qw = new LambdaQueryWrapper<>();
        qw.orderByDesc(Experience::getYear).orderByDesc(Experience::getId);
        return mapper.selectList(qw);
    }

    /** 按年份分组，年份降序；每个分组里的条目沿用 list() 的顺序。 */
    public List<YearGroup> grouped() {
        Map<Integer, List<Experience>> byYear = list().stream()
                .collect(Collectors.groupingBy(Experience::getYear));
        return byYear.keySet().stream()
                .sorted(Comparator.reverseOrder())
                .map(year -> new YearGroup(year, byYear.get(year)))
                .toList();
    }

    public Experience findById(Long id) {
        Experience e = mapper.selectById(id);
        if (e == null) throw new NoSuchElementException("Experience not found");
        return e;
    }

    public Experience create(ExperienceRequest req) {
        validate(req);
        Experience e = new Experience();
        apply(e, req);
        mapper.insert(e);
        return e;
    }

    public Experience update(Long id, ExperienceRequest req) {
        validate(req);
        Experience e = findById(id);
        apply(e, req);
        mapper.updateById(e);
        return e;
    }

    public void delete(Long id) {
        findById(id); // 不存在则 404
        mapper.deleteById(id);
    }

    private void validate(ExperienceRequest req) {
        if (req == null) throw new IllegalArgumentException("Request body is required");
        if (req.year() == null || req.year() < 1900 || req.year() > 2100) {
            throw new IllegalArgumentException("Year must be between 1900 and 2100");
        }
        if (req.title() == null || req.title().isBlank()) {
            throw new IllegalArgumentException("Title cannot be empty");
        }
        if (req.category() == null || req.category().isBlank()) {
            throw new IllegalArgumentException("Category cannot be empty");
        }
        if (req.description() == null || req.description().isBlank()) {
            throw new IllegalArgumentException("Description cannot be empty");
        }
    }

    private void apply(Experience e, ExperienceRequest req) {
        e.setYear(req.year());
        e.setTitle(req.title().trim());
        e.setCategory(req.category().trim());
        e.setDescription(req.description().trim());
    }
}
