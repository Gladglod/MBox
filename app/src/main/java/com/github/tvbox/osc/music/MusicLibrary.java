package com.github.tvbox.osc.music;

import com.github.tvbox.osc.music.api.MusicBoard;
import com.github.tvbox.osc.music.api.PlatformApi;

import java.util.ArrayList;
import java.util.List;

/**
 * 乐库的展示结构：平台分组 → 榜单。
 *
 * <p>分组就是平台（酷狗 / 酷我 / QQ / 网易云 / 咪咕），格子就是该平台的榜单。
 * 只列出"当前音源真的支持"的平台 —— 音源脚本声明了 kg/kw/tx/wy 里的哪些，
 * 这里就出现哪些，点了才播得动。</p>
 */
public final class MusicLibrary {
    public static class Item {
        public final String label;
        public final MusicBoard board;

        Item(String label, MusicBoard board) {
            this.label = label;
            this.board = board;
        }
    }

    public static class Group {
        public final String platform;
        public final String cn;
        public final String en;
        public final int toneColorRes;
        public final List<Item> items = new ArrayList<>();

        Group(String platform, String cn, String en, int toneColorRes) {
            this.platform = platform;
            this.cn = cn;
            this.en = en;
            this.toneColorRes = toneColorRes;
        }
    }

    private MusicLibrary() {
    }

    /**
     * @param platforms 当前音源支持的平台（kg/kw/tx/wy），顺序即展示顺序
     */
    public static List<Group> build(List<String> platforms) {
        List<Group> groups = new ArrayList<>();
        if (platforms == null) return groups;
        for (String platform : platforms) {
            if (!PlatformApi.isSupported(platform)) continue;
            List<MusicBoard> boards = PlatformApi.boards(platform);
            if (boards.isEmpty()) continue;
            Group group = new Group(platform, PlatformApi.displayName(platform),
                    PlatformApi.displayNameEn(platform), PlatformApi.toneColorRes(platform));
            for (MusicBoard board : boards) {
                group.items.add(new Item(board.name, board));
            }
            groups.add(group);
        }
        return groups;
    }
}
