package com.enterprise.enms.repository;

import com.enterprise.enms.models.NetworkGraph;

import java.sql.SQLException;

/**
 * Abstraction for persisting and loading discovered network topologies.
 */
public interface TopologyRepository {

    NetworkGraph loadNetworkGraph() throws SQLException;
}
