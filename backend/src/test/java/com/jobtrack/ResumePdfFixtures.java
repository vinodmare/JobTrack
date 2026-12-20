package com.jobtrack;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

/** Test-only PDFs are generated in memory; no real person's resume is stored in source control. */
public final class ResumePdfFixtures {

    private ResumePdfFixtures() { }

    public static byte[] validPdf() {
        return textPdf("Alex Developer", "alex@example.invalid", "Phone: +1 555 123 4567",
                "Address: 10 Example Road", "Software Engineer", "4+ years of experience",
                "Skills:", "Java, Spring Boot, SQL, Docker", "Experience:", "Built reliable services",
                "Education:", "Bachelor of Computer Science");
    }

    public static byte[] textPdf(String... lines) {
        return createPdf(1, false, lines);
    }

    public static byte[] encryptedPdf() {
        return createPdf(1, true, "Private resume", "Java");
    }

    public static byte[] manyPagePdf() {
        return createPdf(11, false, "Too many pages");
    }

    private static byte[] createPdf(int pageCount, boolean encrypted, String... lines) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            for (int pageIndex = 0; pageIndex < pageCount; pageIndex++) {
                PDPage page = new PDPage();
                document.addPage(page);
                if (pageIndex == 0 && lines.length > 0) {
                    try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                        content.beginText();
                        content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                        content.newLineAtOffset(40, 750);
                        for (String line : lines) {
                            content.showText(line);
                            content.newLineAtOffset(0, -18);
                        }
                        content.endText();
                    }
                }
            }
            if (encrypted) {
                StandardProtectionPolicy policy = new StandardProtectionPolicy("owner-pass", "user-pass", new AccessPermission());
                policy.setEncryptionKeyLength(128);
                document.protect(policy);
            }
            document.save(output);
            return output.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Could not create PDF test fixture", ex);
        }
    }
}
