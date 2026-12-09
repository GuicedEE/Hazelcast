package com.guicedee.guicedhazelcast.implementations;

import com.google.inject.Key;
import com.guicedee.client.IGuiceContext;
import com.guicedee.client.services.lifecycle.IGuicePreDestroy;
import com.guicedee.guicedhazelcast.HazelcastProperties;
import com.guicedee.guicedhazelcast.services.HazelcastClientPreStartup;
import com.guicedee.guicedhazelcast.services.HazelcastPreStartup;
import lombok.extern.log4j.Log4j2;

import javax.cache.spi.CachingProvider;

/**
 * Shuts down Hazelcast instances on application shutdown.
 */
@Log4j2
public class HazelcastPreDestroy implements IGuicePreDestroy<HazelcastPreDestroy> {
    @Override
    public void onDestroy() {
        log.info("Shutting down Hazelcast instances...");

        try {
            var context = IGuiceContext.contexts.get("default");
            if (context != null) {
                context.existingInjector()
                        .map(injector -> injector.getExistingBinding(Key.get(CachingProvider.class)))
                        .map(binding -> binding.getProvider().get())
                        .filter(OwnedHazelcastCachingProvider.class::isInstance)
                        .ifPresent(CachingProvider::close);
            }
        } catch (Exception e) {
            log.error("Error closing the Hazelcast JCache provider", e);
        }

        if (HazelcastClientPreStartup.clientInstance != null) {
            if (HazelcastClientPreStartup.clientOwned) {
                try {
                    HazelcastClientPreStartup.clientInstance.shutdown();
                    log.debug("Hazelcast client instance shut down.");
                } catch (Exception e) {
                    log.error("Error shutting down Hazelcast client instance", e);
                }
            } else {
                log.debug("Hazelcast client instance is caller supplied; leaving it running.");
            }
            HazelcastClientPreStartup.clientInstance = null;
            HazelcastClientPreStartup.clientOwned = false;
        }

        if (HazelcastPreStartup.instance != null) {
            if (HazelcastPreStartup.instanceOwned) {
                try {
                    HazelcastPreStartup.instance.shutdown();
                    log.debug("Hazelcast server instance shut down.");
                } catch (Exception e) {
                    log.error("Error shutting down Hazelcast server instance", e);
                }
            } else {
                log.debug("Hazelcast server instance is caller supplied; leaving it running.");
            }
            HazelcastPreStartup.instance = null;
            HazelcastPreStartup.instanceOwned = false;
        }

        HazelcastClusterConfigurator.clearManager();
        HazelcastClientPreStartup.resetConfiguration();
        HazelcastPreStartup.resetConfiguration();
        HazelcastProperties.releaseLifecycleValues();
        log.info("Hazelcast shutdown complete.");
    }

    @Override
    public Integer sortOrder() {
        return Integer.MAX_VALUE - 100;
    }
}
