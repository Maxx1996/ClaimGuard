package com.claimguard.util;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

public class HtmlUtils {
    public static String stripHtmlToText(String html) {
        if (html == null || html.isBlank()) return "";
        Document doc = Jsoup.parse(html);
        String txt = doc.text();
        return txt == null ? "" : txt.trim();
    }
}
