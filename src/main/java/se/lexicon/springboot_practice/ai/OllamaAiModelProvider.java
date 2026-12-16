package se.lexicon.springboot_practice.ai;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.ollama.management.ModelManagementOptions;
import org.springframework.ai.ollama.management.PullModelStrategy;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.stereotype.Component;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import se.lexicon.springboot_practice.config.AiProperties;

@Component
public class OllamaAiModelProvider implements AiModelProvider {

    @Override
    public String id() {
        return "ollama";
    }

    @Override
    public ChatModel createChatModel(AiProperties properties, HttpClient httpClient) {
        var requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(properties.readTimeoutSeconds()));

        var api = OllamaApi.builder()
                .baseUrl(properties.baseUrl().toString())
                .restClientBuilder(RestClient.builder().requestFactory(requestFactory))
                .build();

        return OllamaChatModel.builder()
                .ollamaApi(api)
                .options(OllamaChatOptions.builder()
                        .model(properties.model())
                        .temperature(properties.temperature())
                        .numPredict(properties.maxOutputTokens())
                        .build())
                // Provision models explicitly; application startup must not download them.
                .modelManagementOptions(ModelManagementOptions.builder()
                        .pullModelStrategy(PullModelStrategy.NEVER).build())
                // One attempt avoids amplifying a slow or unavailable local model.
                .retryTemplate(new RetryTemplate(RetryPolicy.withMaxRetries(0)))
                .build();
    }
}
