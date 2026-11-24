package com.jobtrackr.resume.service;

import com.jobtrackr.ai.embedding.EmbeddingClient;
import com.jobtrackr.resume.domain.ResumeChunk;
import com.jobtrackr.resume.domain.VersionStatus;
import com.jobtrackr.resume.repository.ChunkEmbeddingRepository;
import com.jobtrackr.resume.repository.ResumeChunkRepository;
import com.jobtrackr.resume.repository.ResumeVersionRepository;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Async worker: embeds every chunk of a new resume version, then marks the version READY for matching. */
@Component
public class ResumeEmbeddingProcessor {

    private static final Logger log = LoggerFactory.getLogger(ResumeEmbeddingProcessor.class);

    private final ResumeVersionRepository versions;
    private final ResumeChunkRepository chunks;
    private final ChunkEmbeddingRepository chunkEmbeddings;
    private final EmbeddingClient embeddingClient;
    private final TransactionTemplate tx;

    public ResumeEmbeddingProcessor(ResumeVersionRepository versions, ResumeChunkRepository chunks,
            ChunkEmbeddingRepository chunkEmbeddings, EmbeddingClient embeddingClient, TransactionTemplate tx) {
        this.versions = versions;
        this.chunks = chunks;
        this.chunkEmbeddings = chunkEmbeddings;
        this.embeddingClient = embeddingClient;
        this.tx = tx;
    }

    public void process(UUID versionId) {
        List<ResumeChunk> toEmbed = tx.execute(status -> versions.findById(versionId)
                .filter(v -> v.getStatus() == VersionStatus.PROCESSING)
                .map(v -> chunks.findAllByResumeVersionIdOrderByPosition(versionId))
                .orElse(null));
        if (toEmbed == null) {
            log.debug("Resume version {} already processed or deleted; skipping", versionId);
            return;
        }
        try {
            List<float[]> vectors = embeddingClient.embed(toEmbed.stream().map(ResumeChunk::getText).toList());
            tx.executeWithoutResult(status -> {
                chunkEmbeddings.saveEmbeddings(toEmbed.stream().map(ResumeChunk::getId).toList(), vectors);
                versions.findById(versionId).ifPresent(v -> v.markReady());
            });
            log.info("Resume version {} embedded ({} chunks)", versionId, toEmbed.size());
        } catch (RuntimeException e) {
            log.error("Embedding resume version {} failed", versionId, e);
            tx.executeWithoutResult(status -> versions.findById(versionId)
                    .ifPresent(v -> v.markFailed("Could not compute embeddings. Please try again later.")));
        }
    }
}
