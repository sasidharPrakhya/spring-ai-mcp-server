package io.github.sasidharprakhya.mcpserver;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import static org.assertj.core.api.Assertions.assertThat;

/** Talks to the running server over HTTP with a real MCP client. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "catalogue.token=" + McpServerTests.TOKEN)
class McpServerTests {

    static final String TOKEN = "test-token-0123456789";

    @LocalServerPort
    int port;

    McpSyncClient client;

    @BeforeEach
    void connect() {
        this.client = McpClient.sync(HttpClientStreamableHttpTransport.builder("http://127.0.0.1:" + this.port)
            .httpRequestCustomizer((r, method, uri, body, context) -> r.header("Authorization", "Bearer " + TOKEN))
            .build()).build();
        this.client.initialize();
    }

    @AfterEach
    void disconnect() {
        this.client.close();
    }

    @Test
    void everyToolIsReadOnlyAndDescribed() {
        assertThat(this.client.listTools().tools())
            .extracting(McpSchema.Tool::name)
            .containsExactlyInAnyOrder("search_services", "get_service", "outage_impact");
        assertThat(this.client.listTools().tools()).allSatisfy(tool -> {
            assertThat(tool.description()).isNotBlank();
            assertThat(tool.annotations().readOnlyHint()).isTrue();
        });
    }

    @Test
    void impactFollowsIndirectDependencies() {
        McpSchema.CallToolResult result = call("outage_impact", Map.of("name", "orders-db"));

        assertThat(result.isError()).isNotEqualTo(true);
        // web-shop never calls the database itself: web-shop -> cart -> payments -> orders-db
        assertThat(result.structuredContent().toString()).contains("payments", "stock", "reports", "cart", "web-shop")
            .doesNotContain("login");
    }

    @Test
    void searchFindsByDescription() {
        assertThat(call("search_services", Map.of("text", "DATABASE")).structuredContent().toString())
            .contains("orders-db", "users-db")
            .doesNotContain("web-shop");
    }

    @Test
    void searchNeedsEveryWordInAnyOrder() {
        assertThat(call("search_services", Map.of("text", "orders database")).structuredContent().toString())
            .contains("orders-db")
            .doesNotContain("users-db", "reports");
    }

    @Test
    void anEmptySearchIsAnErrorAndNotTheWholeCatalogue() {
        McpSchema.CallToolResult result = call("search_services", Map.of("text", "  "));

        assertThat(result.isError()).isTrue();
        assertThat(result.content().toString()).contains("Give a word to look for");
    }

    @Test
    void namesIgnoreCaseAndOuterSpaces() {
        McpSchema.CallToolResult result = call("outage_impact", Map.of("name", " Orders-DB "));

        assertThat(result.isError()).isNotEqualTo(true);
        assertThat(result.structuredContent().toString()).contains("failed=orders-db", "payments");
    }

    @Test
    void anUnknownNameGivesTheModelAUsefulError() {
        McpSchema.CallToolResult result = call("get_service", Map.of("name", "basket"));

        assertThat(result.isError()).isTrue();
        assertThat(result.content().toString()).contains("No service named 'basket'", "cart");
    }

    @Test
    void runbooksAreResources() {
        McpSchema.ReadResourceResult result = this.client
            .readResource(McpSchema.ReadResourceRequest.builder("runbook://stock").build());

        assertThat(result.contents().toString()).contains("Restart the sync job");
    }

    @Test
    void thePromptNamesTheService() {
        McpSchema.GetPromptResult result = this.client
            .getPrompt(McpSchema.GetPromptRequest.builder("triage").arguments(Map.of("service", "login")).build());

        assertThat(result.messages().toString()).contains("login is down");
    }

    @Test
    void requestsWithoutTheTokenAreRejected() throws Exception {
        assertThat(post(null, null)).isEqualTo(401);
        assertThat(post("Bearer wrong", null)).isEqualTo(401);
    }

    @Test
    void otherWebsitesAreRejectedEvenWithTheToken() throws Exception {
        assertThat(post("Bearer " + TOKEN, "https://evil.example")).isEqualTo(403);
    }

    private McpSchema.CallToolResult call(String tool, Map<String, Object> arguments) {
        return this.client.callTool(McpSchema.CallToolRequest.builder(tool).arguments(arguments).build());
    }

    private int post(String authorization, String origin) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + this.port + "/mcp"))
            .header("Content-Type", "application/json")
            .header("Accept", "application/json, text/event-stream")
            .POST(HttpRequest.BodyPublishers.ofString("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}"));
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        if (origin != null) {
            request.header("Origin", origin);
        }
        try (HttpClient http = HttpClient.newHttpClient()) {
            return http.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
        }
    }
}
