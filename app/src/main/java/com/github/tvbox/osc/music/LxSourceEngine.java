package com.github.tvbox.osc.music;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Base64;

import com.github.catvod.crawler.js.Crypto;
import com.github.tvbox.osc.util.LOG;
import com.github.tvbox.osc.util.MD5;
import com.whl.quickjs.wrapper.JSCallFunction;
import com.whl.quickjs.wrapper.QuickJSContext;

import org.json.JSONArray;
import org.json.JSONObject;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * LX 音源运行时。
 *
 * <p>不是把 LX Music 的 RN 模块搬过来，而是在现有 quickjs 模块上实现它公开的
 * 脚本契约：{@code lx.send / lx.on / lx.request / lx.utils}。多条脚本跑在
 * 同一个 QuickJS 上下文里，各自通过 inited 事件声明自己支持的平台，
 * 播放时按 track.source 找到对应的平台再派发 musicUrl 请求。</p>
 *
 * <p>注意：wrapper 的 {@code JSFunction.call} 不会排空 Promise 微任务，
 * 而 evaluate 会（内部循环执行 JS_ExecutePendingJob）。所以所有 JS 入口
 * 一律走 evaluate，并在之后补一次 pump。</p>
 */
public class LxSourceEngine {
    public interface Listener {
        void onReady(List<SourceInfo> sources);

        void onError(String message);
    }

    public interface UrlCallback {
        void onSuccess(String url);

        void onError(String message);
    }

    /** 一个可播放的平台（kw/kg/tx/wy/mg…），来自脚本的 inited 事件 */
    public static class SourceInfo {
        public final String id;
        public final String name;
        public final String scriptId;
        public final String scriptName;
        public final List<String> actions;
        public final List<String> qualitys;
        /** 聚合源：脚本内部已经做了多平台尝试，外层要少叠几层回退 */
        public final boolean aggregate;

        SourceInfo(String id, String name, String scriptId, String scriptName,
                   List<String> actions, List<String> qualitys, boolean aggregate) {
            this.id = id;
            this.name = name;
            this.scriptId = scriptId;
            this.scriptName = scriptName;
            this.actions = actions;
            this.qualitys = qualitys;
            this.aggregate = aggregate;
        }

        public boolean supports(String action) {
            return actions != null && actions.contains(action);
        }
    }

    private static final String PRELOAD_ASSET = "lx/lx-preload.js";
    private static final long RESOLVE_TIMEOUT_MS = 25_000L;

    private final Context context;
    private final ExecutorService jsExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final OkHttpClient httpClient;
    private final Map<String, UrlCallback> pendingUrls = new ConcurrentHashMap<>();
    private final Map<String, Runnable> pendingTimeouts = new ConcurrentHashMap<>();
    private final Map<String, Call> activeCalls = new ConcurrentHashMap<>();
    private final Map<String, SourceInfo> sources = new ConcurrentHashMap<>();
    private final Map<String, String> scriptErrors = new ConcurrentHashMap<>();
    /** 平台 id -> 声明了该平台的脚本 id 列表（按加载顺序）。同一平台多条源时逐条尝试 */
    private final Map<String, List<String>> platformScripts = new ConcurrentHashMap<>();

    private volatile QuickJSContext ctx;
    private volatile boolean destroyed;
    private volatile Listener listener;
    private volatile String currentScriptId = "";
    private volatile String currentScriptName = "";
    private int requestSeq;

    /**
     * 兜底：脚本如果在求值阶段没有同步 send('inited')（很多脚本要先发一次
     * 版本检查请求，等回调回来才声明平台），过几秒把当前结果推一次，
     * 免得界面一直停在"加载中"。真正的 inited 到了会再推一次覆盖它。
     */
    private final Runnable readyFallback = new Runnable() {
        @Override
        public void run() {
            if (!destroyed) notifyReady();
        }
    };

    public LxSourceEngine(Context context) {
        this.context = context.getApplicationContext();
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .build();
    }

    /**
     * 加载一组脚本。脚本之间互不影响：某一条语法错误只会记进 scriptErrors，
     * 其它脚本照常工作。
     */
    public void load(final List<LxSourceScript> scripts, Listener listener) {
        this.listener = listener;
        jsExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    ensureContext();
                    evaluateOrThrow(readAsset(PRELOAD_ASSET), "lx-preload.js");
                    if (scripts != null) {
                        for (LxSourceScript script : scripts) {
                            loadOne(script);
                        }
                    }
                    pumpJobs();
                    if (!sources.isEmpty()) {
                        notifyReady();
                    } else {
                        mainHandler.postDelayed(readyFallback, 3_000L);
                    }
                } catch (Throwable th) {
                    LOG.i("echo-lx-load-error " + message(th));
                    notifyError(message(th));
                }
            }
        });
    }

    private void loadOne(LxSourceScript script) {
        if (script == null) return;
        String code;
        try {
            code = LxSourceStore.readScript(context, script);
        } catch (Throwable th) {
            scriptErrors.put(script.id, message(th));
            return;
        }
        currentScriptId = script.id;
        currentScriptName = script.displayName();
        try {
            JSONObject info = new JSONObject();
            info.put("id", script.id);
            info.put("name", script.displayName());
            info.put("version", script.version);
            info.put("author", script.author);
            info.put("description", script.description);
            info.put("homepage", script.homepage);
            evaluateOrThrow("__lx_set_script_info__(" + JSONObject.quote(info.toString()) + ")", "lx-meta.js");
            // 每条脚本包进 IIFE：LX 脚本普遍在顶层 `const { EVENT_NAMES, request, on, send }
            // = globalThis.lx`，多条脚本共用全局词法作用域时第二条会抛
            // "Identifier 'EVENT_NAMES' has already been declared" 整条作废。
            // 包一层函数后顶层 const 落到各自函数作用域，preload 的 lx 仍从 globalThis 取。
            evaluateOrThrow("(function(){\n" + code + "\n})();", script.displayName() + ".js");
            pumpJobs();
        } catch (Throwable th) {
            String error = message(th);
            scriptErrors.put(script.id, error);
            LOG.i("echo-lx-script-error " + script.displayName() + " " + error);
        } finally {
            currentScriptId = "";
            currentScriptName = "";
        }
    }

    public List<SourceInfo> getSources() {
        return new ArrayList<>(sources.values());
    }

    /** scriptId -> 错误信息；没有错误的脚本不会出现在这里 */
    public Map<String, String> getScriptErrors() {
        return Collections.unmodifiableMap(scriptErrors);
    }

    public boolean isReady() {
        return ctx != null && !sources.isEmpty();
    }

    public SourceInfo findSource(String id) {
        return id == null ? null : sources.get(id);
    }

    /**
     * 让音源脚本解析某首歌的播放地址。回调在主线程执行。
     */
    public void resolveMusicUrl(final MusicTrack track, final String quality, final UrlCallback callback) {
        resolveMusicUrl(track, quality, callback, RESOLVE_TIMEOUT_MS);
    }

    /**
     * 同上，但允许指定超时。聚合源内部要串好几个平台，用默认 25 秒太容易误判成失败。
     */
    public void resolveMusicUrl(final MusicTrack track, final String quality,
                                final UrlCallback callback, final long timeoutMs) {
        if (track == null || callback == null) return;
        if (destroyed || ctx == null) {
            callback.onError("音源尚未就绪");
            return;
        }
        final SourceInfo source = sources.get(track.source);
        if (source == null) {
            callback.onError("没有音源支持「" + track.source + "」");
            return;
        }
        // 同一平台可能有多条脚本声明（两个聚合源都带 tx/wy/kg/kw/mg），逐条尝试：
        // 一条给出地址就用，全失败才报错。这样"切到后面的源就都失败"不会发生。
        final List<String> scriptIds = new ArrayList<>();
        List<String> declared = platformScripts.get(track.source);
        if (declared != null) scriptIds.addAll(declared);
        if (scriptIds.isEmpty() && !TextUtils.isEmpty(source.scriptId)) scriptIds.add(source.scriptId);
        resolveWithScripts(track, quality, callback, timeoutMs, scriptIds, 0, null);
    }

    /** 按顺序在声明了该平台的脚本之间尝试，直到有一条解析出地址 */
    private void resolveWithScripts(final MusicTrack track, final String quality,
                                    final UrlCallback callback, final long timeoutMs,
                                    final List<String> scriptIds, final int index,
                                    final String lastError) {
        if (index >= scriptIds.size()) {
            callback.onError(TextUtils.isEmpty(lastError) ? "所有音源均无法解析" : lastError);
            return;
        }
        final String scriptId = scriptIds.get(index);
        final String requestKey = "q" + (++requestSeq);
        final UrlCallback chained = new UrlCallback() {
            @Override
            public void onSuccess(String url) {
                callback.onSuccess(url);
            }

            @Override
            public void onError(String message) {
                // 这条脚本失败，静默切到下一条，别把中间失败抛给上层触发跨平台回退
                resolveWithScripts(track, quality, callback, timeoutMs, scriptIds, index + 1, message);
            }
        };
        pendingUrls.put(requestKey, chained);
        Runnable timeout = new Runnable() {
            @Override
            public void run() {
                pendingUrls.remove(requestKey);
                pendingTimeouts.remove(requestKey);
                chained.onError("解析超时");
            }
        };
        pendingTimeouts.put(requestKey, timeout);
        mainHandler.postDelayed(timeout, timeoutMs > 0 ? timeoutMs : RESOLVE_TIMEOUT_MS);

        jsExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    JSONObject info = new JSONObject();
                    info.put("type", quality);
                    JSONObject musicInfo = new JSONObject();
                    musicInfo.put("id", track.id);
                    // 各平台取的字段名不一样：kg 用 hash，tx/wy/kw/mg 用 songmid。
                    // 少一个字段，脚本就会拼出 id=undefined 的地址，所以几个别名一起给。
                    musicInfo.put("songmid", track.id);
                    musicInfo.put("hash", track.id);
                    musicInfo.put("songId", track.id);
                    musicInfo.put("copyrightId", track.id);
                    musicInfo.put("name", track.title);
                    musicInfo.put("singer", track.artist);
                    musicInfo.put("albumName", track.album);
                    musicInfo.put("source", track.source);
                    info.put("musicInfo", musicInfo);

                    JSONObject payload = new JSONObject();
                    payload.put("source", track.source);
                    payload.put("action", "musicUrl");
                    payload.put("info", info);

                    // 第 4 个参数指定脚本 id，preload 据此挑该脚本 on('request') 注册的 handler
                    String script = "__lx_dispatch__("
                            + JSONObject.quote("musicUrl") + ","
                            + JSONObject.quote(payload.toString()) + ","
                            + JSONObject.quote(requestKey) + ","
                            + JSONObject.quote(scriptId) + ")";
                    evaluateOrThrow(script, "lx-dispatch.js");
                    pumpJobs();
                } catch (Throwable th) {
                    failPending(requestKey, message(th));
                }
            }
        });
    }

    /** 配置变更（切日/夜重建）时复用引擎：旧页面先摘掉监听，新页面 reattach 后继续接收结果 */
    public void detachListener() {
        this.listener = null;
    }

    /** 复用引擎：绑定新页面监听；已有音源时立即补一次 onReady，加载中的等原加载回调即可 */
    public void reattach(Listener newListener) {
        this.listener = newListener;
        if (destroyed) return;
        if (newListener != null && !sources.isEmpty()) {
            newListener.onReady(getSources());
        }
    }

    public boolean isDestroyed() {
        return destroyed;
    }

    public void destroy() {
        if (destroyed) return;
        destroyed = true;
        mainHandler.removeCallbacksAndMessages(null);
        for (Map.Entry<String, UrlCallback> entry : pendingUrls.entrySet()) {
            UrlCallback callback = entry.getValue();
            if (callback != null) callback.onError("音源已关闭");
        }
        pendingUrls.clear();
        pendingTimeouts.clear();
        activeCalls.clear();
        platformScripts.clear();
        try {
            httpClient.dispatcher().cancelAll();
        } catch (Throwable ignored) {
        }
        jsExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    if (ctx != null) {
                        ctx.destroy();
                        ctx = null;
                    }
                } catch (Throwable th) {
                    LOG.i("echo-lx-destroy-error " + message(th));
                } finally {
                    jsExecutor.shutdown();
                }
            }
        });
    }

    private void ensureContext() {
        if (ctx != null) return;
        QuickJSContext context = QuickJSContext.create();
        context.setConsole(new QuickJSContext.Console() {
            @Override
            public void log(String s) {
                LOG.i("echo-lx " + s);
            }

            @Override
            public void info(String s) {
                LOG.i("echo-lx " + s);
            }

            @Override
            public void warn(String s) {
                LOG.i("echo-lx " + s);
            }

            @Override
            public void error(String s) {
                LOG.i("echo-lx " + s);
            }
        });
        context.setProperty(context.getGlobalObject(), "__lx_native_call__", new JSCallFunction() {
            @Override
            public Object call(Object... args) {
                String action = args.length > 0 && args[0] != null ? String.valueOf(args[0]) : "";
                String payload = args.length > 1 && args[1] != null ? String.valueOf(args[1]) : "";
                try {
                    return handleNative(action, payload);
                } catch (Throwable th) {
                    LOG.i("echo-lx-native-error " + action + " " + message(th));
                    return null;
                }
            }
        });
        this.ctx = context;
    }

    private Object handleNative(String action, String payload) throws Exception {
        switch (action) {
            case "send":
                handleSend(payload);
                return null;
            case "request":
                handleRequest(payload);
                return null;
            case "cancel":
                cancelRequest(payload);
                return null;
            case "result":
                handleResult(payload);
                return null;
            case "md5":
                return MD5.encode(payload);
            case "b64encode":
                return base64EncodeBinary(payload);
            case "b64decode":
                return base64DecodeBinary(payload);
            case "random":
                return randomBase64(payload);
            case "aes":
                return aesEncrypt(payload);
            case "rsa":
                return rsaEncrypt(payload);
            default:
                return null;
        }
    }

    private void handleSend(String payload) throws Exception {
        JSONObject event = new JSONObject(payload);
        String name = event.optString("name");
        if (!"inited".equals(name)) return;
        JSONObject data = event.optJSONObject("data");
        if (data == null) return;
        if (!data.optBoolean("status", true)) {
            String message = data.optString("message", "音源初始化失败");
            notifyError(message);
            return;
        }
        JSONObject sourceJson = data.optJSONObject("sources");
        if (sourceJson == null) return;
        String scriptId = event.optString("scriptId", currentScriptId);
        String scriptName = event.optString("scriptName", currentScriptName);
        Iterator<String> keys = sourceJson.keys();
        while (keys.hasNext()) {
            String id = keys.next();
            JSONObject item = sourceJson.optJSONObject(id);
            if (item == null) continue;
            if (!"music".equals(item.optString("type"))) continue;
            String sourceName = item.optString("name", id);
            boolean aggregate = item.optBoolean("aggregate",
                    MusicSourceBalancer.isAggregate(id, sourceName, scriptName));
            sources.put(id, new SourceInfo(id, sourceName, scriptId, scriptName,
                    toStringList(item.optJSONArray("actions")),
                    toStringList(item.optJSONArray("qualitys")), aggregate));
            List<String> ids = platformScripts.get(id);
            if (ids == null) {
                ids = Collections.synchronizedList(new ArrayList<String>());
                platformScripts.put(id, ids);
            }
            if (!ids.contains(scriptId)) ids.add(scriptId);
        }
        mainHandler.removeCallbacks(readyFallback);
        notifyReady();
    }

    private void handleResult(String payload) throws Exception {
        JSONObject result = new JSONObject(payload);
        String requestKey = result.optString("requestKey");
        UrlCallback callback = pendingUrls.remove(requestKey);
        Runnable timeout = pendingTimeouts.remove(requestKey);
        if (timeout != null) mainHandler.removeCallbacks(timeout);
        if (callback == null) return;
        if (result.has("error")) {
            final String error = result.optString("error");
            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    callback.onError(TextUtils.isEmpty(error) ? "解析失败" : error);
                }
            });
            return;
        }
        Object data = result.opt("data");
        String url = null;
        if (data instanceof JSONObject) url = ((JSONObject) data).optString("url");
        else if (data instanceof String) url = (String) data;
        if (TextUtils.isEmpty(url)) {
            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    callback.onError("音源没有返回播放地址");
                }
            });
            return;
        }
        final String finalUrl = url;
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                callback.onSuccess(finalUrl);
            }
        });
    }

    /**
     * 请求入口。异常必须在这里就地兜住：{@code handleNative} 的 catch 只会返回
     * null，JS 侧的回调就永远等不到，而很多脚本的 inited 是挂在请求回调里的，
     * 一次没回就再也不会声明平台。
     */
    private void handleRequest(String payload) {
        try {
            startRequest(payload);
        } catch (Throwable th) {
            String requestKey = "";
            try {
                requestKey = new JSONObject(payload).optString("requestKey");
            } catch (Throwable ignored) {
            }
            LOG.i("echo-lx-request-error " + message(th));
            if (!TextUtils.isEmpty(requestKey)) sendResponse(requestKey, message(th), null);
        }
    }

    private void startRequest(String payload) throws Exception {
        JSONObject requestJson = new JSONObject(payload);
        final String requestKey = requestJson.optString("requestKey");
        String url = requestJson.optString("url");
        if (TextUtils.isEmpty(url)) {
            sendResponse(requestKey, "empty url", null);
            return;
        }
        JSONObject options = requestJson.optJSONObject("options");
        if (options == null) options = new JSONObject();
        String method = options.optString("method", "get").toUpperCase(Locale.ROOT);
        if (TextUtils.isEmpty(method)) method = "GET";
        String body = options.optString("body", null);
        String contentType = "application/json; charset=utf-8";
        JSONObject headers = options.optJSONObject("headers");
        JSONObject form = options.optJSONObject("form");
        if (form != null) {
            body = buildForm(form);
            contentType = "application/x-www-form-urlencoded; charset=utf-8";
        }

        Request.Builder builder = new Request.Builder().url(url);
        if (headers != null) {
            Iterator<String> keys = headers.keys();
            while (keys.hasNext()) {
                String name = keys.next();
                String value = headers.optString(name);
                if (name == null || value == null) continue;
                builder.addHeader(name, value);
                if ("content-type".equalsIgnoreCase(name)) contentType = value;
            }
        }
        RequestBody requestBody = null;
        if (!"GET".equals(method)) {
            requestBody = RequestBody.create(MediaType.parse(contentType), body == null ? "" : body);
        }
        Call call;
        try {
            builder.method(method, requestBody);
            call = httpClient.newCall(builder.build());
        } catch (Throwable th) {
            sendResponse(requestKey, message(th), null);
            return;
        }
        activeCalls.put(requestKey, call);
        call.enqueue(new Callback() {
            @Override
            public void onFailure(Call call, java.io.IOException e) {
                activeCalls.remove(requestKey);
                sendResponse(requestKey, message(e), null);
            }

            @Override
            public void onResponse(Call call, Response response) {
                activeCalls.remove(requestKey);
                try (Response closeable = response) {
                    String text = closeable.body() == null ? "" : closeable.body().string();
                    JSONObject result = new JSONObject();
                    result.put("statusCode", closeable.code());
                    result.put("statusMessage", closeable.message());
                    JSONObject headerJson = new JSONObject();
                    for (String name : closeable.headers().names()) {
                        headerJson.put(name, closeable.header(name));
                    }
                    result.put("headers", headerJson);
                    // LX 的 resp.body 是解析好的对象，不是原始字符串：
                    // 脚本普遍直接写 resp.body.xxx，给字符串会拿到 undefined
                    result.put("body", parseBody(text));
                    result.put("raw", text);
                    sendResponse(requestKey, null, result.toString());
                } catch (Throwable th) {
                    sendResponse(requestKey, message(th), null);
                }
            }
        });
    }

    private void cancelRequest(String requestKey) {
        Call call = activeCalls.remove(requestKey);
        if (call != null) {
            try {
                call.cancel();
            } catch (Throwable ignored) {
            }
        }
    }

    private void sendResponse(final String requestKey, final String error, final String responseJson) {
        if (destroyed) return;
        try {
            jsExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    if (ctx == null) return;
                    String script = "__lx_response__("
                            + JSONObject.quote(requestKey) + ","
                            + (error == null ? "null" : JSONObject.quote(error)) + ","
                            + (responseJson == null ? "null" : JSONObject.quote(responseJson)) + ")";
                    evaluate(script, "lx-response.js");
                    pumpJobs();
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /** 在 JS 线程上求值；异常只记日志，不让它掀翻整条回调链 */
    private void evaluate(String script, String file) {
        QuickJSContext context = ctx;
        if (context == null) return;
        try {
            context.evaluate(script, file);
        } catch (Throwable th) {
            LOG.i("echo-lx-eval-error " + file + " " + message(th));
        }
    }

    /** 加载脚本时用：异常要冒出来，才能记到对应脚本头上 */
    private void evaluateOrThrow(String script, String file) {
        QuickJSContext context = ctx;
        if (context == null) throw new IllegalStateException("JS 上下文未初始化");
        context.evaluate(script, file);
    }

    /**
     * 再求值一次，把上一轮排队的 Promise 微任务跑完。
     *
     * <p>QuickJS 不会自动执行 job 队列，wrapper 只在 evaluate 里排空；
     * 不同版本排空发生在求值前还是求值后不确定，所以两头各补一次。</p>
     */
    private void pumpJobs() {
        evaluate("0", "lx-pump.js");
    }

    private void failPending(String requestKey, String error) {
        UrlCallback callback = pendingUrls.remove(requestKey);
        Runnable timeout = pendingTimeouts.remove(requestKey);
        if (timeout != null) mainHandler.removeCallbacks(timeout);
        if (callback != null) {
            final String message = error;
            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    callback.onError(message);
                }
            });
        }
    }

    private void notifyReady() {
        final List<SourceInfo> list = new ArrayList<>(sources.values());
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (!destroyed && listener != null) listener.onReady(list);
            }
        });
    }

    private void notifyError(final String message) {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (!destroyed && listener != null) listener.onError(message);
            }
        });
    }

    private String readAsset(String path) throws Exception {
        java.io.InputStream input = context.getAssets().open(path);
        try {
            java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int length;
            while ((length = input.read(buffer)) != -1) output.write(buffer, 0, length);
            return new String(output.toByteArray(), "UTF-8");
        } finally {
            input.close();
        }
    }

    /**
     * 能解析成 JSON 就返回对象/数组，否则原样返回字符串。
     *
     * <p>LX 里 {@code resp.body} 就是这个语义：接口返回 JSON 时脚本直接
     * 点属性，返回 HTML/纯文本时当字符串用。两边都得照顾到。</p>
     */
    private static Object parseBody(String text) {
        if (TextUtils.isEmpty(text)) return "";
        String trimmed = text.trim();
        try {
            if (trimmed.startsWith("{")) return new JSONObject(trimmed);
            if (trimmed.startsWith("[")) return new JSONArray(trimmed);
        } catch (Throwable ignored) {
            // 不是合法 JSON，按文本处理
        }
        return text;
    }

    private static List<String> toStringList(JSONArray array) {        List<String> list = new ArrayList<>();
        if (array == null) return list;
        for (int i = 0; i < array.length(); i++) {
            String value = array.optString(i);
            if (!TextUtils.isEmpty(value)) list.add(value);
        }
        return list;
    }

    private static String buildForm(JSONObject form) throws Exception {
        StringBuilder builder = new StringBuilder();
        Iterator<String> keys = form.keys();
        while (keys.hasNext()) {
            String name = keys.next();
            if (builder.length() > 0) builder.append('&');
            builder.append(java.net.URLEncoder.encode(name, "UTF-8"));
            builder.append('=');
            builder.append(java.net.URLEncoder.encode(form.optString(name), "UTF-8"));
        }
        return builder.toString();
    }

    private static String base64EncodeBinary(String text) {
        byte[] bytes = new byte[text.length()];
        for (int i = 0; i < text.length(); i++) bytes[i] = (byte) (text.charAt(i) & 0xff);
        return Base64.encodeToString(bytes, Base64.NO_WRAP);
    }

    private static String base64DecodeBinary(String text) {
        byte[] bytes = Base64.decode(text, Base64.DEFAULT);
        return new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1);
    }

    private static String randomBase64(String size) {
        int length;
        try {
            length = Integer.parseInt(size);
        } catch (Throwable th) {
            length = 16;
        }
        if (length <= 0 || length > 1024) length = 16;
        byte[] bytes = new byte[length];
        new SecureRandom().nextBytes(bytes);
        return Base64.encodeToString(bytes, Base64.NO_WRAP);
    }

    private static String aesEncrypt(String payload) throws Exception {
        JSONObject json = new JSONObject(payload);
        String mode = json.optString("mode", "aes-128-cbc");
        byte[] input = Base64.decode(json.optString("input"), Base64.DEFAULT);
        byte[] key = normalize(Base64.decode(json.optString("key"), Base64.DEFAULT), 16);
        String ivText = json.optString("iv");
        byte[] iv = TextUtils.isEmpty(ivText) ? null : normalize(Base64.decode(ivText, Base64.DEFAULT), 16);
        String transformation = mode.contains("ecb") ? "AES/ECB/PKCS5Padding" : "AES/CBC/PKCS5Padding";
        Cipher cipher = Cipher.getInstance(transformation);
        SecretKeySpec keySpec = new SecretKeySpec(key, "AES");
        if (iv == null) cipher.init(Cipher.ENCRYPT_MODE, keySpec);
        else cipher.init(Cipher.ENCRYPT_MODE, keySpec, new IvParameterSpec(iv));
        return Base64.encodeToString(cipher.doFinal(input), Base64.NO_WRAP);
    }

    private static String rsaEncrypt(String payload) throws Exception {
        JSONObject json = new JSONObject(payload);
        return Crypto.rsa(true, true, json.optString("input"), true, json.optString("key"), true);
    }

    private static byte[] normalize(byte[] source, int size) {
        if (source == null) return new byte[size];
        if (source.length == size) return source;
        return Arrays.copyOf(source, size);
    }

    private static String message(Throwable th) {
        if (th == null) return "unknown error";
        String message = th.getMessage();
        return TextUtils.isEmpty(message) ? th.getClass().getSimpleName() : message;
    }
}
