open module guiced.hazelcast.test {
    requires com.guicedee.guicedhazelcast;
    requires com.guicedee.guicedinjection;
    requires com.hazelcast.all;
    requires org.junit.jupiter.api;

    provides com.guicedee.client.services.IGuiceDiscovery with
            com.guicedee.guicedhazelcast.tests.discovery.HazelcastDiscoveryTest.Index,
            com.guicedee.guicedhazelcast.tests.reset.HazelcastResetTest.Index;
}
