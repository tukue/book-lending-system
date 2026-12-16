package se.lexicon.springboot_practice.ai;

import java.net.http.HttpClient;
import org.springframework.ai.chat.model.ChatModel;
import se.lexicon.springboot_practice.config.AiProperties;

/**
 * Extension point for model integrations. Register implementations as Spring beans.
 * Implementations must not contact a server in their constructors or during creation.
 */
public interface AiModelProvider {

    String id();

    /**
     * Create a synchronous model using the configured timeouts and generation limits.
     * The supplied HTTP client is managed by Spring; providers must not close it.
     */
    ChatModel createChatModel(AiProperties properties, HttpClient httpClient);
}
