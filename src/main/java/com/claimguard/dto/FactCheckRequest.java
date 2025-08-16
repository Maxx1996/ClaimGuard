package com.claimguard.dto;

import jakarta.validation.constraints.NotBlank;
import java.util.List;

public class FactCheckRequest {
    @NotBlank
    public String url;
    public String recency = "month"; // day|week|month|year
    public List<String> allowDomains; // e.g., ["reuters.com","apnews.com"]
}
