package com.enterprise.enms.services;

/**
 * Calculates interface bandwidth (bps) and utilization (%) from octet counters,
 * handling 32-bit counter wraparound safely (Module 5).
 */
public class BandwidthService {

    private static final long COUNTER32_MAX = 1L << 32;

    public double calculateBandwidthBps(long prevOctets, long currOctets, double deltaSeconds) {
        if (deltaSeconds <= 0) {
            throw new IllegalArgumentException("deltaSeconds must be > 0");
        }
        long deltaBytes = currOctets >= prevOctets
                ? (currOctets - prevOctets)
                : (COUNTER32_MAX - prevOctets) + currOctets;
        return (deltaBytes * 8.0) / deltaSeconds;
    }

    public double calculateUtilizationPercent(double measuredBps, long interfaceCapacityBps) {
        if (interfaceCapacityBps <= 0) {
            return 0.0;
        }
        return Math.min(100.0, (measuredBps / interfaceCapacityBps) * 100.0);
    }
}
