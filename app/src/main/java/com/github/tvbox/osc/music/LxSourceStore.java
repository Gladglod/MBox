package com.github.tvbox.osc.music;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import com.github.tvbox.osc.util.MD5;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 音源脚本的本地仓库：元信息存 SharedPreferences，脚本正文存 filesDir/lx_sources。
 *
 * <p>脚本正文不放进 SharedPreferences 的原因很直接：单个脚本可能几百 KB，
 * 每次启动都把它整串读进内存没有意义，而且 XML 里存大字符串容易触发 TransactionTooLarge。</p>
 */
public final class LxSourceStore {
    private static final String PREF_NAME = "lx_music_sources";
    private static final String KEY_LIST = "scripts";
    private static final String DIR_NAME = "lx_sources";
    private static final String DEMO_ASSET = "lx/demo-source.js";

    private static final Pattern META = Pattern.compile(
            "@(name|version|author|description|homepage|mail|update_url)\\s+([^\\r\\n\\*]+)");

    private LxSourceStore() {
    }

    public static List<LxSourceScript> load(Context context) {
        List<LxSourceScript> list = new ArrayList<>();
        SharedPreferences pref = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        String raw = pref.getString(KEY_LIST, "");
        if (TextUtils.isEmpty(raw)) return list;
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject json = array.optJSONObject(i);
                if (json != null) list.add(LxSourceScript.fromJson(json));
            }
        } catch (Throwable ignored) {
        }
        return list;
    }

    public static void save(Context context, List<LxSourceScript> scripts) {
        JSONArray array = new JSONArray();
        for (LxSourceScript script : scripts) {
            try {
                array.put(script.toJson());
            } catch (Throwable ignored) {
            }
        }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY_LIST, array.toString()).apply();
    }

    /** 内置演示源：不落盘，直接从 assets 读 */
    public static LxSourceScript builtinDemo() {
        LxSourceScript script = new LxSourceScript();
        script.id = LxSourceScript.BUILTIN_ID;
        script.name = "内置演示源";
        script.version = "1.0.0";
        script.author = "TVBoxOS";
        script.description = "用于验证 LX 音源链路的内置脚本，只返回示例音频地址";
        script.origin = "assets/" + DEMO_ASSET;
        script.remote = false;
        script.builtin = true;
        script.addedAt = 0L;
        return script;
    }

    /**
     * 把脚本正文保存成文件，并解析头部 @name/@version 等元信息。
     *
     * @param origin 远程 URL 或本地路径，只用于展示和去重
     */
    public static LxSourceScript importText(Context context, String text, String origin, boolean remote) throws Exception {
        if (TextUtils.isEmpty(text) || text.length() < 32) {
            throw new IllegalArgumentException("脚本内容为空或过短");
        }
        if (!text.contains("lx.") && !text.contains("globalThis.lx")) {
            throw new IllegalArgumentException("这不像是 LX 音源脚本");
        }
        LxSourceScript script = new LxSourceScript();
        script.id = MD5.encode(origin + "#" + System.currentTimeMillis());
        script.origin = origin;
        script.remote = remote;
        script.addedAt = System.currentTimeMillis();
        script.fileName = script.id + ".js";
        parseMeta(script, text);
        writeScript(context, script.fileName, text);
        return script;
    }

    public static String readScript(Context context, LxSourceScript script) throws Exception {
        if (script.builtin || TextUtils.isEmpty(script.fileName)) {
            return readAsset(context, DEMO_ASSET);
        }
        File file = new File(sourceDir(context), script.fileName);
        if (!file.exists()) throw new IllegalStateException("脚本文件已丢失");
        return readFile(file);
    }

    public static void delete(Context context, LxSourceScript script) {
        if (script == null || script.builtin) return;
        try {
            File file = new File(sourceDir(context), script.fileName);
            if (file.exists()) //noinspection ResultOfMethodCallIgnored
                file.delete();
        } catch (Throwable ignored) {
        }
    }

    /** 同源去重：同一个 URL 不重复添加 */
    public static boolean exists(List<LxSourceScript> scripts, String origin) {
        if (TextUtils.isEmpty(origin)) return false;
        for (LxSourceScript script : scripts) {
            if (origin.equals(script.origin)) return true;
        }
        return false;
    }

    private static void parseMeta(LxSourceScript script, String text) {
        String head = text.length() > 4096 ? text.substring(0, 4096) : text;
        Matcher matcher = META.matcher(head);
        while (matcher.find()) {
            String key = matcher.group(1);
            String value = matcher.group(2) == null ? "" : matcher.group(2).trim();
            if ("name".equals(key) && TextUtils.isEmpty(script.name)) script.name = value;
            else if ("version".equals(key) && TextUtils.isEmpty(script.version)) script.version = value;
            else if ("author".equals(key) && TextUtils.isEmpty(script.author)) script.author = value;
            else if ("description".equals(key) && TextUtils.isEmpty(script.description))
                script.description = value;
            else if ("homepage".equals(key) && TextUtils.isEmpty(script.homepage)) script.homepage = value;
        }
    }

    private static File sourceDir(Context context) {
        File dir = new File(context.getFilesDir(), DIR_NAME);
        if (!dir.exists()) //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        return dir;
    }

    private static void writeScript(Context context, String fileName, String text) throws Exception {
        File file = new File(sourceDir(context), fileName);
        FileOutputStream output = new FileOutputStream(file);
        try {
            output.write(text.getBytes(StandardCharsets.UTF_8));
            output.flush();
        } finally {
            output.close();
        }
    }

    private static String readFile(File file) throws Exception {
        java.io.FileInputStream input = new java.io.FileInputStream(file);
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int length;
            while ((length = input.read(buffer)) != -1) output.write(buffer, 0, length);
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            input.close();
        }
    }

    private static String readAsset(Context context, String path) throws Exception {
        InputStream input = context.getAssets().open(path);
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int length;
            while ((length = input.read(buffer)) != -1) output.write(buffer, 0, length);
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            input.close();
        }
    }
}
