package com.jobtrackr.ai;

import com.jobtrackr.ai.embedding.CachingEmbeddingClient;
import com.jobtrackr.ai.embedding.EmbeddingClient;
import com.jobtrackr.ai.embedding.HashingEmbeddingClient;
import com.jobtrackr.ai.embedding.SpringAiEmbeddingClient;
import com.jobtrackr.ai.llm.LlmClient;
import com.jobtrackr.ai.llm.LlmResponseCache;
import com.jobtrackr.ai.llm.RuleBasedLlmClient;
import com.jobtrackr.ai.llm.SpringAiLlmClient;
import com.jobtrackr.ai.skills.SkillLexicon;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Picks implementations of our AI ports from whatever Spring AI auto-configured. The provider is chosen
 * purely by properties (spring.ai.model.chat / spring.ai.model.embedding); no code changes are needed
 * to swap Claude for OpenAI, or the local ONNX model for OpenAI embeddings.
 */
@Configuration(proxyBeanMethods = false)
public class AiConfig {

    private static final Logger log = LoggerFactory.getLogger(AiConfig.class);

    @Bean
    EmbeddingClient embeddingClient(ObjectProvider<EmbeddingModel> embeddingModels, AiProperties properties,
            SkillLexicon lexicon, StringRedisTemplate redis, Environment env) {
        EmbeddingModel model = embeddingModels.getIfUnique();
        if (model == null) {
            log.warn("No embedding provider configured (spring.ai.model.embedding=none): using offline hashing "
                    + "embeddings. Match quality is lexical only.");
            return new HashingEmbeddingClient(lexicon, properties.embeddingDimensions());
        }
        String provider = env.getProperty("spring.ai.model.embedding", "unknown");
        String modelId = provider + "-" + properties.embeddingDimensions();
        log.info("Embeddings provided by '{}'", provider);
        return new CachingEmbeddingClient(
                new SpringAiEmbeddingClient(model, modelId, properties.embeddingDimensions()), redis);
    }

    @Bean
    LlmClient llmClient(ObjectProvider<ChatModel> chatModels, LlmResponseCache cache, SkillLexicon lexicon,
            Environment env) {
        ChatModel chatModel = chatModels.getIfUnique();
        if (chatModel == null) {
            log.warn("No chat provider configured (spring.ai.model.chat=none): JD extraction is rule-based and "
                    + "bullet rewrites are disabled.");
            return new RuleBasedLlmClient(lexicon);
        }
        String provider = env.getProperty("spring.ai.model.chat", "unknown");
        String model = switch (provider) {
            case "anthropic" -> env.getProperty("spring.ai.anthropic.chat.model", "default");
            case "openai" -> env.getProperty("spring.ai.openai.chat.options.model", "default");
            default -> "default";
        };
        log.info("LLM tasks handled by {}/{}", provider, model);
        return new SpringAiLlmClient(chatModel, cache, provider + "/" + model);
    }
}
