package com.jobtrack.jobs.source;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.HexFormat;
import java.util.Locale;
import org.springframework.web.util.HtmlUtils;

public final class JobText {
    private JobText() { }

    public static String plainText(String value, int max) {
        if (value == null) return "";
        String text = HtmlUtils.htmlUnescape(value)
                .replaceAll("(?i)<br\\s*/?>|</p>|</li>|</div>", "\n")
                .replaceAll("<[^>]*>", " ")
                .replaceAll("[\\p{Cntrl}&&[^\\r\\n\\t]]", "")
                .replaceAll("[ \\t]+", " ")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
        return text.length() <= max ? text : text.substring(0, max);
    }

    public static String dedupeHash(String title, String company, String location) {
        String normalized = String.join("|", normalize(title), normalize(company), normalize(location));
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(normalized.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    private static String normalize(String value) {
        return Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFKC)
                .replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
    }
}
