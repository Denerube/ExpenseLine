package be.rubikub.expenseline.config;

import dev.langchain4j.http.client.jdk.JdkHttpClient;
import dev.langchain4j.model.chat.Capability;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.mistralai.MistralAiChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Default;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Named;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Set;

/**
 * Produces the {@link ChatModel} beans used by the extraction agents.
 *
 * The active provider is selected via the {@code app.provider} property:
 * <ul>
 *   <li>{@code local}   -> OpenAiChatModel pointing at a local LM Studio server</li>
 *   <li>{@code mistral} -> MistralAiChatModel pointing at the Mistral API</li>
 * </ul>
 */
@ApplicationScoped
public class ChatModelConfig {

    private static final Logger log = Logger.getLogger(ChatModelConfig.class);

    @ConfigProperty(name = "app.provider")
    String provider;

    // --- LM Studio (local) ---
    @ConfigProperty(name = "app.lmstudio.base-url")
    String lmstudioBaseUrl;
    @ConfigProperty(name = "app.lmstudio.api-key")
    String lmstudioApiKey;
    @ConfigProperty(name = "app.lmstudio.small-model")
    String lmstudioSmallModel;
    @ConfigProperty(name = "app.lmstudio.large-model")
    String lmstudioLargeModel;

    // --- Mistral API (remote) ---
    @ConfigProperty(name = "app.mistral.api-key")
    String mistralApiKey;
    @ConfigProperty(name = "app.mistral.base-url")
    String mistralBaseUrl;
    @ConfigProperty(name = "app.mistral.small-model")
    String mistralSmallModel;
    @ConfigProperty(name = "app.mistral.large-model")
    String mistralLargeModel;

    @Produces
    @Default
    @Named("smallModel")
    public ChatModel smallModel() {
        if ("mistral".equalsIgnoreCase(provider)) {
            log.infof("Using Mistral API for small model: %s", mistralSmallModel);
            return mistralModel(mistralSmallModel, Duration.ofSeconds(60));
        }
        log.infof("Using LM Studio for small model: %s", lmstudioSmallModel);
        return lmStudioModel(lmstudioSmallModel, Duration.ofSeconds(30));
    }

    @Produces
    @Named("largeModel")
    public ChatModel largeModel() {
        if ("mistral".equalsIgnoreCase(provider)) {
            log.infof("Using Mistral API for large model: %s", mistralLargeModel);
            return mistralModel(mistralLargeModel, Duration.ofSeconds(120));
        }
        log.infof("Using LM Studio for large model: %s", lmstudioLargeModel);
        return lmStudioModel(lmstudioLargeModel, Duration.ofSeconds(60));
    }

    // ------------------------------------------------------------------------------------------
    // Local: LM Studio (OpenAI-compatible endpoint)
    // ------------------------------------------------------------------------------------------
    private ChatModel lmStudioModel(String modelName, Duration timeout) {
        HttpClient.Builder httpClientBuilder = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(10));

        var langchainHttpClientBuilder = JdkHttpClient.builder()
                .httpClientBuilder(httpClientBuilder);

        return OpenAiChatModel.builder()
                .baseUrl(lmstudioBaseUrl)
                .modelName(modelName)
                .apiKey(lmstudioApiKey)
                .timeout(timeout)
                .httpClientBuilder(langchainHttpClientBuilder)
                .logRequests(true)
                .logResponses(true)
                .temperature(0.0)
                .supportedCapabilities(Set.of(Capability.RESPONSE_FORMAT_JSON_SCHEMA))
                .build();
    }

    // ------------------------------------------------------------------------------------------
    // Remote: Mistral API
    // ------------------------------------------------------------------------------------------
    private ChatModel mistralModel(String modelName, Duration timeout) {
        return MistralAiChatModel.builder()
                .baseUrl(mistralBaseUrl)
                .apiKey(mistralApiKey)
                .modelName(modelName)
                .timeout(timeout)
                .logRequests(true)
                .logResponses(true)
                .temperature(0.0)
                .supportedCapabilities(Set.of(Capability.RESPONSE_FORMAT_JSON_SCHEMA))
                .build();
    }
}
