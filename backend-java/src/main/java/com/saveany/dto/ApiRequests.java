package com.saveany.dto;

import javax.validation.constraints.NotBlank;

public final class ApiRequests {

    private ApiRequests() {
    }

    public static class UrlRequest {
        @NotBlank
        private String url;

        public String getUrl() {
            return url;
        }

        public void setUrl(String url) {
            this.url = url;
        }
    }

    public static class DownloadRequest {
        @NotBlank
        private String url;
        private String format_id = "bestvideo+bestaudio/best";

        public String getUrl() {
            return url;
        }

        public void setUrl(String url) {
            this.url = url;
        }

        public String getFormat_id() {
            return format_id;
        }

        public void setFormat_id(String format_id) {
            this.format_id = format_id;
        }
    }

    public static class AuthRequest {
        @NotBlank
        private String email;
        @NotBlank
        private String password;

        public String getEmail() {
            return email;
        }

        public void setEmail(String email) {
            this.email = email;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }
    }

    public static class SummarizeRequest {
        @NotBlank
        private String url;
        private String language = "zh";

        public String getUrl() {
            return url;
        }

        public void setUrl(String url) {
            this.url = url;
        }

        public String getLanguage() {
            return language;
        }

        public void setLanguage(String language) {
            this.language = language;
        }
    }

    public static class ChatRequest {
        @NotBlank
        private String url;
        @NotBlank
        private String question;
        private String subtitle_text = "";

        public String getUrl() {
            return url;
        }

        public void setUrl(String url) {
            this.url = url;
        }

        public String getQuestion() {
            return question;
        }

        public void setQuestion(String question) {
            this.question = question;
        }

        public String getSubtitle_text() {
            return subtitle_text;
        }

        public void setSubtitle_text(String subtitle_text) {
            this.subtitle_text = subtitle_text;
        }
    }

    public static class CheckoutRequest {
        private String plan_type = "monthly";

        public String getPlan_type() {
            return plan_type;
        }

        public void setPlan_type(String plan_type) {
            this.plan_type = plan_type;
        }
    }

    public static class MeetingSummarizeRequest {
        @NotBlank
        private String job_id;

        public String getJob_id() {
            return job_id;
        }

        public void setJob_id(String job_id) {
            this.job_id = job_id;
        }
    }
}
