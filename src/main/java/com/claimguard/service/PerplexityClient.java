package com.claimguard.service;

import com.claimguard.dto.FactCheckResult;
import com.claimguard.dto.FactCheckRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class PerplexityClient {

    private final WebClient web;
    private final ObjectMapper om = new ObjectMapper();
    @Value("${PERPLEXITY_API_KEY}")
    private final String apiKey;

    public PerplexityClient(WebClient web, @Value("${PERPLEXITY_API_KEY:#{null}}") String apiKey) {
        this.web = web;
        this.apiKey = apiKey;
    }

    public Mono<FactCheckResult> factCheck(String tweetText, FactCheckRequest opts) {
        if (apiKey == null || apiKey.isBlank()) {
            return Mono.error(new IllegalStateException("PERPLEXITY_API_KEY env var not set"));
        }

        String prompt =
                "Fact-check the tweet below and return STRICT JSON only.\n\n" +
                        "TASKS:\n" +
                        "1) Label verdict as one of: \"true\" | \"unverified\" | \"misleading\".\n" +
                        "2) Give 2–3 short bullets explaining why.\n" +
                        "3) If misleading, provide the corrected information succinctly.\n" +
                        "4) Provide 2–4 citations with {title,url,source,date}.\n" +
                        "5) Create 2–3 comment_variants I can post as a reply on X; <= 250 chars each; include 1–2 citations as plain URLs.\n\n" +
                        "TWEET:\n" + tweetText + "\n\n" +
                        "JSON KEYS: verdict, bullets, corrected_info, citations, comment_variants";

        // Try chain: A -> B -> C
        return tryVariantA(prompt, opts)
                .onErrorResume(e -> tryVariantB(prompt, opts))
                .onErrorResume(e -> tryVariantC(prompt, opts))
                .map(res -> { res.tweet_text = tweetText; return res; });
    }

    // Variant A: sonar-pro + response_format json_object (OpenAI-compatible)
    private Mono<FactCheckResult> tryVariantA(String prompt, FactCheckRequest opts) {
        Map<String, Object> body = baseBody("sonar-pro", prompt, true);
        // Do NOT send recency/domains until we confirm A works for this account
        return call(body, "A");
    }

    // Variant B: sonar-pro + NO response_format (let model return text; we’ll parse)
    private Mono<FactCheckResult> tryVariantB(String prompt, FactCheckRequest opts) {
        Map<String, Object> body = baseBody("sonar-pro", prompt, false);
        return call(body, "B");
    }

    // Variant C: sonar + “messages” using content array structure (some tenants expect this)
    private Mono<FactCheckResult> tryVariantC(String prompt, FactCheckRequest opts) {
        Map<String, Object> body = new HashMap<>();
        body.put("model", "sonar");
        body.put("max_tokens", 700);
        body.put("temperature", 0.1);

        // content as array of parts
        Map<String, Object> part = Map.of("type", "text", "text", prompt);
        Map<String, Object> sys = Map.of("role","system","content",
                "You are a precise fact-checking analyst. Always ground answers in current web sources. " +
                        "If evidence is weak, answer 'unverified' and list what’s missing. Keep outputs concise.");
        Map<String, Object> user = Map.of("role","user","content", List.of(part));
        body.put("messages", List.of(sys, user));

        return call(body, "C");
    }

    private Map<String, Object> baseBody(String model, String prompt, boolean includeResponseFormat) {
        Map<String, Object> body = new HashMap<>();
        body.put("model", model);
        body.put("max_tokens", 700);
        body.put("temperature", 0.1);

        Map<String, Object> sys = Map.of("role","system","content",
                "You are a precise fact-checking analyst. Always ground answers in current web sources. " +
                        "If evidence is weak, answer 'unverified' and list what’s missing. Keep outputs concise.");
        Map<String, Object> user = Map.of("role","user","content", prompt);
        body.put("messages", List.of(sys, user));

        if (includeResponseFormat) {
            body.put("response_format", Map.of("type", "json_object"));
        }
        return body;
    }

    private Mono<FactCheckResult> call(Map<String, Object> body, String variantTag) {
        String bodyJson;
        try { bodyJson = om.writerWithDefaultPrettyPrinter().writeValueAsString(body); }
        catch (Exception e) { return Mono.error(e); }

        System.out.println("\n[Perplexity] Variant " + variantTag + " request body:\n" + bodyJson);

        return web.post()
                .uri("https://api.perplexity.ai/chat/completions")
                .header("Authorization", "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .retrieve()
                .bodyToMono(String.class)
                .doOnNext(raw -> System.out.println("[Perplexity] Variant " + variantTag + " raw response:\n" + raw))
                .onErrorResume(WebClientResponseException.class, ex -> {
                    String errBody = ex.getResponseBodyAsString();
                    System.err.println("[Perplexity] Variant " + variantTag + " ERROR " +
                            ex.getRawStatusCode() + ":\n" + errBody);
                    return Mono.error(new RuntimeException("Variant " + variantTag + " failed: " +
                            ex.getRawStatusCode() + " " + errBody));
                })
                .flatMap(raw -> {
                    try {
                        JsonNode root = om.readTree(raw);
                        String content = root.at("/choices/0/message/content").asText();
                        try {
                            return Mono.just(om.readValue(content, FactCheckResult.class));
                        } catch (Exception e) {
                            int i = content.indexOf('{'); int j = content.lastIndexOf('}');
                            if (i >= 0 && j > i) {
                                String maybeJson = content.substring(i, j + 1);
                                return Mono.just(om.readValue(maybeJson, FactCheckResult.class));
                            }
                            return Mono.error(new RuntimeException("Model did not return JSON content for variant " + variantTag + ": " + content));
                        }
                    } catch (Exception e) {
                        return Mono.error(e);
                    }
                });
    }
}