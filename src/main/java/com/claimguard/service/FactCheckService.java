package com.claimguard.service;

import com.claimguard.dto.FactCheckResult;
import com.claimguard.dto.FactCheckRequest;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class FactCheckService {

    private final TweetFetcher fetcher;
    private final PerplexityClient perplexity;

    public FactCheckService(TweetFetcher fetcher, PerplexityClient perplexity) {
        this.fetcher = fetcher;
        this.perplexity = perplexity;
    }

    public Mono<FactCheckResult> handle(FactCheckRequest req) {
        return fetcher.fetchTweetText(req.url)
                .flatMap(text -> perplexity.factCheck(text, req));
    }
}
