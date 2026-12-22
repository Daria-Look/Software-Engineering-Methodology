package ru.casebook.dims.report;

import org.springframework.web.util.HtmlUtils;
import ru.casebook.dims.api.ApiException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.List;

import static ru.casebook.dims.report.ReportController.*;

record ReportDocument(String title, List<Section> sections, List<String> openLabs, boolean includesHypotheses,
                      String fingerprint) {
    record Section(String heading, List<String> paragraphs) {}

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm 'UTC'").withZone(ZoneOffset.UTC);

    static String date(Instant at) {
        return DATE.format(at);
    }

    static ReportDocument create(String title, Options options, List<Section> sections, List<String> openLabs, boolean privateData) {
        long size = sections.stream().flatMap(s -> s.paragraphs().stream()).mapToLong(String::length).sum();
        if (size > 4_000_000) throw ApiException.invalid("Слишком большой объём материалов для одного отчёта");
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            update(digest, title);
            update(digest, options.format().name());
            update(digest, options.template().name());
            for (var section : sections) {
                update(digest, section.heading());
                section.paragraphs().forEach(p -> update(digest, p));
            }
            return new ReportDocument(title, sections, openLabs, privateData, HexFormat.of().formatHex(digest.digest()));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void update(MessageDigest digest, String value) {
        digest.update(value.getBytes(StandardCharsets.UTF_8));
        digest.update((byte) 0);
    }

    byte[] render(Format format, String number, String author, Instant now) {
        var stamp = "№ " + number + "   /   " + date(now) + "   /   Утвердил(а) " + author;
        var body = new StringBuilder();
        if (format == Format.TXT) {
            body.append(title).append('\n').append(stamp).append('\n');
            for (var s : sections) {
                body.append("\n").append(s.heading()).append('\n');
                s.paragraphs().forEach(p -> body.append(p).append("\n\n"));
            }
        } else {
            body.append("""
                    <!doctype html>
                    <html lang="ru"><head><meta charset="utf-8">
                    <meta name="viewport" content="width=device-width, initial-scale=1">
                    <meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'">
                    <title>""").append(escape(title)).append("""
                    </title><style>
                    body{max-width:48rem;margin:auto;padding:3rem 6%;font:16px/1.55 Georgia,serif;color:#182943}
                    header{padding-bottom:1.6rem;border-bottom:2px solid;color:#1b365e}
                    small{font:14px/1.5 Arial,sans-serif}h2{font-size:1.25rem;margin-top:1.6em;break-after:avoid}
                    p{white-space:pre-wrap;overflow-wrap:anywhere;orphans:3;widows:3}
                    @page{size:A4;margin:20mm}@media print{body{padding:0;font-size:11pt;color:#111}}
                    </style></head><body><header><small>CASEBOOK HOLMES</small><h1>""")
                    .append(escape(title)).append("</h1><small>").append(escape(stamp)).append("</small></header>");
            for (var s : sections) {
                body.append("<h2>").append(escape(s.heading())).append("</h2>");
                s.paragraphs().forEach(p -> body.append("<p>").append(escape(p)).append("</p>"));
            }
            body.append("</body></html>");
        }
        return body.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String escape(String text) {
        return HtmlUtils.htmlEscape(text, StandardCharsets.UTF_8.name());
    }
}
