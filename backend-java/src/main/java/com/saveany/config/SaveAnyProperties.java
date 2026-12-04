package com.saveany.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "saveany")
public class SaveAnyProperties {

    private String downloadDir = "./downloads";
    private String jwtSecret = "saveany-dev-secret-change-in-production";
    private int jwtExpireHours = 72;

    /** OpenAI-compatible API key (AI_API_KEY preferred; falls back to DEEPSEEK_API_KEY). */
    private String aiApiKey = "";
    private String aiBaseUrl = "";
    private String aiModel = "";

    /** Legacy DeepSeek-specific bindings (still supported). */
    private String deepseekApiKey = "";
    private String deepseekBaseUrl = "https://api.deepseek.com";
    private String deepseekModel = "deepseek-chat";

    private String frontendUrl = "http://localhost:5173";
    private String stripeSecretKey = "";
    private String stripeWebhookSecret = "";
    private String stripePriceIdMonthly = "";
    private String ytdlpPath = "yt-dlp";
    private String ffmpegPath = "ffmpeg";
    private String ffprobePath = "ffprobe";
    private String cookiesFile = "";
    private String cookiesFromBrowser = "edge";
    private int freeDailySummaryLimit = 3;
    private String whisperCli = "";
    private String whisperPython = "";
    /** Optional HTTP ASR endpoint (POST multipart wav). */
    private String asrHttpUrl = "";
    private String asrHttpToken = "";
    private String meetingDir = "./data/meetings";
    private boolean requireStrongJwt = true;

    public String getDownloadDir() {
        return downloadDir;
    }

    public void setDownloadDir(String downloadDir) {
        this.downloadDir = downloadDir;
    }

    public String getJwtSecret() {
        return firstNonBlank(envOrProp("JWT_SECRET"), jwtSecret);
    }

    public void setJwtSecret(String jwtSecret) {
        this.jwtSecret = jwtSecret;
    }

    public int getJwtExpireHours() {
        return jwtExpireHours;
    }

    public void setJwtExpireHours(int jwtExpireHours) {
        this.jwtExpireHours = jwtExpireHours;
    }

    public String getAiApiKey() {
        return firstNonBlank(
                envOrProp("AI_API_KEY"),
                envOrProp("DEEPSEEK_API_KEY"),
                aiApiKey,
                deepseekApiKey);
    }

    public void setAiApiKey(String aiApiKey) {
        this.aiApiKey = aiApiKey;
    }

    public String getAiBaseUrl() {
        String v = firstNonBlank(
                envOrProp("AI_BASE_URL"),
                envOrProp("DEEPSEEK_BASE_URL"),
                aiBaseUrl,
                deepseekBaseUrl);
        return v.isEmpty() ? "https://api.deepseek.com" : v;
    }

    public void setAiBaseUrl(String aiBaseUrl) {
        this.aiBaseUrl = aiBaseUrl;
    }

    public String getAiModel() {
        String v = firstNonBlank(
                envOrProp("AI_MODEL"),
                envOrProp("DEEPSEEK_MODEL"),
                aiModel,
                deepseekModel);
        return v.isEmpty() ? "deepseek-chat" : v;
    }

    public void setAiModel(String aiModel) {
        this.aiModel = aiModel;
    }

    /** @deprecated use {@link #getAiApiKey()} */
    public String getDeepseekApiKey() {
        return getAiApiKey();
    }

    public void setDeepseekApiKey(String deepseekApiKey) {
        this.deepseekApiKey = deepseekApiKey;
    }

    /** @deprecated use {@link #getAiBaseUrl()} */
    public String getDeepseekBaseUrl() {
        return getAiBaseUrl();
    }

    public void setDeepseekBaseUrl(String deepseekBaseUrl) {
        this.deepseekBaseUrl = deepseekBaseUrl;
    }

    /** @deprecated use {@link #getAiModel()} */
    public String getDeepseekModel() {
        return getAiModel();
    }

    public void setDeepseekModel(String deepseekModel) {
        this.deepseekModel = deepseekModel;
    }

    public String getFrontendUrl() {
        return firstNonBlank(envOrProp("FRONTEND_URL"), frontendUrl);
    }

    public void setFrontendUrl(String frontendUrl) {
        this.frontendUrl = frontendUrl;
    }

    public String getStripeSecretKey() {
        return firstNonBlank(envOrProp("STRIPE_SECRET_KEY"), stripeSecretKey);
    }

    public void setStripeSecretKey(String stripeSecretKey) {
        this.stripeSecretKey = stripeSecretKey;
    }

    public String getStripeWebhookSecret() {
        return firstNonBlank(envOrProp("STRIPE_WEBHOOK_SECRET"), stripeWebhookSecret);
    }

    public void setStripeWebhookSecret(String stripeWebhookSecret) {
        this.stripeWebhookSecret = stripeWebhookSecret;
    }

    public String getStripePriceIdMonthly() {
        return firstNonBlank(envOrProp("STRIPE_PRICE_ID_MONTHLY"), stripePriceIdMonthly);
    }

    public void setStripePriceIdMonthly(String stripePriceIdMonthly) {
        this.stripePriceIdMonthly = stripePriceIdMonthly;
    }

    public String getYtdlpPath() {
        return firstNonBlank(envOrProp("YTDLP_PATH"), ytdlpPath);
    }

    public void setYtdlpPath(String ytdlpPath) {
        this.ytdlpPath = ytdlpPath;
    }

    public String getFfmpegPath() {
        return firstNonBlank(envOrProp("FFMPEG_PATH"), ffmpegPath);
    }

    public void setFfmpegPath(String ffmpegPath) {
        this.ffmpegPath = ffmpegPath;
    }

    public String getFfprobePath() {
        return firstNonBlank(envOrProp("FFPROBE_PATH"), ffprobePath);
    }

    public void setFfprobePath(String ffprobePath) {
        this.ffprobePath = ffprobePath;
    }

    public String getCookiesFile() {
        return firstNonBlank(envOrProp("YTDLP_COOKIES_FILE"), cookiesFile);
    }

    public void setCookiesFile(String cookiesFile) {
        this.cookiesFile = cookiesFile;
    }

    public String getCookiesFromBrowser() {
        return firstNonBlank(envOrProp("YTDLP_COOKIES_FROM_BROWSER"), cookiesFromBrowser);
    }

    public void setCookiesFromBrowser(String cookiesFromBrowser) {
        this.cookiesFromBrowser = cookiesFromBrowser;
    }

    public int getFreeDailySummaryLimit() {
        return freeDailySummaryLimit;
    }

    public void setFreeDailySummaryLimit(int freeDailySummaryLimit) {
        this.freeDailySummaryLimit = freeDailySummaryLimit;
    }

    public String getWhisperCli() {
        return firstNonBlank(envOrProp("WHISPER_CLI"), whisperCli);
    }

    public void setWhisperCli(String whisperCli) {
        this.whisperCli = whisperCli;
    }

    public String getWhisperPython() {
        return firstNonBlank(envOrProp("WHISPER_PYTHON"), whisperPython);
    }

    public void setWhisperPython(String whisperPython) {
        this.whisperPython = whisperPython;
    }

    public String getAsrHttpUrl() {
        return firstNonBlank(envOrProp("ASR_HTTP_URL"), asrHttpUrl);
    }

    public void setAsrHttpUrl(String asrHttpUrl) {
        this.asrHttpUrl = asrHttpUrl;
    }

    public String getAsrHttpToken() {
        return firstNonBlank(envOrProp("ASR_HTTP_TOKEN"), asrHttpToken);
    }

    public void setAsrHttpToken(String asrHttpToken) {
        this.asrHttpToken = asrHttpToken;
    }

    public String getMeetingDir() {
        return meetingDir;
    }

    public void setMeetingDir(String meetingDir) {
        this.meetingDir = meetingDir;
    }

    public boolean isRequireStrongJwt() {
        String env = envOrProp("REQUIRE_STRONG_JWT");
        if (env != null && !env.isEmpty()) {
            return !"false".equalsIgnoreCase(env) && !"0".equals(env);
        }
        return requireStrongJwt;
    }

    public void setRequireStrongJwt(boolean requireStrongJwt) {
        this.requireStrongJwt = requireStrongJwt;
    }

    private static String envOrProp(String key) {
        String env = System.getenv(key);
        if (env != null && !env.trim().isEmpty()) {
            return env.trim();
        }
        return System.getProperty(key);
    }

    private static String firstNonBlank(String... values) {
        if (values == null) {
            return "";
        }
        for (String v : values) {
            if (v != null && !v.trim().isEmpty()) {
                return v.trim();
            }
        }
        return "";
    }
}
