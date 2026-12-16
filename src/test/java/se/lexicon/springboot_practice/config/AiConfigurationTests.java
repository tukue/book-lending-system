package se.lexicon.springboot_practice.config;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import se.lexicon.springboot_practice.ai.AiModelProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AiConfigurationTests {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(AiConfiguration.class);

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
        when(duplicate.id()).thenReturn("test-provider");
        configuredRunner().withBean("duplicateProvider", AiModelProvider.class, () -> duplicate)
                .withPropertyValues("library.ai.enabled=true")
                .run(context -> assertThat(context.getStartupFailure())
                        .hasRootCauseMessage("Expected exactly one AI provider for 'test-provider', found 2"));
    }

    @Test
    void enabledWithoutAnyProviderFailsWithAnExplicitError() {
        new ApplicationContextRunner().withUserConfiguration(AiConfiguration.class)
                .withPropertyValues("library.ai.enabled=true", "library.ai.provider=test-provider",
                        "library.ai.base-url=https://model.example", "library.ai.model=test-model")
                .run(context -> assertThat(context.getStartupFailure())
                        .hasRootCauseMessage("Expected exactly one AI provider for 'test-provider', found 0"));
    }

    @Test
    void selectedProviderReceivesConfiguredOptionsAndManagedClient() {
        AiModelProvider provider = provider("custom", mock(ChatModel.class));
        runner.withBean("customProvider", AiModelProvider.class, () -> provider)
                .withPropertyValues("library.ai.enabled=true", "library.ai.provider=custom",
                        "library.ai.base-url=https://model.example", "library.ai.model=chosen-model",
                        "library.ai.connect-timeout-seconds=3", "library.ai.read-timeout-seconds=17",
                        "library.ai.max-output-tokens=128", "library.ai.temperature=0.1")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    AiProperties properties = context.getBean(AiProperties.class);
                    assertThat(properties.model()).isEqualTo("chosen-model");
                    assertThat(properties.baseUrl().toString()).isEqualTo("https://model.example");
                    assertThat(properties.readTimeoutSeconds()).isEqualTo(17);
                    assertThat(properties.maxOutputTokens()).isEqualTo(128);
                    assertThat(properties.temperature()).isEqualTo(0.1);
                    HttpClient client = context.getBean("aiHttpClient", HttpClient.class);
                    assertThat(client.connectTimeout()).contains(Duration.ofSeconds(3));
                    assertThat(client.followRedirects()).isEqualTo(HttpClient.Redirect.NEVER);
                    verify(provider).createChatModel(properties, client);
                });
    }

    @Test
    void configuredChatClientDelegatesOnlyWhenCalled() {
        ChatModel model = mock(ChatModel.class);
        when(model.getOptions()).thenReturn(ChatOptions.builder().build());
        when(model.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of(
                new Generation(new AssistantMessage("Configured response")))));
        configuredRunner(model).run(context -> {
            assertThat(context).hasNotFailed();
            verifyNoInteractions(model);
            String reply = context.getBean(ChatClient.class).prompt()
                    .user("Test configuration").call().content();
            assertThat(reply).isEqualTo("Configured response");
            verify(model).call(any(Prompt.class));
        });
    }

    @Test
    void modelErrorsArePropagatedWithoutAdditionalAttempts() {
        ChatModel model = mock(ChatModel.class);
        var failure = new IllegalStateException("Provider unavailable");
        when(model.getOptions()).thenReturn(ChatOptions.builder().build());
        when(model.call(any(Prompt.class))).thenThrow(failure);
        configuredRunner(model).run(context -> {
            assertThat(context).hasNotFailed();
            assertThatThrownBy(() -> context.getBean(ChatClient.class).prompt()
                    .user("Test provider failure").call().content()).isSameAs(failure);
            verify(model).call(any(Prompt.class));
        });
    }

    @Test
    void enabledRequiresExplicitProviderServerAndModel() {
        runner.withPropertyValues("library.ai.enabled=true")
                .run(context -> assertThat(context).hasFailed());
        for (String missing : new String[]{"provider", "base-url", "model"}) {
            var settings = new ArrayList<>(List.of(
                    "library.ai.enabled=true", "library.ai.provider=test-provider",
                    "library.ai.base-url=https://model.example", "library.ai.model=test-model"));
            settings.removeIf(setting -> setting.startsWith("library.ai." + missing + "="));
            runner.withBean("testProvider", AiModelProvider.class,
                            () -> provider("test-provider", mock(ChatModel.class)))
                    .withPropertyValues(settings.toArray(String[]::new))
                    .run(context -> assertThat(context).hasFailed());
        }
    }

    private ApplicationContextRunner configuredRunner() {
        return configuredRunner(mock(ChatModel.class));
    }

    private ApplicationContextRunner configuredRunner(ChatModel model) {
        return runner.withBean("testProvider", AiModelProvider.class,
                        () -> provider("test-provider", model))
                .withPropertyValues("library.ai.enabled=true", "library.ai.provider=test-provider",
                        "library.ai.base-url=https://model.example", "library.ai.model=test-model");
    }

    private AiModelProvider provider(String id, ChatModel model) {
        AiModelProvider provider = mock(AiModelProvider.class);
        when(provider.id()).thenReturn(id);
        when(provider.createChatModel(any(), any())).thenReturn(model);
        return provider;
    }
}
