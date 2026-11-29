package com.guicedee.guicedhazelcast.services;

import com.guicedee.client.utils.Discovery;

import java.lang.annotation.Annotation;
import java.util.Comparator;
import java.util.Objects;
import java.util.Optional;

final class HazelcastOptionDiscovery {
    private HazelcastOptionDiscovery() {}

    static <A extends Annotation> Optional<A> find(Class<A> annotation, boolean requireUniqueClass) {
        var classes = Discovery.annotatedClasses(annotation);
        if (requireUniqueClass && classes.size() > 1) {
            throw new IllegalStateException("Only one @" + annotation.getSimpleName() + " class may be defined");
        }

        // ClassGraph ordered classes by name. Explicit SPI mode follows provider order.
        var candidates = Discovery.isSpiOnly()
                ? classes.stream()
                : classes.stream().sorted(Comparator.comparing(Class::getName));
        var classOption = candidates
                .map(type -> type.getAnnotation(annotation))
                .filter(Objects::nonNull)
                .findFirst();
        // With no matching class, the shared discovery API can supply a package declaration.
        return classOption.or(() -> Discovery.annotations(annotation).stream().findFirst());
    }
}
