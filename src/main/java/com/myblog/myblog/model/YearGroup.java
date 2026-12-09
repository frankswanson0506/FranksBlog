package com.myblog.myblog.model;

import java.util.List;

/** 时间轴的一个年份分组：前端按年份降序直接渲染。 */
public class YearGroup {
    private int year;
    private List<Experience> items;

    public YearGroup(int year, List<Experience> items) {
        this.year = year;
        this.items = items;
    }

    public int getYear() { return year; }
    public void setYear(int year) { this.year = year; }

    public List<Experience> getItems() { return items; }
    public void setItems(List<Experience> items) { this.items = items; }
}
