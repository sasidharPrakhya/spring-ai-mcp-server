package io.github.sasidharprakhya.mcpserver;

import java.util.List;

import org.springframework.ai.mcp.annotation.McpArg;
import org.springframework.ai.mcp.annotation.McpPrompt;
import org.springframework.ai.mcp.annotation.McpResource;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/** What AI clients can see: three read-only tools, one resource and one prompt. */
@Component
class CatalogueMcp {

    record SearchResult(List<ServiceEntry> services) {
    }

    record Impact(String failed, List<ServiceCatalogue.Affected> affected) {
    }

    private final ServiceCatalogue catalogue;

    CatalogueMcp(ServiceCatalogue catalogue) {
        this.catalogue = catalogue;
    }

    @McpTool(name = "search_services", title = "Search services", generateOutputSchema = true,
            description = "Find services by words from their name, team or description. All words must match. Use this first when you do not know the exact service name.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
    SearchResult searchServices(
            @McpToolParam(description = "Text to look for, such as 'database' or 'Checkout'") String text) {
        return new SearchResult(this.catalogue.search(text));
    }

    @McpTool(name = "get_service", title = "Get service", generateOutputSchema = true,
            description = "Get one service: its team, tier (1 is the most important), dependencies and runbook.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
    ServiceEntry getService(@McpToolParam(description = "Service name, such as orders-db") String name) {
        return this.catalogue.get(name);
    }

    @McpTool(name = "outage_impact", title = "Outage impact", generateOutputSchema = true,
            description = "List every service affected when one service is down, directly or through other services. The most important come first.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
    Impact outageImpact(@McpToolParam(description = "Name of the service that is down, such as orders-db") String name) {
        return new Impact(this.catalogue.get(name).name(), this.catalogue.affectedBy(name));
    }

    @McpResource(uri = "runbook://{name}", name = "runbook", description = "What to do when a service is down")
    String runbook(String name) {
        return this.catalogue.get(name).runbook();
    }

    @McpPrompt(name = "triage", description = "Start handling an outage")
    String triage(@McpArg(name = "service", description = "The service that is down", required = true) String service) {
        String name = this.catalogue.get(service).name();
        return """
                %s is down. Use the service catalogue tools to:
                1. List the affected services and their teams, the most important first.
                2. Give the first step from the runbook of %s.
                3. Draft a short message to the affected teams.
                Do not guess at a cause.""".formatted(name, name);
    }
}
