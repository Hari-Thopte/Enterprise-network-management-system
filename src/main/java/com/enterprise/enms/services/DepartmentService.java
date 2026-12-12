package com.enterprise.enms.services;

import com.enterprise.enms.models.DeviceCategory;
import com.enterprise.enms.models.NetworkDevice;
import com.enterprise.enms.models.NetworkGraph;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Groups discovered devices by department and assigns infrastructure categories where appropriate.
 */
public class DepartmentService {

    public static final List<String> STANDARD_DEPARTMENTS = List.of(
            "Sales",
            "Human Resources",
            "Finance",
            "Public Relations",
            "IT",
            "Infrastructure",
            "Unassigned"
    );

    public void classifyDepartments(NetworkGraph graph) {
        if (graph == null) {
            return;
        }
        for (NetworkDevice device : graph.getDevices()) {
            if (device.getDepartmentName() != null && !"Unassigned".equals(device.getDepartmentName())) {
                continue;
            }
            device.setDepartmentName(inferDepartment(device));
        }
    }

    public Map<String, List<NetworkDevice>> groupByDepartment(NetworkGraph graph) {
        Map<String, List<NetworkDevice>> grouped = new LinkedHashMap<>();
        for (String dept : STANDARD_DEPARTMENTS) {
            grouped.put(dept, new java.util.ArrayList<>());
        }
        if (graph == null) {
            return grouped;
        }
        classifyDepartments(graph);
        for (NetworkDevice device : graph.getDevices()) {
            grouped.computeIfAbsent(device.getDepartmentName(), k -> new java.util.ArrayList<>()).add(device);
        }
        return grouped;
    }

    public Map<String, Long> countByDepartment(NetworkGraph graph) {
        return groupByDepartment(graph).entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        e -> (long) e.getValue().size(),
                        (a, b) -> a,
                        LinkedHashMap::new
                ));
    }

    private static String inferDepartment(NetworkDevice device) {
        String name = device.getName() != null ? device.getName().toLowerCase() : "";
        if (name.contains("sales")) {
            return "Sales";
        }
        if (name.contains("hr") || name.contains("human")) {
            return "Human Resources";
        }
        if (name.contains("finance")) {
            return "Finance";
        }
        if (name.contains("public") || name.contains("pr")) {
            return "Public Relations";
        }
        if (name.contains("it ") || name.startsWith("it")) {
            return "IT";
        }
        DeviceCategory cat = device.getCategory();
        if (cat == DeviceCategory.ROUTER || cat == DeviceCategory.MULTILAYER_SWITCH
                || cat == DeviceCategory.FIREWALL || cat == DeviceCategory.SERVER
                || cat == DeviceCategory.WIRELESS_CONTROLLER || cat == DeviceCategory.CLOUD) {
            return "Infrastructure";
        }
        return "Unassigned";
    }
}
