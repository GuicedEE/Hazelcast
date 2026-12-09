package com.guicedee.guicedhazelcast;

import lombok.extern.java.Log;

@SuppressWarnings("unused")
@Log
public class HazelcastProperties {

    /**
     * The property to enable native client mode (this client mode)
     */
    public static final String HazelcastNativeClientProperty = "hibernate.cache.hazelcast.use_native_client";

    /**
     * The specific region name to apply the configuration to
     */
    public static String regionName;
    /**
     * If the local region factory must be used
     */
    public static boolean useLocalRegionFactory;

    /**
     * The given address to contact Hazelcast
     */
    public static String address;
    /**
     * The given group name to contact Hazelcast
     */
    public static String groupName = "dev";
    /**
     * The instance for hazelcast
     */
    public static String instanceName;

    public static boolean startLocal;

    /**
     * The specific region name to apply the configuration to
     *
     * @return
     */
    public static String getRegionName() {
        return HazelcastProperties.regionName;
    }

    /**
     * The specific region name to apply the configuration to
     *
     * @param regionName
     */
    public static void setRegionName(String regionName) {
        HazelcastProperties.regionName = regionName;
    }

    /**
     * The given address to contact Hazelcast
     *
     * @return
     */
    public static String getAddress() {
        return HazelcastProperties.address;
    }

    /**
     * The given address to contact Hazelcast
     *
     * @param address
     */
    public static void setAddress(String address) {
        HazelcastProperties.address = address;
    }

    /**
     * The given group name to contact Hazelcast
     *
     * @return
     */
    public static String getGroupName() {
        return HazelcastProperties.groupName;
    }

    /**
     * The given group name to contact Hazelcast
     *
     * @param groupName
     */
    public static void setGroupName(String groupName) {
        HazelcastProperties.groupName = groupName;
    }

    public static boolean isStartLocal() {
        return startLocal;
    }

    public static void setStartLocal(boolean startLocal) {
        HazelcastProperties.startLocal = startLocal;
    }

    /**
     * The instance for hazelcast
     *
     * @return
     */
    public static String getInstanceName() {
        return HazelcastProperties.instanceName;
    }

    /**
     * The instance for hazelcast
     *
     * @param instanceName
     */
    public static void setInstanceName(String instanceName) {
        HazelcastProperties.instanceName = instanceName;
    }

    /**
     * If the local region factory must be used
     *
     * @return
     */
    public static boolean isUseLocalRegionFactory() {
        return HazelcastProperties.useLocalRegionFactory;
    }

    /**
     * If the local region factory must be used
     *
     * @param useLocalRegionFactory
     */
    public static void setUseLocalRegionFactory(boolean useLocalRegionFactory) {
        HazelcastProperties.useLocalRegionFactory = useLocalRegionFactory;
    }

    // Lifecycle-owned writes: startup declarations publish address, group name and start-local through
    // these methods so destroy can return the fields to what the caller had before the generation began.
    // A field the caller replaced while the generation ran is left untouched.
    private static boolean ownsAddress;
    private static String callerAddress;
    private static String writtenAddress;
    private static boolean ownsGroupName;
    private static String callerGroupName;
    private static String writtenGroupName;
    private static boolean ownsStartLocal;
    private static boolean callerStartLocal;
    private static boolean writtenStartLocal;

    /** Publishes an address declared by the current lifecycle generation. */
    public static synchronized void setAddressForLifecycle(String address) {
        if (!ownsAddress) {
            ownsAddress = true;
            callerAddress = HazelcastProperties.address;
        }
        HazelcastProperties.address = writtenAddress = address;
    }

    /** Publishes a group name declared by the current lifecycle generation. */
    public static synchronized void setGroupNameForLifecycle(String groupName) {
        if (!ownsGroupName) {
            ownsGroupName = true;
            callerGroupName = HazelcastProperties.groupName;
        }
        HazelcastProperties.groupName = writtenGroupName = groupName;
    }

    /** Publishes a start-local flag declared by the current lifecycle generation. */
    public static synchronized void setStartLocalForLifecycle(boolean startLocal) {
        if (!ownsStartLocal) {
            ownsStartLocal = true;
            callerStartLocal = HazelcastProperties.startLocal;
        }
        HazelcastProperties.startLocal = writtenStartLocal = startLocal;
    }

    /** Restores the values that existed before lifecycle-owned writes, unless the caller replaced them since. */
    public static synchronized void releaseLifecycleValues() {
        if (ownsAddress && java.util.Objects.equals(HazelcastProperties.address, writtenAddress))
            HazelcastProperties.address = callerAddress;
        if (ownsGroupName && java.util.Objects.equals(HazelcastProperties.groupName, writtenGroupName))
            HazelcastProperties.groupName = callerGroupName;
        if (ownsStartLocal && HazelcastProperties.startLocal == writtenStartLocal)
            HazelcastProperties.startLocal = callerStartLocal;
        ownsAddress = ownsGroupName = ownsStartLocal = false;
        callerAddress = writtenAddress = callerGroupName = writtenGroupName = null;
    }
}
