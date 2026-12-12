package com.enterprise.enms.repository;

import com.enterprise.enms.database.DatabaseConnection;
import com.enterprise.enms.database.DatabaseInitializer;
import com.enterprise.enms.models.DeviceCategory;
import com.enterprise.enms.models.NetworkConnection;
import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.NetworkGraph;
import com.enterprise.enms.models.NetworkInterface;
import com.enterprise.enms.services.InventoryImportService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DeviceRepositoryTest {

    private DatabaseConnection dbConn;
    private DeviceRepository repository;
    private InventoryImportService importService;

    @BeforeEach
    void setUp() throws Exception {
        dbConn = new DatabaseConnection("jdbc:h2:mem:enms_test;MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        new DatabaseInitializer(dbConn).initializeSchema();
        repository = new DeviceRepository(dbConn);
        importService = new InventoryImportService(dbConn, repository);
    }

    @Test
    void importsAndUpdatesNetworkGraphIdempotently() throws Exception {
        NetworkGraph graph = new NetworkGraph();

        NetworkDevice router = new NetworkDevice("dev-1", "Router0", "2911", "ROUTER", DeviceCategory.ROUTER);
        NetworkInterface rEth = new NetworkInterface("if-1", "GigabitEthernet0/0", "ETHERNET");
        rEth.setIpAddress("172.16.0.1");
        rEth.setSubnetMask("255.255.255.0");
        rEth.setPortUp(true);
        router.addInterface(rEth);

        NetworkDevice sw = new NetworkDevice("dev-2", "Switch0", "2960-24TT", "SWITCH", DeviceCategory.SWITCH);
        NetworkInterface swEth = new NetworkInterface("if-2", "FastEthernet0/1", "ETHERNET");
        swEth.setPortUp(true);
        sw.addInterface(swEth);

        graph.addDevice(router);
        graph.addDevice(sw);
        graph.addConnection(new NetworkConnection("link-1", "Router0", "GigabitEthernet0/0",
                "Switch0", "FastEthernet0/1", "ETHERNET_STRAIGHT", true));

        InventoryImportService.ImportResult first = importService.importTopology(graph);
        assertEquals(2, first.devicesSaved());
        assertEquals(2, first.interfacesSaved());
        assertEquals(1, first.ipsSaved());
        assertEquals(1, first.connectionsSaved());

        // Re-importing the same topology should update records rather than duplicate them.
        InventoryImportService.ImportResult second = importService.importTopology(graph);
        assertEquals(2, second.devicesSaved());
        assertEquals(2, repository.countDevices());
        assertEquals(1, repository.countConnections());

        List<NetworkDevice> persisted = repository.findAllDevices();
        assertEquals(2, persisted.size());
        assertEquals("172.16.0.1", persisted.get(0).getManagementIp());

        NetworkGraph loaded = repository.loadNetworkGraph();
        assertEquals(2, loaded.getDeviceCount());
        assertEquals(1, loaded.getConnectionCount());
        assertEquals(1, loaded.getDeviceByName("Router0").orElseThrow().getInterfaceCount());
    }
}
