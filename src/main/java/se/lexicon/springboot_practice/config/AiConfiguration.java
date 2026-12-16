package se.lexicon.springboot_practice.config;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.ollama.management.ModelManagementOptions;
import org.springframework.ai.ollama.management.PullModelStrategy;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AiProperties.class)
public class AiConfiguration {

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(prefix = "library.ai", name = "enabled", havingValue = "true")
    static class EnabledAiConfiguration {

        @Bean(destroyMethod = "close")
        HttpClient aiHttpClient(AiProperties properties) {
            return HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(properties.connectTimeoutSeconds()))
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .build();
        }

        @Bean
        ChatModel recommendationChatModel(AiProperties properties,
                @Qualifier("aiHttpClient") HttpClient httpClient) {
            var requestFactory = new JdkClientHttpRequestFactory(httpClient);
            requestFactory.setReadTimeout(Duration.ofSeconds(properties.readTimeoutSeconds()));

            var api = OllamaApi.builder()
                    .baseUrl(properties.baseUrl().toString())
                    .restClientBuilder(RestClient.builder().requestFactory(requestFactory))
                    .build();

            return switch (properties.provider()) {
                case OLLAMA -> OllamaChatModel.builder()
                        .ollamaApi(api)
                        .options(OllamaChatOptions.builder()
                                .model(properties.model())
                                .temperature(properties.temperature())
                                .numPredict(properties.maxOutputTokens())
                                .build())
                        // Provision models explicitly; application startup must not download them.
                        .modelManagementOptions(ModelManagementOptions.builder()
                                .pullModelStrategy(PullModelStrategy.NEVER).build())
                        // A single attempt avoids amplifying a slow or unavailable local model.
                        .retryTemplate(new RetryTemplate(RetryPolicy.withMaxRetries(0)))
                        .build();
            };
        }

        @Bean
        ChatClient recommendationChatClient(@Qualifier("recommendationChatModel") ChatModel model) {
            return ChatClient.create(model);
        }
    }
}
