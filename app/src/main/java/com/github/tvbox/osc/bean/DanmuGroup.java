package com.github.tvbox.osc.bean;

import java.util.ArrayList;
import java.util.List;

/**
 * 搜索弹幕结果的一层分组：对应接口返回的一部剧（animeTitle 原样保留）。
 * 组内 items 为接口返回的每一集，顺序与接口一致。
 */
public class DanmuGroup {
    private final String showName;
    private final String source;
    /** 剧集类型（接口返回的 type / typeDescription），没有则为空 */
    private String type = "";
    private final List<DanmuSearchResult> items = new ArrayList<>();

    public DanmuGroup(String showName, String source) {
        this.showName = showName == null ? "" : showName;
        this.source = source == null ? "" : source;
    }

    public void add(DanmuSearchResult item) {
        if (item != null) items.add(item);
    }

    public String getShowName() {
        return showName;
    }

    public String getSource() {
        return source;
    }

    public String getType() {
        return type == null ? "" : type;
    }

    public void setType(String type) {
        this.type = type == null ? "" : type;
    }

    public List<DanmuSearchResult> getItems() {
        return items;
    }

    public int size() {
        return items.size();
    }

    /** 这一组里是否包含指定名称的弹幕（用于结果列表标记当前已挂载项） */
    public boolean containsName(String name) {
        if (name == null || name.isEmpty()) return false;
        if (showName.equals(name)) return true;
        for (DanmuSearchResult item : items) {
            if (item != null && name.equals(item.getName())) return true;
        }
        return false;
    }
}
