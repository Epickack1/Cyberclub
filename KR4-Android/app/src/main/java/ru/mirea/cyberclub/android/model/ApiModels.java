package ru.mirea.cyberclub.android.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ApiModels {
    private ApiModels() {}

    public static final class LoginRequest {
        public final String email;
        public final String password;
        public final String clientType = "NATIVE";

        public LoginRequest(String email, String password) {
            this.email = email;
            this.password = password;
        }
    }

    public static final class RefreshRequest {
        public final String refreshToken;

        public RefreshRequest(String refreshToken) {
            this.refreshToken = refreshToken;
        }
    }

    public static final class AuthResponse {
        public String accessToken, refreshToken;
        public CurrentUser user;
    }

    public static final class CurrentUser {
        public String id, email, displayName;
        public Set<String> roles;
        public boolean enabled, mustChangePassword;
        public long version;

        public boolean has(String role) {
            return roles != null && roles.contains(role);
        }
    }

    public static final class Page<T> {
        public List<T> content;
        public int page, totalPages;
        public long totalElements;
    }

    public static final class Booking {
        public String id, clientNickname, clientFullName, stationName, stationType,
                startTime, endTime, status, statusTitle, riskTitle, comment;
        public long number, clientId, stationId, version, durationMinutes;
        public BigDecimal totalPrice;
        public boolean paid, archived;
        public List<String> tags;
    }

    public static final class Client {
        public long id;
        public String nickname, fullName;
    }

    public static final class Station {
        public long id, version;
        public String name, type, typeTitle, specs;
        public BigDecimal hourlyRate;
        public boolean active;
    }

    public static final class Note {
        public String id, body, authorName, createdAt;
        public boolean pinned, editable;
        public long version;
    }

    public static final class Analytics {
        public long totalBookings, activeBookings, archivedBookings, paidBookings;
        public BigDecimal averagePrice, completedRevenue;
        public Map<String, Long> byStation, byStatus, byRiskLevel;
    }

    public static final class ImportPreview {
        public int totalRows, validRows, invalidRows, toCreate, toUpdate;
        public List<RowIssue> issues;
    }

    public static final class RowIssue {
        public long row;
        public String field, message;
    }

    public static final class ImportResult {
        public int created, updated, skipped;
        public List<RowIssue> issues;
    }

    public static final class BulkResult {
        public int requested, succeeded;
        public List<BulkFailure> failures;
    }

    public static final class BulkFailure {
        public String id, message;
    }

    public static final class TempPassword {
        public String temporaryPassword;
    }

    public static final class Audit {
        public String actorEmail, eventType, entityType, entityId, summary, occurredAt;
    }
}
