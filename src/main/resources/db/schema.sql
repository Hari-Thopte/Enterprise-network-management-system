CREATE TABLE IF NOT EXISTS departments (
    department_id INT AUTO_INCREMENT PRIMARY KEY,
    department_name VARCHAR(100) NOT NULL UNIQUE,
    description TEXT
);

CREATE TABLE IF NOT EXISTS devices (
    device_id INT AUTO_INCREMENT PRIMARY KEY,
    device_uuid VARCHAR(64) UNIQUE,
    device_name VARCHAR(100) NOT NULL UNIQUE,
    device_type VARCHAR(50) NOT NULL,
    model VARCHAR(100),
    department_id INT,
    management_ip VARCHAR(45),
    mac_address VARCHAR(17),
    source VARCHAR(30) DEFAULT 'Packet Tracer',
    power_on BOOLEAN DEFAULT TRUE,
    x_coord DOUBLE DEFAULT 0,
    y_coord DOUBLE DEFAULT 0,
    last_seen DATETIME,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_devices_department FOREIGN KEY (department_id) REFERENCES departments(department_id)
);

CREATE TABLE IF NOT EXISTS interfaces (
    interface_id INT AUTO_INCREMENT PRIMARY KEY,
    device_id INT NOT NULL,
    interface_uuid VARCHAR(64),
    interface_name VARCHAR(50) NOT NULL,
    interface_type VARCHAR(50),
    status VARCHAR(30),
    mac_address VARCHAR(17),
    description TEXT,
    CONSTRAINT uq_device_interface UNIQUE (device_id, interface_name),
    CONSTRAINT fk_interfaces_device FOREIGN KEY (device_id) REFERENCES devices(device_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS ip_addresses (
    ip_id INT AUTO_INCREMENT PRIMARY KEY,
    interface_id INT NOT NULL UNIQUE,
    ip_address VARCHAR(45) NOT NULL,
    subnet_mask VARCHAR(45),
    gateway VARCHAR(45),
    allocation_type VARCHAR(20),
    allocation_status VARCHAR(30),
    CONSTRAINT fk_ip_interface FOREIGN KEY (interface_id) REFERENCES interfaces(interface_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS vlans (
    vlan_id INT PRIMARY KEY,
    vlan_name VARCHAR(100) NOT NULL,
    subnet VARCHAR(45),
    description TEXT
);

CREATE TABLE IF NOT EXISTS interface_vlans (
    id INT AUTO_INCREMENT PRIMARY KEY,
    interface_id INT NOT NULL,
    vlan_id INT NOT NULL,
    membership_type VARCHAR(20),
    CONSTRAINT uq_interface_vlan UNIQUE (interface_id, vlan_id),
    CONSTRAINT fk_iv_interface FOREIGN KEY (interface_id) REFERENCES interfaces(interface_id) ON DELETE CASCADE,
    CONSTRAINT fk_iv_vlan FOREIGN KEY (vlan_id) REFERENCES vlans(vlan_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS connections (
    connection_id INT AUTO_INCREMENT PRIMARY KEY,
    source_interface_id INT NOT NULL,
    destination_interface_id INT NOT NULL,
    connection_type VARCHAR(50),
    connection_status VARCHAR(30),
    CONSTRAINT uq_connection_pair UNIQUE (source_interface_id, destination_interface_id),
    CONSTRAINT fk_conn_src FOREIGN KEY (source_interface_id) REFERENCES interfaces(interface_id) ON DELETE CASCADE,
    CONSTRAINT fk_conn_dst FOREIGN KEY (destination_interface_id) REFERENCES interfaces(interface_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS monitoring_logs (
    log_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    device_id INT NOT NULL,
    status VARCHAR(30) NOT NULL,
    response_time_ms INT,
    check_method VARCHAR(30),
    checked_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_mon_device FOREIGN KEY (device_id) REFERENCES devices(device_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS network_alerts (
    alert_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    device_id INT NOT NULL,
    alert_type VARCHAR(50) NOT NULL,
    severity VARCHAR(20) NOT NULL,
    description TEXT,
    alert_status VARCHAR(20) DEFAULT 'Open',
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    resolved_at DATETIME,
    CONSTRAINT fk_alert_device FOREIGN KEY (device_id) REFERENCES devices(device_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS configurations (
    config_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    device_id INT NOT NULL,
    configuration_data LONGTEXT,
    configuration_hash VARCHAR(128),
    captured_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    source VARCHAR(30),
    CONSTRAINT fk_cfg_device FOREIGN KEY (device_id) REFERENCES devices(device_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS locations (
    location_id INT AUTO_INCREMENT PRIMARY KEY,
    location_name VARCHAR(100) NOT NULL UNIQUE,
    address VARCHAR(255),
    timezone VARCHAR(50) DEFAULT 'UTC'
);

CREATE TABLE IF NOT EXISTS subnets (
    subnet_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    network_cidr VARCHAR(50) NOT NULL UNIQUE,
    gateway_ip VARCHAR(45),
    vlan_id INT,
    department_id INT,
    description TEXT
);

CREATE TABLE IF NOT EXISTS network_metrics (
    metric_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    device_id INT NOT NULL,
    interface_id INT,
    metric_name VARCHAR(80) NOT NULL,
    metric_value DOUBLE NOT NULL,
    unit VARCHAR(30),
    collected_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_metrics_device FOREIGN KEY (device_id) REFERENCES devices(device_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS anomaly_events (
    anomaly_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    device_id INT NOT NULL,
    metric_name VARCHAR(80) NOT NULL,
    observed_value DOUBLE NOT NULL,
    expected_value DOUBLE NOT NULL,
    anomaly_score DOUBLE NOT NULL,
    model_version VARCHAR(50),
    detected_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    review_status VARCHAR(30) DEFAULT 'Pending',
    CONSTRAINT fk_anom_device FOREIGN KEY (device_id) REFERENCES devices(device_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS predictions (
    prediction_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    device_id INT NOT NULL,
    metric_name VARCHAR(80) NOT NULL,
    predicted_value DOUBLE NOT NULL,
    forecast_time DATETIME,
    confidence_interval_low DOUBLE,
    confidence_interval_high DOUBLE,
    model_version VARCHAR(50),
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_pred_device FOREIGN KEY (device_id) REFERENCES devices(device_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS ai_diagnoses (
    diagnosis_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    alert_id BIGINT,
    probable_cause TEXT NOT NULL,
    supporting_evidence TEXT,
    confidence_score DOUBLE,
    recommendations TEXT,
    model_version VARCHAR(50),
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS security_events (
    event_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    device_id INT,
    event_type VARCHAR(80) NOT NULL,
    severity VARCHAR(20) NOT NULL,
    source_ip VARCHAR(45),
    description TEXT,
    occurred_at DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS configuration_snapshots (
    snapshot_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    device_id INT NOT NULL,
    config_data LONGTEXT,
    config_hash VARCHAR(128) NOT NULL,
    captured_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_snap_device FOREIGN KEY (device_id) REFERENCES devices(device_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS configuration_changes (
    change_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    device_id INT NOT NULL,
    previous_snapshot_id BIGINT,
    current_snapshot_id BIGINT,
    change_summary TEXT,
    detected_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_chg_device FOREIGN KEY (device_id) REFERENCES devices(device_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS incidents (
    incident_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    alert_id BIGINT,
    title VARCHAR(200) NOT NULL,
    severity VARCHAR(20) NOT NULL,
    assigned_to VARCHAR(100),
    incident_status VARCHAR(30) DEFAULT 'Open',
    resolution_notes TEXT,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    resolved_at DATETIME
);

CREATE TABLE IF NOT EXISTS isp_connections (
    isp_id INT AUTO_INCREMENT PRIMARY KEY,
    isp_name VARCHAR(100) NOT NULL UNIQUE,
    gateway_ip VARCHAR(45) NOT NULL,
    role_type VARCHAR(30) DEFAULT 'Primary',
    status VARCHAR(30) DEFAULT 'Unknown',
    latency_ms DOUBLE DEFAULT 0,
    packet_loss_pct DOUBLE DEFAULT 0,
    last_checked DATETIME
);

CREATE TABLE IF NOT EXISTS roles (
    role_id INT AUTO_INCREMENT PRIMARY KEY,
    role_name VARCHAR(50) NOT NULL UNIQUE,
    description TEXT
);

CREATE TABLE IF NOT EXISTS users (
    user_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(100) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    email VARCHAR(150),
    role_id INT NOT NULL,
    account_status VARCHAR(30) DEFAULT 'Active',
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_user_role FOREIGN KEY (role_id) REFERENCES roles(role_id)
);

CREATE TABLE IF NOT EXISTS audit_logs (
    audit_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(100) NOT NULL,
    action VARCHAR(100) NOT NULL,
    entity_type VARCHAR(100),
    entity_id VARCHAR(100),
    timestamp DATETIME DEFAULT CURRENT_TIMESTAMP,
    details TEXT
);
