package com.guicedee.guicedhazelcast.tests.reset;

import com.guicedee.client.IGuiceContext;
import com.guicedee.client.services.IGuiceDiscovery;
import com.guicedee.guicedhazelcast.HazelcastClientOptions;
import com.guicedee.guicedhazelcast.HazelcastProperties;
import com.guicedee.guicedhazelcast.HazelcastServerOptions;
import com.guicedee.guicedhazelcast.services.HazelcastClientPreStartup;
import com.guicedee.guicedhazelcast.services.HazelcastPreStartup;
import com.hazelcast.client.HazelcastClient;
import com.hazelcast.client.config.ClientConfig;
import com.hazelcast.config.Config;
import com.hazelcast.core.Hazelcast;
import com.hazelcast.core.HazelcastInstance;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Destroy/re-init evidence for the Hazelcast lifecycle using embedded, loopback-only members. Each
 * scenario runs in a fresh JVM because the lifecycle owns JVM-wide statics ({@link HazelcastProperties},
 * the Hazelcast instance registry) and the scenarios assert that those statics return to the caller's values.
 */
public class HazelcastResetTest {
    @TempDir
    Path temporary;

    @Test
    void serverGenerationsRotateEndpointsAndLeaveCallerStateAlone() throws Exception {
        probe("server");
    }

    @Test
    void clientGenerationsRotateEndpointsAndLeaveCallerClientsAlone() throws Exception {
        probe("client");
    }

    private void probe(String scenario) throws Exception {
        var output = temporary.resolve(scenario + ".log");
        var command = new ProcessBuilder(
                        Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                        "--module-path",
                        System.getProperty("jdk.module.path"),
                        "--add-modules",
                        "ALL-MODULE-PATH",
                        "--module",
                        getClass().getModule().getName() + "/" + getClass().getName(),
                        scenario)
                .directory(temporary.toFile())
                .redirectErrorStream(true)
                .redirectOutput(output.toFile());
        command.environment()
                .keySet()
                .removeIf(key -> key.startsWith("GUICEDEE_")
                        || key.startsWith("HAZELCAST_")
                        || key.equals("VERTX_CLUSTER_ENABLED")
                        || key.equals("GROUP_NAME"));
        var process = command.start();
        try {
            assertTrue(process.waitFor(120, TimeUnit.SECONDS), () -> "Probe timed out: " + read(output));
            assertEquals(0, process.exitValue(), () -> read(output));
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
    }

    private static String read(Path output) {
        try {
            return Files.readString(output);
        } catch (java.io.IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
    }

    // ── Fixture declarations, selected per cycle by the discovery index below ──

    @HazelcastServerOptions(
            clusterName = "reset-a",
            clustered = false,
            startLocal = true,
            joinType = HazelcastServerOptions.JoinType.NONE,
            interfacesEnabled = true,
            interfaces = "127.0.0.1",
            publicAddress = "127.0.0.1",
            port = 5821)
    public static class ServerA {}

    @HazelcastServerOptions(
            clusterName = "reset-c",
            clustered = false,
            startLocal = true,
            joinType = HazelcastServerOptions.JoinType.NONE,
            interfacesEnabled = true,
            interfaces = "127.0.0.1",
            publicAddress = "127.0.0.2",
            port = 5841)
    public static class ServerC {}

    @HazelcastClientOptions(
            clusterName = "reset-ext-a",
            instanceName = "reset-client-a",
            addresses = "127.0.0.1:5851",
            clusterConnectTimeoutMs = 10000)
    public static class ClientA {}

    @HazelcastClientOptions(
            clusterName = "reset-ext-b",
            instanceName = "reset-client-b",
            addresses = "127.0.0.1:5852",
            clusterConnectTimeoutMs = 10000)
    public static class ClientB {}

    @HazelcastClientOptions(
            clusterName = "reset-ext-a",
            instanceName = "reset-client-caller",
            addresses = "127.0.0.1:5851",
            clusterConnectTimeoutMs = 10000)
    public static class ClientSameNameAsCaller {}

    public static class Index implements IGuiceDiscovery<Index> {
        @Override
        public Collection<Class<?>> classes() {
            return switch (System.getProperty("hazelcast.reset.fixture", "")) {
                case "server-a", "server-d" -> List.of(ServerA.class);
                case "server-c" -> List.of(ServerC.class);
                case "client-a" -> List.of(ClientA.class);
                case "client-b" -> List.of(ClientB.class);
                case "client-caller" -> List.of(ClientSameNameAsCaller.class);
                default -> List.of();
            };
        }
    }

    // ── Probe ──

    public static void main(String[] args) throws Exception {
        System.setProperty("GUICEDEE_DISCOVERY_MODE", "spi");
        System.setProperty("hazelcast.logging.type", "jdk");
        try {
            if (args[0].equals("server")) server();
            else client();
        } finally {
            Hazelcast.shutdownAll();
            HazelcastClient.shutdownAll();
        }
    }

    private static void server() throws Exception {
        var external = member("reset-external", 5801);
        var context = IGuiceContext.instance();
        try {
            // The caller owns these values before the first generation.
            HazelcastProperties.setGroupName("caller-group");
            HazelcastProperties.setAddress("caller-address");

            start(context, "server-a");
            var a = HazelcastPreStartup.getInstance();
            assertNotNull(a);
            assertTrue(a.getLifecycleService().isRunning());
            assertEquals("reset-a", a.getConfig().getClusterName());
            assertEquals("127.0.0.1", HazelcastProperties.getAddress());
            assertEquals("reset-a", HazelcastProperties.getGroupName());
            assertTrue(HazelcastProperties.isStartLocal());
            int aPort = a.getCluster().getLocalMember().getAddress().getPort();
            assertTrue(aPort >= 5821 && aPort < 5841, "port " + aPort);
            assertEquals(2, Hazelcast.getAllHazelcastInstances().size());

            context.destroy();
            assertFalse(a.getLifecycleService().isRunning(), "owned member must be shut down");
            assertNull(HazelcastPreStartup.getInstance());
            assertNull(HazelcastPreStartup.getConfig());
            assertEquals(1, Hazelcast.getAllHazelcastInstances().size());
            assertTrue(external.getLifecycleService().isRunning(), "externally started member must survive");
            assertEquals("caller-group", HazelcastProperties.getGroupName(), "caller value must be restored");
            assertEquals("caller-address", HazelcastProperties.getAddress(), "caller value must be restored");
            assertFalse(HazelcastProperties.isStartLocal(), "generation A must not leak start-local into B");

            // Generation B declares nothing: it must not inherit A's member, start-local or cluster.
            start(context, "none");
            assertNull(HazelcastPreStartup.getInstance(), "B has no declaration and must not start a member");
            assertFalse(HazelcastPreStartup.clusterEnabled());
            assertEquals(1, Hazelcast.getAllHazelcastInstances().size());
            context.destroy();
            assertEquals("caller-group", HazelcastProperties.getGroupName());

            // Generation C rotates cluster name and endpoint.
            start(context, "server-c");
            var c = HazelcastPreStartup.getInstance();
            assertNotNull(c);
            assertNotSame(a, c);
            assertEquals("reset-c", c.getConfig().getClusterName());
            assertEquals("127.0.0.2", HazelcastProperties.getAddress());
            int cPort = c.getCluster().getLocalMember().getAddress().getPort();
            assertTrue(cPort >= 5841 && cPort < 5941, "port " + cPort);
            context.destroy();
            assertFalse(c.getLifecycleService().isRunning());
            assertEquals(1, Hazelcast.getAllHazelcastInstances().size());

            // A member the caller supplies through the lifecycle statics is borrowed, not owned.
            HazelcastPreStartup.instance = external;
            start(context, "server-d");
            assertSame(external, HazelcastPreStartup.getInstance());
            context.destroy();
            assertTrue(external.getLifecycleService().isRunning(), "caller-supplied member must survive destroy");
            assertNull(HazelcastPreStartup.getInstance());
            assertEquals("caller-group", HazelcastProperties.getGroupName());
            assertEquals("caller-address", HazelcastProperties.getAddress());
        } finally {
            context.destroy();
            HazelcastProperties.setGroupName("dev");
            HazelcastProperties.setAddress(null);
            external.shutdown();
        }
    }

    private static void client() throws Exception {
        var externalA = member("reset-ext-a", 5851);
        var externalB = member("reset-ext-b", 5852);
        var context = IGuiceContext.instance();
        try {
            start(context, "client-a");
            var a = HazelcastClientPreStartup.getClientInstance();
            assertNotNull(a);
            assertEquals("127.0.0.1:5851", HazelcastProperties.getAddress());
            assertEquals(1, a.getCluster().getMembers().size());
            assertEquals(1, externalA.getClientService().getConnectedClients().size());
            assertEquals(0, externalB.getClientService().getConnectedClients().size());
            assertSame(a, IGuiceContext.get(HazelcastInstance.class));

            context.destroy();
            assertFalse(a.getLifecycleService().isRunning(), "owned client must be shut down");
            assertNull(HazelcastClientPreStartup.getClientInstance());
            assertNull(HazelcastClientPreStartup.getConfig());
            assertEquals(0, externalA.getClientService().getConnectedClients().size());
            assertTrue(externalA.getLifecycleService().isRunning(), "external cluster must survive");
            assertNull(HazelcastProperties.getAddress(), "A's address must not leak");
            assertEquals("dev", HazelcastProperties.getGroupName(), "A's group must not leak");

            // Cycle B rotates the endpoint, cluster and credentials-bearing client identity.
            start(context, "client-b");
            var b = HazelcastClientPreStartup.getClientInstance();
            assertNotSame(a, b);
            assertEquals("reset-ext-b", b.getConfig().getClusterName());
            assertEquals(List.of("127.0.0.1:5852"), HazelcastClientPreStartup.getConfig().getNetworkConfig().getAddresses());
            assertEquals(1, externalB.getClientService().getConnectedClients().size());
            assertEquals(0, externalA.getClientService().getConnectedClients().size(), "no stale connection to A");
            context.destroy();
            assertFalse(b.getLifecycleService().isRunning());
            assertEquals(0, externalB.getClientService().getConnectedClients().size());

            // Cycle C declares nothing and must not reconnect to either endpoint.
            start(context, "none");
            assertNull(HazelcastClientPreStartup.getClientInstance());
            assertEquals(0, externalA.getClientService().getConnectedClients().size());
            assertEquals(0, externalB.getClientService().getConnectedClients().size());
            context.destroy();

            // A client the caller created under the same instance name is reused but not owned.
            var callerConfig = new ClientConfig();
            callerConfig.setClusterName("reset-ext-a");
            callerConfig.setInstanceName("reset-client-caller");
            callerConfig.getNetworkConfig().addAddress("127.0.0.1:5851");
            var caller = HazelcastClient.newHazelcastClient(callerConfig);
            start(context, "client-caller");
            assertSame(caller, HazelcastClientPreStartup.getClientInstance());
            assertFalse(HazelcastClientPreStartup.clientOwned, "a reused client is not lifecycle-owned");
            context.destroy();
            assertTrue(caller.getLifecycleService().isRunning(), "caller-created client must survive destroy");
            assertNull(HazelcastClientPreStartup.getClientInstance());
            caller.shutdown();
        } finally {
            context.destroy();
            externalA.shutdown();
            externalB.shutdown();
        }
    }

    private static HazelcastInstance member(String cluster, int port) {
        var config = new Config();
        config.setClusterName(cluster);
        config.setInstanceName(cluster);
        config.setProperty("hazelcast.shutdownhook.enabled", "false");
        config.setProperty("hazelcast.operation.thread.count", "2");
        config.setProperty("hazelcast.operation.generic.thread.count", "2");
        config.getNetworkConfig().setPort(port).setPortAutoIncrement(false);
        config.getNetworkConfig().getInterfaces().setEnabled(true).addInterface("127.0.0.1");
        config.getNetworkConfig().getJoin().getMulticastConfig().setEnabled(false);
        config.getNetworkConfig().getJoin().getAutoDetectionConfig().setEnabled(false);
        return Hazelcast.newHazelcastInstance(config);
    }

    private static void start(IGuiceContext context, String fixture) throws Exception {
        System.setProperty("hazelcast.reset.fixture", fixture);
        IGuiceContext.registerModule(HazelcastResetTest.class);
        context.inject();
        context.getLoadingFinished().toCompletionStage().toCompletableFuture().get(60, TimeUnit.SECONDS);
    }
}
