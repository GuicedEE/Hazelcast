package com.guicedee.guicedhazelcast.implementations;

import com.google.inject.Key;
import com.guicedee.client.IGuiceContext;
import com.guicedee.client.services.lifecycle.IGuicePreDestroy;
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
            try {
                HazelcastClientPreStartup.clientInstance.shutdown();
                log.debug("Hazelcast client instance shut down.");
            } catch (Exception e) {
                log.error("Error shutting down Hazelcast client instance", e);
            }
            HazelcastClientPreStartup.clientInstance = null;
        }

        if (HazelcastPreStartup.instance != null) {
            try {
                HazelcastPreStartup.instance.shutdown();
                log.debug("Hazelcast server instance shut down.");
            } catch (Exception e) {
                log.error("Error shutting down Hazelcast server instance", e);
            }
            HazelcastPreStartup.instance = null;
        }

        HazelcastClusterConfigurator.clearManager();
        HazelcastClientPreStartup.resetConfiguration();
        HazelcastPreStartup.resetConfiguration();
        log.info("Hazelcast shutdown complete.");
    }

    @Override
    public Integer sortOrder() {
        return Integer.MAX_VALUE - 100;
    }
}
