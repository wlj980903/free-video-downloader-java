package com.saveany.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "saveany")
public class SaveAnyProperties {

    private String downloadDir = "./downloads";
    private String jwtSecret = "saveany-dev-secret-change-in-production";
    private int jwtExpireHours = 72;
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
    private String meetingDir = "./data/meetings";

    public String getDownloadDir() {
        return downloadDir;
    }

    public void setDownloadDir(String downloadDir) {
        this.downloadDir = downloadDir;
    }

    public String getJwtSecret() {
        return firstNonBlank(System.getProperty("JWT_SECRET"), jwtSecret);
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

    public String getDeepseekApiKey() {
        return firstNonBlank(System.getProperty("DEEPSEEK_API_KEY"), deepseekApiKey);
    }

    public void setDeepseekApiKey(String deepseekApiKey) {
        this.deepseekApiKey = deepseekApiKey;
    }

    public String getDeepseekBaseUrl() {
        return firstNonBlank(System.getProperty("DEEPSEEK_BASE_URL"), deepseekBaseUrl);
    }

    public void setDeepseekBaseUrl(String deepseekBaseUrl) {
        this.deepseekBaseUrl = deepseekBaseUrl;
    }

    public String getDeepseekModel() {
        return firstNonBlank(System.getProperty("DEEPSEEK_MODEL"), deepseekModel);
    }

    public void setDeepseekModel(String deepseekModel) {
        this.deepseekModel = deepseekModel;
    }

    public String getFrontendUrl() {
        return firstNonBlank(System.getProperty("FRONTEND_URL"), frontendUrl);
    }

    public void setFrontendUrl(String frontendUrl) {
        this.frontendUrl = frontendUrl;
    }

    public String getStripeSecretKey() {
        return firstNonBlank(System.getProperty("STRIPE_SECRET_KEY"), stripeSecretKey);
    }

    public void setStripeSecretKey(String stripeSecretKey) {
        this.stripeSecretKey = stripeSecretKey;
    }

    public String getStripeWebhookSecret() {
        return firstNonBlank(System.getProperty("STRIPE_WEBHOOK_SECRET"), stripeWebhookSecret);
    }

    public void setStripeWebhookSecret(String stripeWebhookSecret) {
        this.stripeWebhookSecret = stripeWebhookSecret;
    }

    public String getStripePriceIdMonthly() {
        return firstNonBlank(System.getProperty("STRIPE_PRICE_ID_MONTHLY"), stripePriceIdMonthly);
    }

    public void setStripePriceIdMonthly(String stripePriceIdMonthly) {
        this.stripePriceIdMonthly = stripePriceIdMonthly;
    }

    public String getYtdlpPath() {
        return firstNonBlank(System.getProperty("YTDLP_PATH"), ytdlpPath);
    }

    public void setYtdlpPath(String ytdlpPath) {
        this.ytdlpPath = ytdlpPath;
    }

    public String getFfmpegPath() {
        return firstNonBlank(System.getProperty("FFMPEG_PATH"), ffmpegPath);
    }

    public void setFfmpegPath(String ffmpegPath) {
        this.ffmpegPath = ffmpegPath;
    }

    public String getFfprobePath() {
        return firstNonBlank(System.getProperty("FFPROBE_PATH"), ffprobePath);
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

    public String getMeetingDir() {
        return meetingDir;
    }

    public void setMeetingDir(String meetingDir) {
        this.meetingDir = meetingDir;
    }

    private static String envOrProp(String key) {
        String env = System.getenv(key);
        if (env != null && !env.trim().isEmpty()) {
            return env.trim();
        }
        return System.getProperty(key);
    }

    private static String firstNonBlank(String preferred, String fallback) {
        if (preferred != null && !preferred.trim().isEmpty()) {
            return preferred.trim();
        }
        return fallback == null ? "" : fallback;
    }
}
