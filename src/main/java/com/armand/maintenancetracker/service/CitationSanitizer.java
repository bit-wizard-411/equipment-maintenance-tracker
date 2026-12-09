package com.armand.maintenancetracker.service;

import org.springframework.ai.document.Document;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Removes manual citations that the model invented. The prompt asks the model to cite only
 * supplied excerpts, but small local models still emit plausible-looking SOP labels. Anything
 * that does not exactly match a retrieved source (and page, when cited) is stripped before the
 * answer reaches the user, so the citation chips and the text can never disagree.
 */
final class CitationSanitizer {

    private static final Pattern CITATION = Pattern.compile("\\[([^\\[\\],]{1,80})(?:,\\s*page\\s*(\\d+))?]");
    private static final Pattern BARE_LABEL = Pattern.compile("\\bSOP-[A-Z0-9-]+\\b");
    private static final Pattern DANGLING_REFERENCE = Pattern.compile(
            "(?i)\\b(according to|as outlined in|as described in|following|per|refer to|see)\\s*([.,;:])");
    private static final Pattern CONSULT_WITHOUT_SOURCE = Pattern.compile(
            "(?i)\\b(consult|refer to|see)\\s+(for|in)\\b");

    private CitationSanitizer() {
    }

    static String sanitize(String answer, List<Document> documents) {
        if (answer == null || answer.isBlank()) {
            return "";
        }

        Map<String, Set<Integer>> allowed = allowedSources(documents);
        String text = stripUnknownCitations(answer, allowed);
        text = replaceUnknownBareLabels(text, allowed);
        text = tidy(text);
        return text.trim();
    }

    private static Map<String, Set<Integer>> allowedSources(List<Document> documents) {
        Map<String, Set<Integer>> allowed = new HashMap<>();
        for (Document document : documents) {
            String source = String.valueOf(document.getMetadata().getOrDefault("source", ""));
            if (source.isBlank()) {
                continue;
            }
            Set<Integer> pages = allowed.computeIfAbsent(source.trim(), key -> new HashSet<>());
            Integer page = asInteger(document.getMetadata().get("page"));
            if (page != null) {
                pages.add(page);
            }
        }
        return allowed;
    }

    private static String stripUnknownCitations(String answer, Map<String, Set<Integer>> allowed) {
        Matcher matcher = CITATION.matcher(answer);
        StringBuilder builder = new StringBuilder();
        while (matcher.find()) {
            String source = matcher.group(1).trim();
            Integer page = matcher.group(2) == null ? null : Integer.valueOf(matcher.group(2));
            Set<Integer> pages = allowed.get(source);
            boolean known = pages != null && (page == null || pages.isEmpty() || pages.contains(page));
            matcher.appendReplacement(builder, known ? Matcher.quoteReplacement(matcher.group()) : "");
        }
        matcher.appendTail(builder);
        return builder.toString();
    }

    private static String replaceUnknownBareLabels(String answer, Map<String, Set<Integer>> allowed) {
        Matcher matcher = BARE_LABEL.matcher(answer);
        StringBuilder builder = new StringBuilder();
        while (matcher.find()) {
            boolean known = allowed.containsKey(matcher.group());
            matcher.appendReplacement(builder, known
                    ? Matcher.quoteReplacement(matcher.group())
                    : "the OEM documentation");
        }
        matcher.appendTail(builder);
        return builder.toString();
    }

    private static String tidy(String answer) {
        String text = answer;
        text = DANGLING_REFERENCE.matcher(text).replaceAll("$2");
        text = CONSULT_WITHOUT_SOURCE.matcher(text).replaceAll("$1 the OEM documentation $2");
        text = text.replaceAll("[ \\t]{2,}", " ");
        text = text.replaceAll("\\s+([.,;:!?])", "$1");
        text = text.replaceAll("\\(\\s*\\)", "");
        text = text.replaceAll("\\n{3,}", "\n\n");
        return text;
    }

    private static Integer asInteger(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text) {
            try {
                return Integer.parseInt(text);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }
}
