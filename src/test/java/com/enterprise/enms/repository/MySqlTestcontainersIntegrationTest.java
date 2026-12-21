package com.enterprise.enms.repository;

import com.enterprise.enms.database.DatabaseConnection;
import com.enterprise.enms.database.DatabaseInitializer;
import com.enterprise.enms.models.DeviceCategory;
import com.enterprise.enms.models.NetworkConnection;
import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.NetworkGraph;
import com.enterprise.enms.security.AuditService;
import com.enterprise.enms.security.AuthenticationService;
import com.enterprise.enms.security.Role;
import com.enterprise.enms.security.UserSession;
import com.enterprise.enms.services.InventoryImportService;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
class MySqlTestcontainersIntegrationTest {

    @Container
    @SuppressWarnings("resource")
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("enterprise_network_db")
            .withUsername("enms")
            .withPassword("enms_test_pwd");

    @Test
    void schemaInitializationImportAndAuthWorkAgainstRealMySql() throws Exception {
        DatabaseConnection dbConn = new DatabaseConnection(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        assertTrue(dbConn.testConnection());

        DatabaseInitializer initializer = new DatabaseInitializer(dbConn);
        initializer.initializeSchema();

        DeviceRepository repo = new DeviceRepository(dbConn);
        InventoryImportService importer = new InventoryImportService(dbConn, repo);

        NetworkGraph graph = new NetworkGraph();
        graph.addDevice(new NetworkDevice("r1", "CoreRouter", "2911", "ROUTER", DeviceCategory.ROUTER));
        graph.addDevice(new NetworkDevice("s1", "AccessSwitch", "2960", "SWITCH", DeviceCategory.SWITCH));
        graph.addConnection(new NetworkConnection("c1", "CoreRouter", "Gi0/0", "AccessSwitch", "Gi0/1", "ETHERNET", true));

        InventoryImportService.ImportResult res = importer.importTopology(graph);
        assertEquals(2, res.devicesSaved());

        NetworkGraph loaded = repo.loadNetworkGraph();
        assertEquals(2, loaded.getDeviceCount());
        assertEquals(1, loaded.getConnectionCount());

        AuditService audit = new AuditService(dbConn);
        AuthenticationService auth = new AuthenticationService(dbConn, audit);
        Optional<UserSession> session = auth.authenticate("admin", "Admin@123!".toCharArray());
        assertTrue(session.isPresent());
        assertEquals(Role.ADMINISTRATOR, session.get().role());
    }
}
