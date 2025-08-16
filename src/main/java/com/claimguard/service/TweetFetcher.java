package com.claimguard.service;

import com.claimguard.util.HtmlUtils;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class TweetFetcher {

    private final WebClient web;
    public TweetFetcher(WebClient web) { this.web = web; }

    private static final Pattern ID_RX = Pattern.compile("/status/(\\d+)");

    public Mono<String> fetchTweetText(String url) {
        String tweetId = parseId(url);
        Mono<String> oembed = fetchOEmbed(url);
        Mono<String> jinaX = tweetId == null ? Mono.empty() : fetchViaReader("https://r.jina.ai/http://x.com/i/web/status/" + tweetId);
        Mono<String> jinaNitter = tweetId == null ? Mono.empty() : fetchViaReader("https://r.jina.ai/http://nitter.net/i/status/" + tweetId);

        return oembed
                .filter(t -> !t.isBlank())
                .switchIfEmpty(jinaX.filter(t -> !t.isBlank()))
                .switchIfEmpty(jinaNitter.filter(t -> !t.isBlank()))
                .switchIfEmpty(Mono.error(new IllegalStateException("Unable to fetch tweet text from URL (oEmbed + fallbacks failed).")));
    }

    private String parseId(String url) {
        Matcher m = ID_RX.matcher(url);
        return m.find() ? m.group(1) : null;
    }

    private Mono<String> fetchOEmbed(String url) {
        String endpoint = "https://publish.twitter.com/oembed?url=" + URLEncoder.encode(url, StandardCharsets.UTF_8);
        return web.get()
                .uri(endpoint)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .bodyToMono(String.class)
                .map(json -> {
                    String key = "\"html\":\"";
                    int i = json.indexOf(key);
                    if (i < 0) return "";
                    int j = json.indexOf("\"", i + key.length());
                    String html = json.substring(i + key.length(), j).replace("\\n", "\n").replace("\\/", "/").replace("\\\"", "\"");
                    return HtmlUtils.stripHtmlToText(html);
                })
                .onErrorResume(e -> Mono.empty());
    }

    private Mono<String> fetchViaReader(String url) {
        return web.get()
                .uri(url)
                .accept(MediaType.TEXT_PLAIN)
                .retrieve()
                .bodyToMono(String.class)
                .map(body -> {
                    String text = body;
                    if (text == null) return "";
                    text = text.replaceAll("\\s+", " ").trim();
                    if (text.length() > 800) text = text.substring(0, 800);
                    return text;
                })
                .onErrorResume(e -> Mono.empty());
    }
}
