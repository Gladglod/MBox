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
    /** 是否参与音源加载；关掉后脚本仍保留，但不再解析播放地址 */
    public boolean enabled = true;
    /** filesDir/lx_sources 下的文件名 */
    public String fileName;
    public long addedAt;

    public LxSourceScript() {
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
        json.put("enabled", enabled);
        json.put("fileName", fileName);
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
        script.enabled = json.optBoolean("enabled", true);
        script.fileName = json.optString("fileName");
        script.addedAt = json.optLong("addedAt");
        return script;
    }
}
