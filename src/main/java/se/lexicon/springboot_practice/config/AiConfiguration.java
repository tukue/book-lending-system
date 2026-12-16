package se.lexicon.springboot_practice.config;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import se.lexicon.springboot_practice.ai.AiModelProvider;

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

        @Bean({"aiChatModel", "recommendationChatModel"})
        ChatModel aiChatModel(AiProperties properties,
                @Qualifier("aiHttpClient") HttpClient httpClient, ObjectProvider<AiModelProvider> providers) {
            var matches = providers.stream()
                    .filter(provider -> provider.id().equals(properties.provider())).toList();
            if (matches.size() != 1) {
                throw new IllegalStateException("Expected exactly one AI provider for '"
                        + properties.provider() + "', found " + matches.size());
            }
            return matches.getFirst().createChatModel(properties, httpClient);
        }

        @Bean({"aiChatClient", "recommendationChatClient"})
        ChatClient aiChatClient(@Qualifier("aiChatModel") ChatModel model) {
            return ChatClient.create(model);
        }
    }
}
