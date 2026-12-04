package com.saveany.model;

public class User {
    private Long id;
    private String email;
    private String passwordHash;
    private boolean vip;
    private String vipExpireAt;
    private int dailySummaryCount;
    private String lastSummaryDate;
    private String createdAt;
    private String updatedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public boolean isVip() {
        return vip;
    }

    public void setVip(boolean vip) {
        this.vip = vip;
    }

    public String getVipExpireAt() {
        return vipExpireAt;
    }

    public void setVipExpireAt(String vipExpireAt) {
        this.vipExpireAt = vipExpireAt;
    }

    public int getDailySummaryCount() {
        return dailySummaryCount;
    }

    public void setDailySummaryCount(int dailySummaryCount) {
        this.dailySummaryCount = dailySummaryCount;
    }

    public String getLastSummaryDate() {
        return lastSummaryDate;
    }

    public void setLastSummaryDate(String lastSummaryDate) {
        this.lastSummaryDate = lastSummaryDate;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }

    public String getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(String updatedAt) {
        this.updatedAt = updatedAt;
    }
}
