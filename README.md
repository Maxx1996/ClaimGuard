# ClaimGuard

## Why this exists
False or misleading claims spread quickly on social media. **ClaimGuard** helps check if a tweet (X post) is trustworthy and generates short, source-backed comments that can be posted as replies.

## What it is
A **Spring Boot** microservice that:

1. Accepts a **Tweet/X URL**  
2. Automatically fetches the **tweet text** (without requiring X API keys)  
3. Calls **Perplexity API** to verify the claim against recent credible sources  
4. Returns a JSON response containing:
   - `verdict`: whether the claim looks true, unverified, or misleading  
   - `bullets`: concise reasons  
   - `corrected_info`: if misleading, the corrected fact  
   - `citations`: supporting links with metadata  
   - `comment_variants`: ready-to-use short comments (≤ 250 chars)  
   - `tweet_text`: the extracted tweet text  

---

## How it works

1. **Tweet extraction**
   - Tries `publish.twitter.com/oembed`  
   - If fails, falls back to `r.jina.ai` and `nitter.net`  

2. **Fact-check**
   - Sends the extracted tweet text to **Perplexity**  
   - Asks it to reply in a **strict JSON format** with verdict, reasoning, and sources  

3. **Response**
   - Service normalizes the JSON and returns a clean DTO  

---

## Project layout

```
src/
  main/java/com/claimguard/
    controller/        # REST endpoints
    service/           # TweetFetcher, PerplexityClient, FactCheckService
    dto/               # Request/Response DTOs
    util/              # HTML/JSON helpers
  resources/
    application.yml            # shared defaults
    application-test.yml       # test profile (safe for Git)
    application-live.yml       # live profile (DO NOT COMMIT, has secrets)
```

---

## Configuration & Profiles

Two profiles are supported:

- **`test`** → for local/dev testing  
- **`live`** → for production  

### Example: `application-test.yml` (safe to commit)
```yaml
spring:
  application:
    name: claimguard

PERPLEXITY_API_KEY: "pplx_dummy_key_for_testing"
```

### Example: `application-live.yml` (DO NOT COMMIT)
```yaml
spring:
  application:
    name: claimguard

PERPLEXITY_API_KEY: "pplx_live_key_here"
```

---

## .gitignore (recommended additions)

```
# secrets / env
application-live.yml
.env
.env.*
*.secret
*.secrets

# build/IDE noise
target/
*.log
.idea/
.vscode/
```

---

## Build & Run

### Run with Maven
**Test profile**
```bash
mvn spring-boot:run -Dspring-boot.run.profiles=test
```

**Live profile**
```bash
mvn spring-boot:run -Dspring-boot.run.profiles=live
```

### Run packaged jar
```bash
mvn package
java -jar target/claimguard-0.2.0.jar --spring.profiles.active=live
```

---

## API

### POST `/api/fact-check`
**Request**
```json
{
  "url": "https://x.com/user/status/1234567890"
}
```

**Response**
```json
{
  "verdict": "misleading",
  "bullets": [
    "Claim conflicts with the latest report."
  ],
  "corrected_info": "Correct figure is 4.2% (Nov 2024).",
  "citations": [
    {"title":"...","url":"https://reuters.com/...","source":"reuters.com","date":"2024-11-22"}
  ],
  "comment_variants": [
    "This is incorrect—official figure is 4.2%. Source: https://reuters.com/..."
  ],
  "tweet_text": "Extracted tweet text..."
}
```

**Health check**
```
GET /api/health → "ok"
```

---

## Notes
- **Posting back to X automatically is not included** (requires paid API access).  
- The service just analyzes the post and provides reply-ready comments.  
- Keep `application-live.yml` out of Git — only share the `test` profile.  
