package io.github.sasidharprakhya.mcpserver;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** Plain Java, with no MCP or AI types, so it is easy to test and reuse. */
@Component
public class ServiceCatalogue {

    /** @param hops 1 when the service calls the failed one directly */
    public record Affected(String name, String team, int tier, int hops) {
    }

    private final Map<String, ServiceEntry> services = new LinkedHashMap<>();

    public ServiceCatalogue(JsonMapper mapper) throws IOException {
        try (InputStream in = new ClassPathResource("services.json").getInputStream()) {
            for (ServiceEntry entry : mapper.readValue(in, new TypeReference<List<ServiceEntry>>() {
            })) {
                this.services.put(entry.name(), entry);
            }
        }
        for (ServiceEntry entry : this.services.values()) {
            entry.dependsOn().forEach(this::get);
        }
    }

    public Collection<ServiceEntry> all() {
        return this.services.values();
    }

    public ServiceEntry get(String name) {
        ServiceEntry entry = this.services.get(name);
        if (entry == null) {
            // The model reads this message, so it says how to recover.
            throw new IllegalArgumentException(
                    "No service named '" + name + "'. Known services: " + String.join(", ", this.services.keySet()));
        }
        return entry;
    }

    public List<ServiceEntry> search(String text) {
        String wanted = text.toLowerCase(Locale.ROOT).strip();
        return this.services.values()
            .stream()
            .filter(s -> (s.name() + " " + s.team() + " " + s.description()).toLowerCase(Locale.ROOT).contains(wanted))
            .toList();
    }

    /** Every service that calls this one, directly or through others. */
    public List<Affected> affectedBy(String name) {
        get(name);
        Map<String, Integer> hops = new LinkedHashMap<>();
        hops.put(name, 0);
        Deque<String> queue = new ArrayDeque<>(List.of(name));
        while (!queue.isEmpty()) {
            String current = queue.poll();
            for (ServiceEntry caller : this.services.values()) {
                if (caller.dependsOn().contains(current) && !hops.containsKey(caller.name())) {
                    hops.put(caller.name(), hops.get(current) + 1);
                    queue.add(caller.name());
                }
            }
        }
        hops.remove(name);
        return hops.entrySet()
            .stream()
            .map(e -> new Affected(e.getKey(), get(e.getKey()).team(), get(e.getKey()).tier(), e.getValue()))
            .sorted(Comparator.comparingInt(Affected::tier).thenComparingInt(Affected::hops))
            .toList();
    }
}
