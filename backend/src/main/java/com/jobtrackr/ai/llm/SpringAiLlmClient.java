package com.jobtrackr.ai.llm;

import java.util.List;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;

/**
 * LLM tasks through Spring AI's ChatClient. {@code .entity(Type.class)} asks the model for JSON matching the
 * record's schema and maps it back, so prompts stay free of hand-written JSON examples.
 * With the Anthropic provider, Spring AI 2.x calls Claude through the official Anthropic Java SDK.
 */
public class SpringAiLlmClient implements LlmClient {

    private final ChatClient chatClient;
    private final LlmResponseCache cache;
    private final String name;

    public SpringAiLlmClient(ChatModel chatModel, LlmResponseCache cache, String name) {
        this.chatClient = ChatClient.create(chatModel);
        this.cache = cache;
        this.name = name;
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public JdExtraction extractJobDescription(String jobDescriptionText) {
        return cache.getOrLoad("jd-extract", name, jobDescriptionText, JdExtraction.class, () -> chatClient.prompt()
                .system(Prompts.JD_EXTRACTION_SYSTEM)
                .user(user -> user.text(Prompts.JD_EXTRACTION_USER).param("jd", jobDescriptionText))
                .call()
                .entity(JdExtraction.class));
    }

    @Override
    public boolean supportsRewrites() {
        return true;
    }

    @Override
    public List<BulletRewrite> rewriteBullets(RewriteRequest request) {
        if (request.bullets().isEmpty()) {
            return List.of();
        }
        String input = Prompts.renderRewriteInput(request);
        RewriteBatch batch = cache.getOrLoad("bullet-rewrite", name, input, RewriteBatch.class, () -> chatClient.prompt()
                .system(Prompts.REWRITE_SYSTEM)
                .user(user -> user.text(Prompts.REWRITE_USER).param("input", input))
                .call()
                .entity(RewriteBatch.class));
        return batch == null || batch.rewrites() == null ? List.of() : batch.rewrites();
    }

    /** Wrapper object: structured output is more reliable with a top-level object than a bare array. */
    public record RewriteBatch(List<BulletRewrite> rewrites) {
    }
}
