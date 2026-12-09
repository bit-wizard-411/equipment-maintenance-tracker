package com.armand.maintenancetracker.service;

import com.armand.maintenancetracker.config.AiProperties;
import com.armand.maintenancetracker.entity.ManualDocument;
import com.armand.maintenancetracker.exception.AiUnavailableException;
import com.armand.maintenancetracker.exception.DuplicateResourceException;
import com.armand.maintenancetracker.repository.ManualDocumentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Owns the local manual index: reads the bundled SOPs, ingests administrator uploads,
 * persists the embeddings, and performs similarity search.
 *
 * The index is built lazily on the first AI request so the application can start (and
 * CI can run) without Ollama. The first request downloads no data but does embed every
 * chunk, which takes roughly 20-30 seconds on CPU-only hardware.
 */
@Service
public class ManualKnowledgeBase {

    private static final Logger log = LoggerFactory.getLogger(ManualKnowledgeBase.class);
    private static final String CLASS_PATH_MANUALS = "classpath*:ai/manuals/*.md";

    private final SimpleVectorStore vectorStore;
    private final AiProperties properties;
    private final ManualDocumentRepository manualRepository;
    private final ResourcePatternResolver resourcePatternResolver = new PathMatchingResourcePatternResolver();
    private final TokenTextSplitter splitter = TokenTextSplitter.builder()
            .withChunkSize(220)
            .withChunkOverlap(40)
            .withMinChunkSizeChars(100)
            .withKeepSeparator(true)
            .build();

    private volatile boolean ready;

    public ManualKnowledgeBase(SimpleVectorStore vectorStore,
                               AiProperties properties,
                               ManualDocumentRepository manualRepository) {
        this.vectorStore = vectorStore;
        this.properties = properties;
        this.manualRepository = manualRepository;
    }

    public synchronized void ensureReady() {
        if (ready) {
            return;
        }
        if (!properties.isEnabled()) {
            throw new AiUnavailableException(
                    "The AI copilot is disabled. Set APP_AI_ENABLED=true to enable it.");
        }

        Path storePath = Path.of(properties.getVectorStorePath());
        if (Files.isRegularFile(storePath)) {
            try {
                vectorStore.load(storePath.toFile());
                if (manualRepository.count() == 0) {
                    recordSeedMetadata();
                }
                ready = true;
                log.info("Loaded manual vector store from {}", storePath);
                return;
            } catch (RuntimeException ex) {
                log.warn("Could not load vector store at {}; rebuilding from bundled manuals", storePath, ex);
            }
        }

        try {
            ingestBundledManuals();
            saveStore();
            ready = true;
            log.info("Built manual vector store from bundled SOPs ({} documents)", manualRepository.count());
        } catch (RuntimeException ex) {
            throw new AiUnavailableException(
                    "Could not build the manual index. Make sure Ollama is running at "
                            + "http://localhost:11434 and the embedding model is pulled.", ex);
        }
    }

    public List<Document> search(String query) {
        ensureReady();
        List<Document> matches = vectorStore.similaritySearch(SearchRequest.builder()
                .query(query)
                .topK(properties.getTopK())
                .build());
        if (log.isDebugEnabled()) {
            matches.forEach(document -> log.debug("Manual match {} score={}",
                    document.getMetadata().get("source"), document.getScore()));
        }
        // Drop weak matches: passing an unrelated SOP to the model invites invented
        // citations. An empty result is better; the prompt tells the model to say so.
        return matches.stream()
                .filter(document -> document.getScore() == null
                        || document.getScore() >= properties.getSimilarityThreshold())
                .toList();
    }

    public synchronized ManualDocument ingest(MultipartFile file, String title, String username) {
        ensureReady();

        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Choose a non-empty PDF, Markdown, or text file to upload");
        }
        if (file.getSize() > properties.getMaxUploadBytes()) {
            throw new IllegalArgumentException("Manual is larger than the configured upload limit");
        }

        String filename = sanitizeFilename(file.getOriginalFilename());
        if (manualRepository.existsByFilename(filename)) {
            throw new DuplicateResourceException("A manual named '" + filename + "' has already been ingested");
        }

        String resolvedTitle = title == null || title.isBlank() ? stripExtension(filename) : title.trim();
        List<Document> documents = readDocuments(file, resolvedTitle, filename);
        List<Document> chunks = splitter.apply(documents);

        try {
            vectorStore.add(chunks);
            saveStore();
        } catch (RuntimeException ex) {
            throw new AiUnavailableException(
                    "Could not embed the manual. Make sure the local Ollama embedding model is available.", ex);
        }

        ManualDocument manual = new ManualDocument();
        manual.setTitle(resolvedTitle);
        manual.setFilename(filename);
        manual.setChunkCount(chunks.size());
        manual.setUploadedBy(username);
        return manualRepository.save(manual);
    }

    public List<ManualDocument> listManuals() {
        return manualRepository.findAllByOrderByUploadedAtDesc();
    }

    private List<Document> readDocuments(MultipartFile file, String title, String filename) {
        try {
            if (filename.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
                ByteArrayResource resource = new ByteArrayResource(file.getBytes()) {
                    @Override
                    public String getFilename() {
                        return filename;
                    }
                };
                List<Document> pages = new PagePdfDocumentReader(resource).get();
                return pages.stream()
                        .map(page -> withSourceMetadata(page, title, filename))
                        .toList();
            }

            String text = new String(file.getBytes(), StandardCharsets.UTF_8);
            if (text.isBlank()) {
                throw new IllegalArgumentException("The uploaded manual contains no readable text");
            }
            Map<String, Object> metadata = new HashMap<>();
            metadata.put("source", title);
            metadata.put("file", filename);
            metadata.put("page", 1);
            return chunkBySection(text, metadata);
        } catch (IOException ex) {
            throw new IllegalArgumentException("Could not read the uploaded manual", ex);
        }
    }

    private Document withSourceMetadata(Document document, String title, String filename) {
        Map<String, Object> metadata = new HashMap<>(document.getMetadata());
        metadata.put("source", title);
        metadata.put("file", filename);
        if (!metadata.containsKey("page")) {
            metadata.put("page", metadata.getOrDefault("page_number", 1));
        }
        return new Document(document.getText(), metadata);
    }

    /**
     * Split Markdown at level-2/3 headings before token chunking. Without this, a small
     * 220-token window can merge two unrelated fault sections (for example "battery will
     * not hold charge" and "mast drifts down"), and the model then answers with the wrong
     * section. Heading boundaries keep each fault self-contained.
     */
    private List<Document> chunkBySection(String text, Map<String, Object> metadata) {
        List<Document> sections = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String line : text.split("\\R", -1)) {
            boolean heading = line.startsWith("## ") || line.startsWith("### ");
            if (heading && !current.toString().isBlank()) {
                sections.add(new Document(current.toString().trim(), new HashMap<>(metadata)));
                current.setLength(0);
            }
            current.append(line).append('\n');
        }
        if (!current.toString().isBlank()) {
            sections.add(new Document(current.toString().trim(), new HashMap<>(metadata)));
        }
        if (sections.isEmpty()) {
            sections.add(new Document(text, new HashMap<>(metadata)));
        }
        return splitter.apply(sections);
    }

    private void ingestBundledManuals() {
        Resource[] resources = bundledManuals();
        for (Resource resource : resources) {
            String filename = resource.getFilename() == null ? "manual.md" : resource.getFilename();
            String title = stripExtension(filename);
            try {
                String text = resource.getContentAsString(StandardCharsets.UTF_8);
                Map<String, Object> metadata = new HashMap<>();
                metadata.put("source", title);
                metadata.put("file", filename);
                metadata.put("page", 1);

                List<Document> chunks = chunkBySection(text, metadata);
                vectorStore.add(chunks);
                recordSeedMetadata(filename, title, chunks.size());
            } catch (IOException ex) {
                throw new IllegalStateException("Could not read bundled manual " + filename, ex);
            }
        }
    }

    private void recordSeedMetadata() {
        for (Resource resource : bundledManuals()) {
            String filename = resource.getFilename() == null ? "manual.md" : resource.getFilename();
            int chunkCount = Math.max(1, (int) Math.ceil(readSize(resource) / 1200.0));
            recordSeedMetadata(filename, stripExtension(filename), chunkCount);
        }
    }

    private int readSize(Resource resource) {
        try {
            return resource.getContentAsString(StandardCharsets.UTF_8).length();
        } catch (IOException ex) {
            return 0;
        }
    }

    private void recordSeedMetadata(String filename, String title, int chunkCount) {
        if (manualRepository.existsByFilename(filename)) {
            return;
        }
        ManualDocument manual = new ManualDocument();
        manual.setTitle(title);
        manual.setFilename(filename);
        manual.setChunkCount(chunkCount);
        manual.setUploadedBy("system");
        manualRepository.save(manual);
    }

    private Resource[] bundledManuals() {
        try {
            Resource[] resources = resourcePatternResolver.getResources(CLASS_PATH_MANUALS);
            List<Resource> sorted = new ArrayList<>(List.of(resources));
            sorted.sort(Comparator.comparing(resource -> resource.getFilename() == null ? "" : resource.getFilename()));
            return sorted.toArray(Resource[]::new);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not list bundled manuals", ex);
        }
    }

    private void saveStore() {
        try {
            Path storePath = Path.of(properties.getVectorStorePath()).toAbsolutePath();
            Path parent = storePath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            vectorStore.save(new File(storePath.toString()));
        } catch (IOException ex) {
            throw new IllegalStateException("Could not save the manual vector store", ex);
        }
    }

    private String sanitizeFilename(String originalFilename) {
        String name = originalFilename == null || originalFilename.isBlank()
                ? "manual.md"
                : Path.of(originalFilename).getFileName().toString();
        return name.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private String stripExtension(String filename) {
        int dot = filename.lastIndexOf('.');
        return (dot > 0 ? filename.substring(0, dot) : filename).trim();
    }
}
