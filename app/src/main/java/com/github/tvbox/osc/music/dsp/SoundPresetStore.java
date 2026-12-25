package com.github.tvbox.osc.music.dsp;

import android.content.Context;
import android.content.SharedPreferences;

import com.github.tvbox.osc.R;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 预设库与「按输出设备记忆」的存取。
 *
 * <p>场景预设是内置的 7 条；特色功能（苍穹音效宫格）单独一份，设备基线是按输出路径给的一份保守修正，
 * 用户看不到它，但会在选中场景后叠加。每个输出路径各自保存一份
 * 「场景 + 修正后的参数」，插拔设备时直接恢复。
 *
 * <p>自定义预设（另存为 / 导入）单独存在 {@code music_effect_presets}，
 * 与内置预设并列展示，不覆盖内置项。
 */
public final class SoundPresetStore {

    private static final String PREF_ROUTE = "music_effect_route_state";
    private static final String PREF_OPTIONS = "music_effect_options";
    private static final String PREF_CUSTOM = "music_effect_presets";
    private static final String KEY_DEVICE_MEMORY = "device_memory";
    private static final String KEY_CUSTOM_LIST = "list";
    /** 内置预设不可变，缓存住；拖 EQ 时每次都要查一遍，不能每次都 new 十几个对象 */
    private static List<SoundPreset> styleCache;
    private static List<SoundPreset> featureCache;
    private static List<SoundPreset> sceneCache;
    /** 自定义预设同理：拖动过程中每秒几十次查表，不能每次都解析 JSON */
    private static List<SoundPreset> customCache;
    /** 导入文件上限，防止拿超大 JSON 把 UI 线程拖死 */
    private static final int IMPORT_LIMIT_BYTES = 256 * 1024;
    private static final int SCHEMA = 1;

    private SoundPresetStore() {
    }

    // ------------------------------------------------------------------ 内置预设

    /**
     * 音色风格：普通用户最常用的一层，名字就是他们想说的话（流行 / 摇滚 / 重低音…）。
     * 放在场景预设之前，因为「我想要低音重一点」比「我在通勤」更常见。
     */
    public static List<SoundPreset> styles() {
        if (styleCache == null) styleCache = buildStyles();
        return styleCache;
    }

    private static List<SoundPreset> buildStyles() {
        List<SoundPreset> list = new ArrayList<>();
        // 流行：中频人声略提，低频收一点量感，高频保持通透
        list.add(style("pop", R.string.music_effect_preset_pop, R.string.music_effect_desc_pop,
                new float[]{1.5f, 1.2f, 0.2f, 0f, 0.6f, 1.5f, 1.2f, 0.8f, 0.4f, 0f}, 0f, -1f, 0.05f, 0.06f, 0.71f, 0f, 0f, 0.5f));
        // 摇滚：低频扎实、鼓点突出，中频略退让给乐器，高频给足亮度
        list.add(style("rock", R.string.music_effect_preset_rock, R.string.music_effect_desc_rock,
                new float[]{2.5f, 2f, 1f, 0f, -0.5f, -0.5f, 0.5f, 1.5f, 1.5f, 1f}, 35f, -1.5f, 0.12f, 0.08f, 0.71f, 0f, 0.02f, 0.45f));
        // 古典：几乎不动 EQ，靠一点混响和展宽补厅堂感
        list.add(style("classical", R.string.music_effect_preset_classical, R.string.music_effect_desc_classical,
                new float[]{0.5f, 0.5f, 0f, 0f, 0f, 0.5f, 0.5f, 0.5f, 0f, 0f}, 0f, -0.5f, 0f, 0.1f, 0.65f, 0f, 0.07f, 0.75f));
        // 爵士：暖一点的中低频，小空间混响，不抢细节
        list.add(style("jazz", R.string.music_effect_preset_jazz, R.string.music_effect_desc_jazz,
                new float[]{1f, 1f, 0.5f, 0f, 0.5f, 1f, 0.5f, 0f, 0f, 0f}, 0f, -0.5f, 0.04f, 0.06f, 0.7f, 0f, 0.05f, 0.55f));
        // 电子：深低频 + 虚拟低音，展宽给包围感
        list.add(style("electronic", R.string.music_effect_preset_electronic, R.string.music_effect_desc_electronic,
                new float[]{3f, 2.5f, 1f, 0f, 0f, 0f, 0.5f, 1.5f, 2f, 2f}, 45f, -1.5f, 0.28f, 0.14f, 0.6f, 0f, 0.03f, 0.5f));
        // 轻音乐：中频柔化，高频微收，加一点点空间
        list.add(style("light", R.string.music_effect_preset_light, R.string.music_effect_desc_light,
                new float[]{0f, 0f, 0f, 0.5f, 0.5f, 0.5f, 0f, 0f, -0.5f, -0.5f}, 0f, 0f, 0f, 0.05f, 0.71f, 0f, 0.05f, 0.65f));
        // 民谣原声：木吉他中低频饱满，中高频保持自然，轻混响像小房间弹唱
        list.add(style("acoustic", R.string.music_effect_preset_acoustic, R.string.music_effect_desc_acoustic,
                new float[]{0.8f, 1f, 0.6f, 0.4f, 0.6f, 0.8f, 0.4f, 0f, 0f, 0f}, 0f, -0.5f, 0.05f, 0.05f, 0.7f, 0f, 0.04f, 0.55f));
        // 说唱嘻哈：紧实低频 + 少量虚拟低音，人声清楚不轰头
        list.add(style("hiphop", R.string.music_effect_preset_hiphop, R.string.music_effect_desc_hiphop,
                new float[]{4f, 3.5f, 1.5f, 0f, -0.5f, 0.5f, 0.5f, 1f, 1f, 0.5f}, 40f, -2f, 0.3f, 0.04f, 0.71f, 0f, 0f, 0.45f));
        // 国风古韵：中频温润，高频收一点去掉刺耳感，留一点余韵
        list.add(style("ancient", R.string.music_effect_preset_ancient, R.string.music_effect_desc_ancient,
                new float[]{0.5f, 0.8f, 0.5f, 0.8f, 1f, 0.8f, 0.5f, 0f, -0.5f, -1f}, 45f, -0.8f, 0.03f, 0.08f, 0.68f, 0f, 0.07f, 0.7f));
        // 二次元：高频明亮、人声有活力，低频给一点支撑
        list.add(style("acg", R.string.music_effect_preset_acg, R.string.music_effect_desc_acg,
                new float[]{1f, 0.8f, 0f, 0f, 0.8f, 1.5f, 1.5f, 1.5f, 1.5f, 1f}, 50f, -1f, 0.08f, 0.1f, 0.68f, 0f, 0.03f, 0.5f));
        return list;
    }

    /**
     * 「苍穹音效」六项特色功能：智能音效 / 一键HiFi / 3D环绕 / 超重低音 / 虚拟现场 / 纯净人声。
     * 单独成表，不再放进 {@link #styles()} 或 {@link #scenes()}，避免三个标签页里重复出现同一项。
     */
    public static List<SoundPreset> features() {
        if (featureCache == null) featureCache = buildFeatures();
        return featureCache;
    }

    private static List<SoundPreset> buildFeatures() {
        List<SoundPreset> list = new ArrayList<>();
        // 智能音效：轻量响度曲线，低频补一点、高频去毛刺，各设备上都不容易出错
        list.add(style("smart", R.string.music_effect_preset_smart, R.string.music_effect_desc_smart,
                new float[]{1.2f, 1f, 0.4f, 0f, 0.3f, 0.8f, 0.8f, 0.8f, 0.6f, 0.4f}, 35f, -1f, 0.1f, 0.08f, 0.71f, 0f, 0.02f, 0.5f));
        // 一键HiFi：全直通，只保证不做多余染色
        list.add(style("hifi", R.string.music_effect_preset_hifi, R.string.music_effect_desc_hifi,
                new float[]{0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f}, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0.5f));
        // 3D环绕：大幅展宽 + 少量混响，交叉馈送保持标准，声场更开阔
        list.add(style("spatial", R.string.music_effect_preset_spatial, R.string.music_effect_desc_spatial,
                new float[]{0.8f, 0.8f, 0.2f, 0f, 0f, 0.4f, 0.6f, 0.6f, 0.4f, 0.4f}, 40f, -1f, 0.12f, 0.28f, 0.7f, 0f, 0.08f, 0.65f));
        // 重低音：低频大推 + 虚拟低音补下潜，中高频略收避免糊
        list.add(style("bass", R.string.music_effect_preset_bass, R.string.music_effect_desc_bass,
                new float[]{5f, 4.5f, 2f, 0f, 0f, -0.5f, -0.5f, 0.5f, 1f, 1f}, 0f, -2.5f, 0.45f, 0.05f, 0.71f, 0f, 0f, 0.5f));
        // 虚拟现场：展宽 + 长一点的混响，像站在舞台前
        list.add(style("live", R.string.music_effect_preset_live, R.string.music_effect_desc_live,
                new float[]{1f, 1f, 0f, 0f, 0f, 1f, 1f, 1f, 1f, 1f}, 40f, -1f, 0.05f, 0.1f, 0.71f, 0f, 0.09f, 0.7f));
        // 人声：切掉低频浑音，1k–2k 推人声，高频收一点去齿音
        list.add(style("vocal", R.string.music_effect_preset_vocal, R.string.music_effect_desc_vocal,
                new float[]{-1f, -1f, 0f, 0.5f, 1.5f, 2f, 1.5f, 0f, -0.5f, -1f}, 70f, -1f, 0f, 0.03f, 0.71f, 0f, 0f, 0.5f));
        return list;
    }

    private static SoundPreset style(String id, int nameRes, int descRes, float[] eq, float highPassHz,
                                     float preampDb, float bass, float width, float crossfeed,
                                     float centerCancel, float reverbMix, float reverbDecay) {
        SoundPreset p = new SoundPreset(id, nameRes, SoundPreset.CATEGORY_STYLE);
        p.descRes = descRes;
        p.eq = eq;
        p.highPassHz = highPassHz;
        p.preampDb = preampDb;
        p.bass = bass;
        p.width = width;
        p.crossfeed = crossfeed;
        p.centerCancel = centerCancel;
        p.reverbMix = reverbMix;
        p.reverbDecay = reverbDecay;
        return p;
    }

    public static List<SoundPreset> scenes() {
        if (sceneCache == null) sceneCache = buildScenes();
        return sceneCache;
    }

    private static List<SoundPreset> buildScenes() {
        List<SoundPreset> list = new ArrayList<>();
        // 直通：什么都不做，方便对照
        list.add(scene("flat", R.string.music_effect_preset_flat, R.string.music_effect_desc_flat,
                new float[]{0, 0, 0, 0, 0, 0, 0, 0, 0, 0}, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0.5f));
        // 通勤/外放：切掉低频车噪，中频人声补一点，高频收掉尖锐感
        list.add(scene("commute", R.string.music_effect_preset_commute, R.string.music_effect_desc_commute,
                new float[]{2.5f, 2f, 1f, 0f, 1.5f, 1f, 0f, 0f, -1f, -1f}, 90f, -1.5f, 0.1f, 0f, 0.71f, 0f, 0f, 0.5f));
        // 运动：低频和节奏感拉满，高频提亮提神
        list.add(scene("sport", R.string.music_effect_preset_sport, R.string.music_effect_desc_sport,
                new float[]{4f, 3.5f, 1.5f, 0f, 0f, 0f, 0f, 1f, 1.5f, 1.5f}, 55f, -2f, 0.2f, 0.05f, 0.71f, 0f, 0f, 0.5f));
        // 睡前/放松：削高频、柔化中频，一点点混响帮助放松
        list.add(scene("sleep", R.string.music_effect_preset_sleep, R.string.music_effect_desc_sleep,
                new float[]{0f, 0f, 0f, 1f, 1f, 0f, 0f, -1f, -2f, -3f}, 0f, 0f, 0f, 0.04f, 0.71f, 0f, 0.06f, 0.6f));
        // 专注/工作：人声频段清晰，高频收敛，不加多余空间感
        list.add(scene("focus", R.string.music_effect_preset_focus, R.string.music_effect_desc_focus,
                new float[]{0f, 0f, 0f, 0f, 1f, 0f, 0f, -1f, -1f, -1f}, 0f, 0f, 0f, 0.03f, 0.6f, 0f, 0f, 0.5f));
        // 派对现场：低频有弹性、人声热闹，混响比 Live 略短更贴耳
        list.add(scene("party", R.string.music_effect_preset_party, R.string.music_effect_desc_party,
                new float[]{2f, 1.8f, 0.8f, 0f, 0.5f, 0.8f, 0.8f, 1.2f, 1.2f, 1f}, 45f, -1.2f, 0.18f, 0.12f, 0.68f, 0f, 0.06f, 0.55f));
        // 影院观影：低频氛围 + 人声对白清楚 + 开阔声场
        list.add(scene("cinema", R.string.music_effect_preset_cinema, R.string.music_effect_desc_cinema,
                new float[]{2f, 1.5f, 0.5f, 0f, 0.5f, 1f, 1f, 0.5f, 0.5f, 0.5f}, 35f, -1.2f, 0.22f, 0.18f, 0.65f, 0f, 0.06f, 0.6f));
        return list;
    }

    private static SoundPreset scene(String id, int nameRes, int descRes, float[] eq, float highPassHz,
                                     float preampDb, float bass, float width, float crossfeed,
                                     float centerCancel, float reverbMix, float reverbDecay) {
        SoundPreset p = new SoundPreset(id, nameRes, SoundPreset.CATEGORY_SCENE);
        p.descRes = descRes;
        p.eq = eq;
        p.highPassHz = highPassHz;
        p.preampDb = preampDb;
        p.bass = bass;
        p.width = width;
        p.crossfeed = crossfeed;
        p.centerCancel = centerCancel;
        p.reverbMix = reverbMix;
        p.reverbDecay = reverbDecay;
        return p;
    }

    public static SoundPreset findScene(String id) {
        if (id == null) return null;
        for (SoundPreset p : styles()) {
            if (id.equals(p.id)) return p;
        }
        for (SoundPreset p : features()) {
            if (id.equals(p.id)) return p;
        }
        for (SoundPreset p : scenes()) {
            if (id.equals(p.id)) return p;
        }
        return null;
    }

    /** 先找内置，再找自定义；UI 里选中项可能来自任一侧 */
    public static SoundPreset findPreset(Context context, String id) {
        if (id == null) return null;
        SoundPreset builtIn = findScene(id);
        if (builtIn != null) return builtIn;
        for (SoundPreset p : loadCustomList(context)) {
            if (id.equals(p.id)) return p;
        }
        return null;
    }

    // ------------------------------------------------------------------ 设备基线

    /**
     * 设备修正层：外放砍超低频并补人声，蓝牙做保守补偿，USB 尽量直通。
     * 这不是用户可选的「预设」，所以不进 {@link #scenes()}。
     */
    public static SoundPreset deviceBaseline(int route) {
        SoundPreset p = new SoundPreset("device_" + OutputRoute.key(route),
                OutputRoute.labelRes(route), SoundPreset.CATEGORY_DEVICE);
        switch (route) {
            case OutputRoute.SPEAKER:
                // 小尺寸扬声器放不出 100Hz 以下，先滤掉再补中频
                p.highPassHz = 100f;
                p.eq = new float[]{0f, 0f, 0f, 0f, 0f, 1.5f, 1.5f, 0f, 0f, 0f};
                p.preampDb = -1f;
                break;
            case OutputRoute.WIRED:
                p.highPassHz = 0f;
                p.eq = new float[SoundEffectEngine.EQ_BANDS];
                p.preampDb = 0f;
                break;
            case OutputRoute.BLUETOOTH:
                // codec 会削高频，适度补一点，不做激进增强
                p.highPassHz = 60f;
                p.eq = new float[]{0f, 0f, 0f, 0f, 0f, 1f, 1f, -0.5f, -1f, -1f};
                p.preampDb = -0.5f;
                break;
            case OutputRoute.USB:
            default:
                // 外接 DAC 尽量直通，避免重复处理
                p.highPassHz = 0f;
                p.eq = new float[SoundEffectEngine.EQ_BANDS];
                p.preampDb = 0f;
                break;
        }
        return p;
    }

    /** 低音增强的路由上限：小扬声器上推太多只会换来失真和发热 */
    public static float bassCap(int route) {
        switch (route) {
            case OutputRoute.SPEAKER:
                return 0.3f;
            case OutputRoute.BLUETOOTH:
                return 0.6f;
            case OutputRoute.WIRED:
            case OutputRoute.USB:
            default:
                return 1f;
        }
    }

    // ------------------------------------------------------------------ 按设备记忆

    public static boolean isDeviceMemoryEnabled(Context context) {
        return context.getSharedPreferences(PREF_OPTIONS, Context.MODE_PRIVATE)
                .getBoolean(KEY_DEVICE_MEMORY, true);
    }

    public static void setDeviceMemoryEnabled(Context context, boolean enabled) {
        context.getSharedPreferences(PREF_OPTIONS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_DEVICE_MEMORY, enabled).apply();
    }

    /** 没存过就返回 null，由调用方决定用场景默认还是设备基线 */
    public static SoundPreset loadRouteState(Context context, int route) {
        if (context == null) return null;
        String raw = context.getSharedPreferences(PREF_ROUTE, Context.MODE_PRIVATE)
                .getString(OutputRoute.key(route), null);
        if (raw == null) return null;
        return fromJson(raw);
    }

    public static void saveRouteState(Context context, int route, SoundPreset preset) {
        if (preset == null) return;
        context.getSharedPreferences(PREF_ROUTE, Context.MODE_PRIVATE)
                .edit().putString(OutputRoute.key(route), toJson(preset)).apply();
    }

    /** 恢复默认：把这个输出路径的记忆删掉，下次回落到「场景预设 + 设备基线」 */
    public static void clearRouteState(Context context, int route) {
        if (context == null) return;
        context.getSharedPreferences(PREF_ROUTE, Context.MODE_PRIVATE)
                .edit().remove(OutputRoute.key(route)).apply();
    }

    // ------------------------------------------------------------------ 自定义预设

    public static List<SoundPreset> loadCustom(Context context) {
        if (context == null) return new ArrayList<>();
        return loadCustomList(context);
    }

    /** 整包 SP 被外部覆盖（如备份恢复）后清掉自定义预设内存缓存，下次读取重新解析 */
    public static void invalidateCaches() {
        customCache = null;
    }

    private static List<SoundPreset> loadCustomList(Context context) {
        if (customCache != null) return new ArrayList<>(customCache);
        List<SoundPreset> list = new ArrayList<>();
        if (context == null) return list;
        String raw = context.getSharedPreferences(PREF_CUSTOM, Context.MODE_PRIVATE)
                .getString(KEY_CUSTOM_LIST, "");
        if (raw.isEmpty()) {
            customCache = list;
            return new ArrayList<>(list);
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                SoundPreset p = fromJson(arr.optString(i, ""));
                if (p != null) {
                    p.category = SoundPreset.CATEGORY_CUSTOM;
                    list.add(p);
                }
            }
        } catch (Exception ignored) {
        }
        customCache = list;
        return new ArrayList<>(list);
    }

    public static void saveCustom(Context context, SoundPreset preset) {
        if (context == null || preset == null) return;
        List<SoundPreset> list = loadCustomList(context);
        boolean replaced = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id != null && list.get(i).id.equals(preset.id)) {
                list.set(i, preset);
                replaced = true;
                break;
            }
        }
        if (!replaced) list.add(preset);
        persistCustom(context, list);
    }

    public static void deleteCustom(Context context, String id) {
        if (context == null || id == null) return;
        List<SoundPreset> list = loadCustomList(context);
        for (int i = list.size() - 1; i >= 0; i--) {
            if (id.equals(list.get(i).id)) list.remove(i);
        }
        persistCustom(context, list);
    }

    private static void persistCustom(Context context, List<SoundPreset> list) {
        customCache = new ArrayList<>(list);
        JSONArray arr = new JSONArray();
        for (SoundPreset p : list) arr.put(toJson(p));
        context.getSharedPreferences(PREF_CUSTOM, Context.MODE_PRIVATE)
                .edit().putString(KEY_CUSTOM_LIST, arr.toString()).apply();
    }

    // ------------------------------------------------------------------ 导入导出

    /** 导出：自定义预设 + 四条输出路径的当前配置 */
    public static String exportJson(Context context) {
        try {
            JSONObject root = new JSONObject();
            root.put("schema", SCHEMA);
            root.put("app", "MBox");
            root.put("exportedAt", System.currentTimeMillis());
            JSONArray presets = new JSONArray();
            for (SoundPreset p : loadCustomList(context)) presets.put(new JSONObject(toJson(p)));
            root.put("presets", presets);
            JSONObject routes = new JSONObject();
            int[] all = {OutputRoute.SPEAKER, OutputRoute.WIRED, OutputRoute.BLUETOOTH, OutputRoute.USB};
            for (int route : all) {
                SoundPreset p = loadRouteState(context, route);
                if (p != null) routes.put(OutputRoute.key(route), new JSONObject(toJson(p)));
            }
            root.put("routes", routes);
            return root.toString();
        } catch (Exception e) {
            return "";
        }
    }

    public static int importJson(Context context, String raw) {
        if (context == null || raw == null || raw.isEmpty()) return 0;
        if (raw.getBytes().length > IMPORT_LIMIT_BYTES) return -1;
        int count = 0;
        try {
            JSONObject root = new JSONObject(raw);
            JSONArray presets = root.optJSONArray("presets");
            List<SoundPreset> custom = loadCustomList(context);
            if (presets != null) {
                for (int i = 0; i < presets.length(); i++) {
                    JSONObject item = presets.optJSONObject(i);
                    if (item == null) continue;
                    SoundPreset p = fromJson(item.toString());
                    if (p == null) continue;
                    p.category = SoundPreset.CATEGORY_CUSTOM;
                    if (p.name == null || p.name.isEmpty()) p.name = "导入预设";
                    p.id = uniqueId(custom, p.id);
                    clamp(p);
                    custom.add(p);
                    count++;
                }
            }
            persistCustom(context, custom);

            JSONObject routes = root.optJSONObject("routes");
            if (routes != null) {
                int[] all = {OutputRoute.SPEAKER, OutputRoute.WIRED, OutputRoute.BLUETOOTH, OutputRoute.USB};
                for (int route : all) {
                    JSONObject o = routes.optJSONObject(OutputRoute.key(route));
                    if (o == null) continue;
                    SoundPreset p = fromJson(o.toString());
                    if (p == null) continue;
                    clamp(p);
                    saveRouteState(context, route, p);
                }
            }
        } catch (Exception ignored) {
        }
        return count;
    }

    private static String uniqueId(List<SoundPreset> existing, String id) {
        String base = (id == null || id.isEmpty()) ? "custom_import" : id;
        String candidate = base;
        int n = 1;
        while (containsId(existing, candidate)) {
            candidate = base + "_copy_" + n;
            n++;
        }
        return candidate;
    }

    private static boolean containsId(List<SoundPreset> list, String id) {
        for (SoundPreset p : list) {
            if (id.equals(p.id)) return true;
        }
        return false;
    }

    /** 导入的预设可能带极端参数，进引擎之前必须夹紧，否则会把限幅器逼成常驻工作 */
    private static void clamp(SoundPreset p) {
        if (p.eq == null) p.eq = new float[SoundEffectEngine.EQ_BANDS];
        for (int i = 0; i < SoundEffectEngine.EQ_BANDS; i++) {
            p.eq[i] = clamp(p.eq[i], -SoundEffectEngine.EQ_GAIN_LIMIT, SoundEffectEngine.EQ_GAIN_LIMIT);
        }
        if (p.eqFreq != null) {
            for (int i = 0; i < SoundEffectEngine.EQ_BANDS; i++) {
                p.eqFreq[i] = clamp(p.eqFreq[i], 20f, 20000f);
            }
        }
        if (p.eqQ != null) {
            for (int i = 0; i < SoundEffectEngine.EQ_BANDS; i++) {
                p.eqQ[i] = clamp(p.eqQ[i], 0.3f, 8f);
            }
        }
        p.highPassHz = clamp(p.highPassHz, 0f, 200f);
        p.preampDb = clamp(p.preampDb, -12f, 6f);
        p.bass = clamp(p.bass, 0f, 1f);
        p.width = clamp(p.width, 0f, 0.3f);
        p.crossfeed = clamp(p.crossfeed, 0f, 1f);
        p.centerCancel = clamp(p.centerCancel, 0f, 1f);
        p.reverbMix = clamp(p.reverbMix, 0f, 0.15f);
        p.reverbDecay = clamp(p.reverbDecay, 0.3f, 0.8f);
    }

    private static float clamp(float v, float min, float max) {
        if (v < min) return min;
        if (v > max) return max;
        return v;
    }

    // ------------------------------------------------------------------ JSON

    public static String toJson(SoundPreset p) {
        try {
            JSONObject o = new JSONObject();
            o.put("id", p.id == null ? "" : p.id);
            o.put("name", p.name == null ? "" : p.name);
            o.put("nameRes", p.nameRes);
            o.put("category", p.category);
            o.put("modified", p.modified);
            o.put("highPass", p.highPassHz);
            o.put("preamp", p.preampDb);
            o.put("bass", p.bass);
            o.put("width", p.width);
            o.put("crossfeed", p.crossfeed);
            o.put("centerCancel", p.centerCancel);
            o.put("reverbMix", p.reverbMix);
            o.put("reverbDecay", p.reverbDecay);
            JSONArray arr = new JSONArray();
            for (int i = 0; i < SoundEffectEngine.EQ_BANDS; i++) {
                arr.put(p.eq == null ? 0d : (double) p.eq[i]);
            }
            o.put("eq", arr);
            if (p.eqFreq != null) {
                JSONArray freqs = new JSONArray();
                for (int i = 0; i < SoundEffectEngine.EQ_BANDS; i++) freqs.put((double) p.eqFreq[i]);
                o.put("eqFreq", freqs);
            }
            if (p.eqQ != null) {
                JSONArray qs = new JSONArray();
                for (int i = 0; i < SoundEffectEngine.EQ_BANDS; i++) qs.put((double) p.eqQ[i]);
                o.put("eqQ", qs);
            }
            return o.toString();
        } catch (Exception e) {
            return "";
        }
    }

    public static SoundPreset fromJson(String raw) {
        if (raw == null || raw.isEmpty()) return null;
        try {
            JSONObject o = new JSONObject(raw);
            SoundPreset p = new SoundPreset();
            p.id = o.optString("id", "");
            p.name = o.optString("name", "");
            p.nameRes = o.optInt("nameRes", 0);
            p.category = o.optInt("category", SoundPreset.CATEGORY_CUSTOM);
            p.modified = o.optBoolean("modified", false);
            p.highPassHz = (float) o.optDouble("highPass", 0d);
            p.preampDb = (float) o.optDouble("preamp", 0d);
            p.bass = (float) o.optDouble("bass", 0d);
            p.width = (float) o.optDouble("width", 0d);
            p.crossfeed = (float) o.optDouble("crossfeed", 0d);
            p.centerCancel = (float) o.optDouble("centerCancel", 0d);
            p.reverbMix = (float) o.optDouble("reverbMix", 0d);
            p.reverbDecay = (float) o.optDouble("reverbDecay", 0.5d);
            JSONArray arr = o.optJSONArray("eq");
            p.eq = new float[SoundEffectEngine.EQ_BANDS];
            if (arr != null) {
                for (int i = 0; i < SoundEffectEngine.EQ_BANDS && i < arr.length(); i++) {
                    p.eq[i] = (float) arr.optDouble(i, 0d);
                }
            }
            JSONArray freqs = o.optJSONArray("eqFreq");
            if (freqs != null) {
                p.eqFreq = new float[SoundEffectEngine.EQ_BANDS];
                for (int i = 0; i < SoundEffectEngine.EQ_BANDS; i++) {
                    p.eqFreq[i] = (float) freqs.optDouble(i, SoundEffectEngine.EQ_FREQS[i]);
                }
            }
            JSONArray qs = o.optJSONArray("eqQ");
            if (qs != null) {
                p.eqQ = new float[SoundEffectEngine.EQ_BANDS];
                for (int i = 0; i < SoundEffectEngine.EQ_BANDS; i++) {
                    p.eqQ[i] = (float) qs.optDouble(i, SoundEffectEngine.EQ_Q);
                }
            }
            return p;
        } catch (Exception e) {
            return null;
        }
    }
}
