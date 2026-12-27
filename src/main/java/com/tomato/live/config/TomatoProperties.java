package com.tomato.live.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "tomato")
public class TomatoProperties {

    private Jwt jwt = new Jwt();
    private Payment payment = new Payment();
    private Eval eval = new Eval();
    private Dispatch dispatch = new Dispatch();
    private RateLimit rateLimit = new RateLimit();
    private Admin admin = new Admin();
    private Security security = new Security();

    public Jwt getJwt() { return jwt; }
    public void setJwt(Jwt jwt) { this.jwt = jwt; }
    public Payment getPayment() { return payment; }
    public void setPayment(Payment payment) { this.payment = payment; }
    public Eval getEval() { return eval; }
    public void setEval(Eval eval) { this.eval = eval; }
    public Dispatch getDispatch() { return dispatch; }
    public void setDispatch(Dispatch dispatch) { this.dispatch = dispatch; }
    public RateLimit getRateLimit() { return rateLimit; }
    public void setRateLimit(RateLimit rateLimit) { this.rateLimit = rateLimit; }
    public Admin getAdmin() { return admin; }
    public void setAdmin(Admin admin) { this.admin = admin; }
    public Security getSecurity() { return security; }
    public void setSecurity(Security security) { this.security = security; }

    public static class Jwt {
        private String secret;
        private long expirationSeconds = 3600;

        public String getSecret() { return secret; }
        public void setSecret(String secret) { this.secret = secret; }
        public long getExpirationSeconds() { return expirationSeconds; }
        public void setExpirationSeconds(long expirationSeconds) { this.expirationSeconds = expirationSeconds; }
    }

    public static class Payment {
        private String webhookSecret = "whsec_aiopen_r2_test";
        private long toleranceSeconds = 300;

        public String getWebhookSecret() { return webhookSecret; }
        public void setWebhookSecret(String webhookSecret) { this.webhookSecret = webhookSecret; }
        public long getToleranceSeconds() { return toleranceSeconds; }
        public void setToleranceSeconds(long toleranceSeconds) { this.toleranceSeconds = toleranceSeconds; }
    }

    public static class Eval {
        private boolean enabled = false;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
    }

    public static class Dispatch {
        private double radiusMeters = 5000;
        private int offerTimeoutSeconds = 30;
        private int riderOfflineSeconds = 60;
        private double averageRiderSpeedKmh = 25;
        private int prepBufferMinutes = 5;
        private int staleLocationSeconds = 45;
        private int staleLocationBufferMinutes = 3;

        public double getRadiusMeters() { return radiusMeters; }
        public void setRadiusMeters(double radiusMeters) { this.radiusMeters = radiusMeters; }
        public int getOfferTimeoutSeconds() { return offerTimeoutSeconds; }
        public void setOfferTimeoutSeconds(int offerTimeoutSeconds) { this.offerTimeoutSeconds = offerTimeoutSeconds; }
        public int getRiderOfflineSeconds() { return riderOfflineSeconds; }
        public void setRiderOfflineSeconds(int riderOfflineSeconds) { this.riderOfflineSeconds = riderOfflineSeconds; }
        public double getAverageRiderSpeedKmh() { return averageRiderSpeedKmh; }
        public void setAverageRiderSpeedKmh(double averageRiderSpeedKmh) { this.averageRiderSpeedKmh = averageRiderSpeedKmh; }
        public int getPrepBufferMinutes() { return prepBufferMinutes; }
        public void setPrepBufferMinutes(int prepBufferMinutes) { this.prepBufferMinutes = prepBufferMinutes; }
        public int getStaleLocationSeconds() { return staleLocationSeconds; }
        public void setStaleLocationSeconds(int staleLocationSeconds) { this.staleLocationSeconds = staleLocationSeconds; }
        public int getStaleLocationBufferMinutes() { return staleLocationBufferMinutes; }
        public void setStaleLocationBufferMinutes(int staleLocationBufferMinutes) { this.staleLocationBufferMinutes = staleLocationBufferMinutes; }
    }

    public static class RateLimit {
        private boolean enabled = true;
        private int requestsPerMinute = 100;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public int getRequestsPerMinute() { return requestsPerMinute; }
        public void setRequestsPerMinute(int requestsPerMinute) { this.requestsPerMinute = requestsPerMinute; }
    }

    public static class Admin {
        private boolean seedEnabled = true;
        private String email = "admin@tomato.local";
        private String password = "";

        public boolean isSeedEnabled() { return seedEnabled; }
        public void setSeedEnabled(boolean seedEnabled) { this.seedEnabled = seedEnabled; }
        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }
        public String getPassword() { return password; }
        public void setPassword(String password) { this.password = password; }
    }

    public static class Security {
        private int maxFailedLogins = 5;
        private int lockoutMinutes = 15;
        private int resetTokenMinutes = 15;

        public int getMaxFailedLogins() { return maxFailedLogins; }
        public void setMaxFailedLogins(int maxFailedLogins) { this.maxFailedLogins = maxFailedLogins; }
        public int getLockoutMinutes() { return lockoutMinutes; }
        public void setLockoutMinutes(int lockoutMinutes) { this.lockoutMinutes = lockoutMinutes; }
        public int getResetTokenMinutes() { return resetTokenMinutes; }
        public void setResetTokenMinutes(int resetTokenMinutes) { this.resetTokenMinutes = resetTokenMinutes; }
    }
}
