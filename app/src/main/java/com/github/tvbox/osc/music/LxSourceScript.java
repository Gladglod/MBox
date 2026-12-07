package com.github.tvbox.osc.music;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * 一条 LX 音源脚本（远程 URL 导入或本地文件导入）。
 *
 * <p>脚本正文单独存成文件，这里只保留元信息和文件位置：脚本动辄几百 KB，
 * 塞 SharedPreferences 会拖慢启动。</p>
 */
public class LxSourceScript {
    /** 内置演示源固定用这个 id，方便和导入的源区分 */
    public static final String BUILTIN_ID = "builtin-demo";

    public String id;
    public String name;
    public String version;
    public String author;
    public String description;
    public String homepage;
    /** 来源：远程 URL 或本地文件路径，仅用于展示 */
    public String origin;
    /** true = 远程导入，false = 本地导入 */
    public boolean remote;
    /** filesDir/lx_sources 下的文件名；内置源为 null（直接读 assets） */
    public String fileName;
    public boolean builtin;
    public long addedAt;

    public LxSourceScript() {
    }

    public boolean isBuiltin() {
        return builtin;
    }

    public String displayName() {
        if (name != null && name.length() > 0) return name;
        return origin == null ? "未命名音源" : origin;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject json = new JSONObject();
        json.put("id", id);
        json.put("name", name);
        json.put("version", version);
        json.put("author", author);
        json.put("description", description);
        json.put("homepage", homepage);
        json.put("origin", origin);
        json.put("remote", remote);
        json.put("fileName", fileName);
        json.put("builtin", builtin);
        json.put("addedAt", addedAt);
        return json;
    }

    public static LxSourceScript fromJson(JSONObject json) {
        LxSourceScript script = new LxSourceScript();
        script.id = json.optString("id");
        script.name = json.optString("name");
        script.version = json.optString("version");
        script.author = json.optString("author");
        script.description = json.optString("description");
        script.homepage = json.optString("homepage");
        script.origin = json.optString("origin");
        script.remote = json.optBoolean("remote");
        script.fileName = json.optString("fileName");
        script.builtin = json.optBoolean("builtin");
        script.addedAt = json.optLong("addedAt");
        return script;
    }
}
