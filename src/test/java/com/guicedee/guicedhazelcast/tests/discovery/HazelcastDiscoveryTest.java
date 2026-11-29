package com.guicedee.guicedhazelcast.tests.discovery;

import com.guicedee.client.IGuiceContext;
import com.guicedee.client.services.IGuiceDiscovery;
import com.guicedee.guicedhazelcast.HazelcastClientOptions;
import com.guicedee.guicedhazelcast.HazelcastServerOptions;
import com.guicedee.guicedhazelcast.services.HazelcastClientPreStartup;
import com.guicedee.guicedhazelcast.services.HazelcastPreStartup;
import com.guicedee.guicedhazelcast.services.IGuicedHazelcastClientConfig;
import com.guicedee.guicedinjection.GuiceContext;
import com.guicedee.vertx.spi.VertXPreStartup;
import com.hazelcast.client.config.ClientConfig;
import io.github.classgraph.ClassGraph;
import io.github.classgraph.ScanResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

public class HazelcastDiscoveryTest {
    @TempDir
    Path temporary;

    @Test
    void classOptionsWinInBothModes() throws Exception {
        probe("scan", "class");
        probe("spi", "class");
    }

    @Test
    void packageOptionsAreTheFallbackInBothModes() throws Exception {
        probe("scan", "package");
        probe("spi", "package");
    }

    @Test
    void duplicateServerClassesFailInBothModes() throws Exception {
        probe("scan", "duplicate");
        probe("spi", "duplicate");
    }

    @Test
    void disabledStartupDoesNotScanOrCreateAnInstance() throws Exception {
        probe("spi", "disabled");
    }

    private void probe(String mode, String fixture) throws Exception {
        var output = temporary.resolve(mode + "-" + fixture + ".log");
        var command = new ProcessBuilder(
                        Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                        "--module-path",
                        System.getProperty("jdk.module.path"),
                        "--add-modules",
                        "ALL-MODULE-PATH",
                        "--module",
                        getClass().getModule().getName() + "/" + getClass().getName(),
                        mode,
                        fixture)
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
            assertTrue(process.waitFor(30, TimeUnit.SECONDS), () -> "Probe timed out: " + output);
            assertEquals(0, process.exitValue(), () -> readOutput(output));
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
    }

    private static String readOutput(Path output) {
        try {
            return Files.readString(output);
        } catch (java.io.IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
    }

    @HazelcastServerOptions(
            clusterName = "class-server",
            joinType = HazelcastServerOptions.JoinType.TCP,
            tcpMembers = "127.0.0.1:5709")
    @HazelcastClientOptions(clusterName = "class-client", addresses = "127.0.0.1:5709")
    public static class ClassOptions {}

    @HazelcastServerOptions
    public static class DuplicateOptions {}

    public static class Index implements IGuiceDiscovery<Index> {
        @Override
        public Collection<Class<?>> classes() {
            return switch (System.getProperty("hazelcast.discovery.fixture", "")) {
                case "spi-class" -> List.of(ClassOptions.class);
                case "spi-duplicate" -> List.of(ClassOptions.class, DuplicateOptions.class);
                default -> List.of();
            };
        }

        @Override
        public Collection<Package> packages() {
            return "spi-package".equals(System.getProperty("hazelcast.discovery.fixture"))
                    ? List.of(HazelcastDiscoveryTest.class.getPackage())
                    : List.of();
        }
    }

    public static void main(String[] args) throws Exception {
        String mode = args[0];
        String fixture = args[1];
        System.setProperty("GUICEDEE_DISCOVERY_MODE", mode);
        System.setProperty("hazelcast.discovery.fixture", mode + "-" + fixture);
        var context = GuiceContext.instance();
        try (ScanResult scan = mode.equals("scan") ? scanFixture(fixture) : null) {
            if (scan != null) context.setScanResult(scan);
            if (fixture.equals("disabled")) {
                System.setProperty("HAZELCAST_CLIENT_ENABLED", "false");
                System.setProperty("GUICEDEE_DISCOVERY_MODE", "scan");
                assertTrue(
                        new HazelcastClientPreStartup().onStartup().getFirst().succeeded());
                assertNull(context.getScanner());
                System.setProperty("GUICEDEE_DISCOVERY_MODE", "spi");
                System.clearProperty("HAZELCAST_CLIENT_ENABLED");
                assertTrue(
                        new HazelcastClientPreStartup().onStartup().getFirst().succeeded());
                assertFalse(HazelcastPreStartup.clusterEnabled());
                assertTrue(new HazelcastPreStartup().onStartup().getFirst().succeeded());
                assertNull(HazelcastClientPreStartup.getConfig());
                assertNull(HazelcastPreStartup.getInstance());
                assertNull(HazelcastClientPreStartup.getClientInstance());
                assertNull(context.getScanner());
            } else if (fixture.equals("duplicate")) {
                var failure = assertThrows(IllegalStateException.class, HazelcastPreStartup::prepare);
                assertEquals("Only one @HazelcastServerOptions class may be defined", failure.getMessage());
            } else {
                checkSelectedOptions(fixture);
                if (mode.equals("spi")) assertNull(context.getScanner());
            }
        }
    }

    private static ScanResult scanFixture(String fixture) {
        var scanner = new ClassGraph()
                .enableClassInfo()
                .enableAnnotationInfo()
                .enableMethodInfo()
                .enableFieldInfo()
                .enableNonSystemModules()
                .enableModuleLayers(ModuleLayer.boot())
                .acceptModules(HazelcastDiscoveryTest.class.getModule().getName())
                .acceptPackages(HazelcastDiscoveryTest.class.getPackageName());
        if (!fixture.equals("duplicate")) scanner.rejectClasses(DuplicateOptions.class.getName());
        if (fixture.equals("package")) scanner.rejectClasses(ClassOptions.class.getName());
        return scanner.scan(2);
    }

    private static void checkSelectedOptions(String fixture) throws Exception {
        System.setProperty("HAZELCAST_PORT", "5743");
        var server = HazelcastPreStartup.prepare();
        assertEquals(fixture + "-server", server.getClusterName());
        assertEquals(5743, server.getNetworkConfig().getPort());
        assertEquals(
                fixture.equals("class"),
                server.getNetworkConfig().getJoin().getTcpIpConfig().isEnabled());
        assertEquals(fixture.equals("class"), HazelcastPreStartup.clusterEnabled());
        System.setProperty("VERTX_CLUSTER_ENABLED", "invalid");
        assertThrows(IllegalArgumentException.class, HazelcastPreStartup::clusterEnabled);
        System.setProperty("VERTX_CLUSTER_ENABLED", "false");
        assertFalse(HazelcastPreStartup.clusterEnabled());
        assertTrue(new HazelcastPreStartup().onStartup().getFirst().succeeded());
        assertNull(HazelcastPreStartup.getInstance());

        var stop = new StopBeforeConnect();
        IGuiceContext.getAllLoadedServices().put(IGuicedHazelcastClientConfig.class, Set.of(stop));
        System.setProperty("HAZELCAST_CLIENT_CONNECTION_TIMEOUT_MS", "1234");
        try {
            var vertxStartup = new VertXPreStartup()
                    .onStartup()
                    .getFirst()
                    .toCompletionStage()
                    .toCompletableFuture();
            assertTrue(vertxStartup.get(10, TimeUnit.SECONDS));
            var startup = new HazelcastClientPreStartup()
                    .onStartup()
                    .getFirst()
                    .toCompletionStage()
                    .toCompletableFuture();
            var failure = assertThrows(ExecutionException.class, () -> startup.get(10, TimeUnit.SECONDS));
            assertSame(stop.failure, failure.getCause());
            assertEquals(fixture + "-client", stop.config.getClusterName());
            assertEquals(1234, stop.config.getNetworkConfig().getConnectionTimeout());
            assertEquals(
                    List.of(fixture.equals("class") ? "127.0.0.1:5709" : "127.0.0.1:5710"),
                    stop.config.getNetworkConfig().getAddresses());
            assertNull(HazelcastClientPreStartup.getClientInstance());
        } finally {
            VertXPreStartup.closeVertx()
                    .toCompletionStage()
                    .toCompletableFuture()
                    .get(10, TimeUnit.SECONDS);
        }
    }

    private static class StopBeforeConnect implements IGuicedHazelcastClientConfig<StopBeforeConnect> {
        private final IllegalStateException failure = new IllegalStateException("Stop before Hazelcast connects");
        private ClientConfig config;

        @Override
        public ClientConfig buildConfig(ClientConfig prepared) {
            config = prepared;
            throw failure;
        }
    }
}
