package com.enterprise.enms.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class IPValidatorTest {

    @Test
    void acceptsValidIPv4Addresses() {
        assertTrue(IPValidator.isValidIPv4("192.168.1.10"));
        assertTrue(IPValidator.isValidIPv4("10.0.0.1"));
        assertTrue(IPValidator.isValidIPv4("0.0.0.0"));
        assertTrue(IPValidator.isValidIPv4("255.255.255.255"));
    }

    @Test
    void rejectsInvalidIPv4Addresses() {
        assertFalse(IPValidator.isValidIPv4("192.168.1.300"));
        assertFalse(IPValidator.isValidIPv4("192.168.1"));
        assertFalse(IPValidator.isValidIPv4("192.168.1.1.1"));
        assertFalse(IPValidator.isValidIPv4("192.168.a.1"));
        assertFalse(IPValidator.isValidIPv4(""));
        assertFalse(IPValidator.isValidIPv4(null));
    }
}
