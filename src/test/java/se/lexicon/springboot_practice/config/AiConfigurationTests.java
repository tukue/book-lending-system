package se.lexicon.springboot_practice.config;

import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import se.lexicon.springboot_practice.ai.AiModelProvider;
import se.lexicon.springboot_practice.ai.OllamaAiModelProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiConfigurationTests {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(AiConfiguration.class, OllamaAiModelProvider.class);

    @Test
    void disabledByDefaultWithoutCreatingAnAiClient() {
        runner.run(context -> {
            assertThat(context).hasNotFailed().doesNotHaveBean(ChatModel.class)
                    .doesNotHaveBean(ChatClient.class).doesNotHaveBean("aiHttpClient");
            assertThat(context).doesNotHaveBean(AiProperties.class);
        });
    }

    @Test
    void explicitDisableDoesNotCreateAnAiClient() {
        runner.withPropertyValues("library.ai.enabled=false").run(context ->
                assertThat(context).hasNotFailed().doesNotHaveBean(ChatClient.class));
    }

    @Test
    void invalidConfigurationFailsAtStartup() {
        for (String invalidProperty : new String[]{
                "library.ai.provider=", "library.ai.base-url=", "library.ai.model=",
                "library.ai.connect-timeout-seconds=0",
                "library.ai.read-timeout-seconds=301", "library.ai.max-output-tokens=-1",
                "library.ai.temperature=3", "library.ai.base-url=file:///tmp/model",
                "library.ai.base-url=http://user:password@localhost:11434",
                "library.ai.provider=unknown"}) {
            configuredRunner().withPropertyValues(invalidProperty)
                    .run(context -> assertThat(context).hasFailed());
        }
    }

    @Test
    void customProviderCanBeSelectedWithoutChangingSharedConfiguration() {
        ChatModel model = mock(ChatModel.class);
        AiModelProvider provider = mock(AiModelProvider.class);
        when(provider.id()).thenReturn("custom");
        when(provider.createChatModel(any(), any())).thenReturn(model);

        configuredRunner().withBean("customProvider", AiModelProvider.class, () -> provider)
                .withPropertyValues("library.ai.enabled=true", "library.ai.provider=custom")
                .run(context -> {
                    assertThat(context).hasNotFailed().hasSingleBean(ChatClient.class);
                    assertThat(context.getBean("aiChatModel")).isSameAs(model);
                    assertThat(context.getBean("aiChatClient")).isInstanceOf(ChatClient.class);
                    verify(provider).createChatModel(context.getBean(AiProperties.class),
                            context.getBean("aiHttpClient", java.net.http.HttpClient.class));
                });
    }

    @Test
    void duplicateProviderIdsFailWithAnExplicitError() {
        AiModelProvider duplicate = mock(AiModelProvider.class);
        when(duplicate.id()).thenReturn("ollama");
        configuredRunner().withBean("duplicateProvider", AiModelProvider.class, () -> duplicate)
                .withPropertyValues("library.ai.enabled=true")
                .run(context -> assertThat(context.getStartupFailure())
                        .hasRootCauseMessage("Expected exactly one AI provider for 'ollama', found 2"));
    }

    @Test
    void enabledWithoutAnyProviderFailsWithAnExplicitError() {
        new ApplicationContextRunner().withUserConfiguration(AiConfiguration.class)
                .withPropertyValues("library.ai.enabled=true", "library.ai.provider=ollama",
                        "library.ai.base-url=http://127.0.0.1:11434", "library.ai.model=test-model")
                .run(context -> assertThat(context.getStartupFailure())
                        .hasRootCauseMessage("Expected exactly one AI provider for 'ollama', found 0"));
    }

    @Test
    void configuredClientUsesModelAndOptionsWithoutContactingServerAtStartup() throws IOException {
        var requests = new AtomicInteger();
        var requestBody = new AtomicReference<String>();
        var requestPath = new AtomicReference<String>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requests.incrementAndGet();
            requestPath.set(exchange.getRequestURI().getPath());
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response = """
                    {"model":"test-model","created_at":"2026-12-16T12:00:00Z",
                     "message":{"role":"assistant","content":"Configured response"},
                     "done":true,"done_reason":"stop","prompt_eval_count":5,"eval_count":2}
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (var output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
        server.start();
        try {
            enabledRunner(server).withPropertyValues("library.ai.model=test-model",
                    "library.ai.max-output-tokens=128", "library.ai.temperature=0.1")
                    .run(context -> {
                        assertThat(context).hasNotFailed().hasSingleBean(ChatClient.class);
                        assertThat(requests).hasValue(0);
                        String reply = context.getBean(ChatClient.class).prompt()
                                .user("Test configuration").call().content();
                        assertThat(reply).isEqualTo("Configured response");
                        assertThat(requests).hasValue(1);
                        assertThat(requestPath).hasValue("/api/chat");
                        var json = JsonPath.parse(requestBody.get());
                        assertThat(json.read("$.model", String.class)).isEqualTo("test-model");
                        assertThat(json.read("$.options.num_predict", Integer.class)).isEqualTo(128);
                        assertThat(json.read("$.options.temperature", Double.class)).isEqualTo(0.1);
                        assertThat(json.read("$.stream", Boolean.class)).isFalse();
                    });
        }
        finally {
            server.stop(0);
        }
    }

    @Test
    void providerErrorsAreNotRetried() throws IOException {
        var requests = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/chat", exchange -> {
            requests.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            exchange.sendResponseHeaders(500, -1);
            exchange.close();
        });
        server.start();
        try {
            enabledRunner(server).run(context -> {
                assertThat(context).hasNotFailed();
                assertThatThrownBy(() -> context.getBean(ChatClient.class).prompt()
                        .user("Test provider failure").call().content()).isInstanceOf(RuntimeException.class);
                assertThat(requests).hasValue(1);
            });
        }
        finally {
            server.stop(0);
        }
    }

    @Test
    void slowProviderIsBoundedByConfiguredReadTimeout() throws IOException {
        var releaseResponse = new CountDownLatch(1);
        var requests = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/chat", exchange -> {
            requests.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            try {
                releaseResponse.await(10, TimeUnit.SECONDS);
                exchange.sendResponseHeaders(200, -1);
            }
            catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            finally {
                exchange.close();
            }
        });
        server.start();
        try {
            enabledRunner(server).withPropertyValues("library.ai.read-timeout-seconds=1")
                    .run(context -> {
                        try {
                            assertThatThrownBy(() -> context.getBean(ChatClient.class).prompt()
                                    .user("Test timeout").call().content())
                                    .hasStackTraceContaining("HttpTimeoutException");
                            assertThat(requests).hasValue(1);
                        }
                        finally {
                            releaseResponse.countDown();
                        }
                    });
        }
        finally {
            releaseResponse.countDown();
            server.stop(0);
        }
    }

    @Test
    void enabledRequiresExplicitProviderServerAndModel() {
        runner.withPropertyValues("library.ai.enabled=true")
                .run(context -> assertThat(context).hasFailed());
        for (String missing : new String[]{"provider", "base-url", "model"}) {
            var settings = new java.util.ArrayList<>(java.util.List.of(
                    "library.ai.enabled=true", "library.ai.provider=ollama",
                    "library.ai.base-url=http://127.0.0.1:11434", "library.ai.model=test-model"));
            settings.removeIf(setting -> setting.startsWith("library.ai." + missing + "="));
            runner.withPropertyValues(settings.toArray(String[]::new))
                    .run(context -> assertThat(context).hasFailed());
        }
    }

    private ApplicationContextRunner configuredRunner() {
        return runner.withPropertyValues("library.ai.enabled=true", "library.ai.provider=ollama",
                "library.ai.base-url=http://127.0.0.1:11434", "library.ai.model=test-model");
    }

    private ApplicationContextRunner enabledRunner(HttpServer server) {
        return configuredRunner().withPropertyValues(
                "library.ai.base-url=http://127.0.0.1:" + server.getAddress().getPort());
    }
}
