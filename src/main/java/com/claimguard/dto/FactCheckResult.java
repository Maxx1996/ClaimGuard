package com.claimguard.dto;

import java.util.List;

public class FactCheckResult {
    public String verdict;                // "true" | "unverified" | "misleading"
    public List<String> bullets;          // 2–3 short reasons
    public String corrected_info;         // optional
    public List<Citation> citations;      // 2–4
    public List<String> comment_variants; // 2–3 short replies
    public String tweet_text;
}
