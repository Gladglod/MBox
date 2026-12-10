package com.github.tvbox.osc.bean;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/**
 * GitHub Releases API（{@code /repos/{owner}/{repo}/releases/latest}）返回的单个发布版本。
 * 只声明用得到的字段，其余字段 Gson 会自动忽略。
 *
 * <p>注意：这里的字段全靠 Gson 反射填充，<b>每个字段都必须带 {@code @SerializedName}</b>，
 * 否则 release 包经 R8 混淆后字段被改名，JSON 里的原始字段名就映射不上 ——
 * 曾经就因此出现 {@code assets} 解析成 null、更新弹窗提示「没有匹配安装包」的问题。
 * 对应的 keep 规则在 app/proguard-rules.pro 里。</p>
 */
public class GithubRelease {

    /** 版本 tag，例如 {@code 2.0.1} 或 {@code v2.0.1} */
    @SerializedName("tag_name")
    public String tagName;

    /** 发布标题，可能为空 */
    @SerializedName("name")
    public String name;

    /** 更新说明（Markdown 原文） */
    @SerializedName("body")
    public String body;

    /** 网页地址，用于「在浏览器中打开」 */
    @SerializedName("html_url")
    public String htmlUrl;

    @SerializedName("published_at")
    public String publishedAt;

    @SerializedName("prerelease")
    public boolean prerelease;

    @SerializedName("draft")
    public boolean draft;

    @SerializedName("assets")
    public List<Asset> assets;

    /** 发布包（每个 flavor 一个 apk） */
    public static class Asset {
        @SerializedName("name")
        public String name;

        @SerializedName("browser_download_url")
        public String downloadUrl;

        /** 字节数，用于断点复用与下载完成校验 */
        @SerializedName("size")
        public long size;

        /** 包名缺失（混淆 / 字段被裁）时的兜底：从下载链接里取文件名 */
        public String fileName() {
            if (name != null && name.length() > 0) return name;
            if (downloadUrl == null) return "";
            int slash = downloadUrl.lastIndexOf('/');
            return slash < 0 ? downloadUrl : downloadUrl.substring(slash + 1);
        }
    }
}
