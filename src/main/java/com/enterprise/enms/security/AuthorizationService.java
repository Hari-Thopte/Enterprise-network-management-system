package com.enterprise.enms.security;

/**
 * Enforces role-based access control (RBAC) across ENMS operations.
 */
public class AuthorizationService {

    public boolean canRunCollectorsAndMonitoring(Role role) {
        return role == Role.ADMINISTRATOR || role == Role.NETWORK_ENGINEER;
    }

    public boolean canManageIncidentsAndApprovals(Role role) {
        return role == Role.ADMINISTRATOR || role == Role.NETWORK_ENGINEER;
    }

    public boolean canAcknowledgeAlerts(Role role) {
        return role == Role.ADMINISTRATOR || role == Role.NETWORK_ENGINEER;
    }

    public boolean canAccessCredentials(Role role) {
        return role == Role.ADMINISTRATOR || role == Role.NETWORK_ENGINEER;
    }

    public boolean canModifyDatabaseOrUsers(Role role) {
        return role == Role.ADMINISTRATOR;
    }

    public boolean canExportReports(Role role) {
        return role != null;
    }
}
