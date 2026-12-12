package com.enterprise.enms.services;

import com.enterprise.enms.models.NetworkGraph;

import java.util.ArrayDeque;
import java.util.LinkedHashSet;
import java.util.Queue;
import java.util.Set;

/**
 * Computes downstream impact analysis when a core device fails (Module 4).
 */
public class ImpactAnalysisService {

    public Set<String> computeImpactedDevices(NetworkGraph graph, String failedDeviceName) {
        if (graph == null || failedDeviceName == null || graph.getDeviceByName(failedDeviceName).isEmpty()) {
            return Set.of();
        }
        Set<String> visited = new LinkedHashSet<>();
        Queue<String> queue = new ArrayDeque<>();
        visited.add(failedDeviceName);
        queue.add(failedDeviceName);

        while (!queue.isEmpty()) {
            String curr = queue.poll();
            for (String neighbor : graph.getNeighbors(curr)) {
                if (visited.add(neighbor)) {
                    queue.add(neighbor);
                }
            }
        }
        visited.remove(failedDeviceName);
        return visited;
    }
}
