package io.github.sasidharprakhya.mcpserver;

import java.util.List;

/** One service. Tier 1 is the most important. */
public record ServiceEntry(String name, String team, int tier, String description, List<String> dependsOn,
        String runbook) {
}
