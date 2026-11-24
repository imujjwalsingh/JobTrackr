package com.jobtrackr.resume.service;

import com.jobtrackr.common.error.BadRequestException;
import com.jobtrackr.common.error.NotFoundException;
import com.jobtrackr.common.events.EntityEvent;
import com.jobtrackr.common.events.EventPublisher;
import com.jobtrackr.common.events.Topics;
import com.jobtrackr.resume.domain.ChunkKind;
import com.jobtrackr.resume.domain.Resume;
import com.jobtrackr.resume.domain.ResumeChunk;
import com.jobtrackr.resume.domain.ResumeVersion;
import com.jobtrackr.resume.domain.SourceFormat;
import com.jobtrackr.resume.domain.VersionStatus;
import com.jobtrackr.resume.latex.LatexResumeParser;
import com.jobtrackr.resume.latex.LatexText;
import com.jobtrackr.resume.latex.ParsedChunk;
import com.jobtrackr.resume.repository.ResumeChunkRepository;
import com.jobtrackr.resume.repository.ResumeRepository;
import com.jobtrackr.resume.repository.ResumeVersionRepository;
import com.jobtrackr.resume.web.dto.ResumeResponse;
import com.jobtrackr.resume.web.dto.ResumeVersionResponse;
import com.jobtrackr.resume.web.dto.ResumeVersionSummary;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ResumeService {

    private final ResumeRepository resumes;
    private final ResumeVersionRepository versions;
    private final ResumeChunkRepository chunks;
    private final LatexResumeParser parser;
    private final EventPublisher events;

    public ResumeService(ResumeRepository resumes, ResumeVersionRepository versions, ResumeChunkRepository chunks,
            LatexResumeParser parser, EventPublisher events) {
        this.resumes = resumes;
        this.versions = versions;
        this.chunks = chunks;
        this.parser = parser;
        this.events = events;
    }

    /** Parses synchronously (fast, and the user gets immediate feedback); embeddings are computed async. */
    public ResumeResponse create(UUID userId, String name, String latexSource) {
        List<ParsedChunk> parsed = parser.parse(latexSource);
        if (parsed.stream().noneMatch(c -> c.kind() == ChunkKind.BULLET)) {
            throw new BadRequestException("RESUME_HAS_NO_BULLETS", "No bullet points were found. JobTrackr reads "
                    + "\\item and \\resumeItem{...} entries between \\begin{document} and \\end{document}.");
        }
        Resume resume = resumes.save(new Resume(userId, name.strip(), SourceFormat.LATEX));
        ResumeVersion version = saveVersion(userId, resume.getId(), null, 1, "Original", latexSource, parsed);
        return ResumeResponse.from(resume, List.of(ResumeVersionSummary.from(version)));
    }

    @Transactional(readOnly = true)
    public List<ResumeResponse> list(UUID userId) {
        List<Resume> all = resumes.findAllByUserIdOrderByCreatedAtDesc(userId);
        Map<UUID, List<ResumeVersionSummary>> versionsByResume = versions
                .findAllByResumeIdInOrderByVersionNumberDesc(all.stream().map(Resume::getId).toList()).stream()
                .collect(Collectors.groupingBy(ResumeVersion::getResumeId,
                        Collectors.mapping(ResumeVersionSummary::from, Collectors.toList())));
        return all.stream()
                .map(r -> ResumeResponse.from(r, versionsByResume.getOrDefault(r.getId(), List.of())))
                .toList();
    }

    @Transactional(readOnly = true)
    public ResumeResponse get(UUID userId, UUID resumeId) {
        Resume resume = resumes.findByIdAndUserId(resumeId, userId)
                .orElseThrow(() -> new NotFoundException("Resume", resumeId));
        List<ResumeVersionSummary> summaries = versions
                .findAllByResumeIdInOrderByVersionNumberDesc(List.of(resumeId)).stream()
                .map(ResumeVersionSummary::from)
                .toList();
        return ResumeResponse.from(resume, summaries);
    }

    public void delete(UUID userId, UUID resumeId) {
        resumes.delete(resumes.findByIdAndUserId(resumeId, userId)
                .orElseThrow(() -> new NotFoundException("Resume", resumeId)));
    }

    @Transactional(readOnly = true)
    public ResumeVersionResponse getVersion(UUID userId, UUID versionId) {
        ResumeVersion version = loadVersion(userId, versionId);
        return ResumeVersionResponse.from(version, chunks.findAllByResumeVersionIdOrderByPosition(versionId));
    }

    @Transactional(readOnly = true)
    public ExportedResume export(UUID userId, UUID versionId) {
        ResumeVersion version = loadVersion(userId, versionId);
        Resume resume = resumes.findById(version.getResumeId()).orElseThrow();
        String base = resume.getName().replaceAll("[^A-Za-z0-9_-]+", "-").replaceAll("(^-+|-+$)", "");
        String fileName = (base.isEmpty() ? "resume" : base) + "-v" + version.getVersionNumber() + ".tex";
        return new ExportedResume(fileName, version.getContent());
    }

    // ---- Public API for other modules ----

    @Transactional(readOnly = true)
    public void assertVersionOwned(UUID userId, UUID versionId) {
        loadVersion(userId, versionId);
    }

    @Transactional(readOnly = true)
    public ResumeVersionView getVersionView(UUID userId, UUID versionId) {
        ResumeVersion version = loadVersion(userId, versionId);
        List<ResumeVersionView.ChunkView> views = chunks.findAllByResumeVersionIdOrderByPosition(versionId).stream()
                .map(c -> new ResumeVersionView.ChunkView(c.getId(), c.getSection().name(), c.getText(),
                        c.getKind() == ChunkKind.BULLET, c.getKind() == ChunkKind.SKILLS))
                .toList();
        return new ResumeVersionView(version.getId(), version.getResumeId(),
                version.getStatus() == VersionStatus.READY, version.getLabel(), views);
    }

    /**
     * Creates a child version where the given bullets are replaced (chunk id -> new plain text).
     * Replacements are spliced into the LaTeX source at the stored spans, from the end of the document
     * backwards so earlier offsets stay valid. Text is LaTeX-escaped; nothing else in the file changes.
     */
    public ResumeVersionSummary createDerivedVersion(UUID userId, UUID parentVersionId,
            Map<UUID, String> newBulletTexts, String label) {
        ResumeVersion parent = loadVersion(userId, parentVersionId);
        resumes.findForUpdate(parent.getResumeId());
        Map<UUID, ResumeChunk> parentChunks = chunks.findAllByResumeVersionIdOrderByPosition(parentVersionId).stream()
                .collect(Collectors.toMap(ResumeChunk::getId, Function.identity()));

        List<ResumeChunk> targets = new ArrayList<>();
        for (UUID chunkId : newBulletTexts.keySet()) {
            ResumeChunk chunk = parentChunks.get(chunkId);
            if (chunk == null || chunk.getKind() != ChunkKind.BULLET) {
                throw new BadRequestException("INVALID_CHUNK", "Chunk " + chunkId + " is not a bullet of this version");
            }
            targets.add(chunk);
        }
        targets.sort(Comparator.comparingInt(ResumeChunk::getSourceStart).reversed());
        StringBuilder content = new StringBuilder(parent.getContent());
        for (ResumeChunk chunk : targets) {
            content.replace(chunk.getSourceStart(), chunk.getSourceEnd(),
                    LatexText.escape(newBulletTexts.get(chunk.getId()).strip()));
        }
        String newContent = content.toString();
        int number = versions.maxVersionNumber(parent.getResumeId()) + 1;
        String safeLabel = label.length() > 200 ? label.substring(0, 200) : label;
        ResumeVersion version = saveVersion(userId, parent.getResumeId(), parent.getId(), number, safeLabel,
                newContent, parser.parse(newContent));
        return ResumeVersionSummary.from(version);
    }

    private ResumeVersion saveVersion(UUID userId, UUID resumeId, UUID parentId, int number, String label,
            String content, List<ParsedChunk> parsed) {
        ResumeVersion version = versions.save(new ResumeVersion(resumeId, parentId, number, label, content));
        List<ResumeChunk> rows = new ArrayList<>(parsed.size());
        for (int i = 0; i < parsed.size(); i++) {
            ParsedChunk p = parsed.get(i);
            rows.add(new ResumeChunk(version.getId(), i, p.section(), p.kind(), p.text(), p.start(), p.end()));
        }
        chunks.saveAll(rows);
        events.publish(Topics.RESUME_VERSION_CREATED, version.getId().toString(),
                new EntityEvent(version.getId(), userId));
        return version;
    }

    private ResumeVersion loadVersion(UUID userId, UUID versionId) {
        return versions.findOwned(versionId, userId)
                .orElseThrow(() -> new NotFoundException("Resume version", versionId));
    }

    public record ExportedResume(String fileName, String content) {
    }
}
