@HazelcastServerOptions(
        clusterName = "package-server",
        clustered = false,
        joinType = HazelcastServerOptions.JoinType.NONE)
@HazelcastClientOptions(clusterName = "package-client", addresses = "127.0.0.1:5710")
package com.guicedee.guicedhazelcast.tests.discovery;

import com.guicedee.guicedhazelcast.HazelcastClientOptions;
import com.guicedee.guicedhazelcast.HazelcastServerOptions;
