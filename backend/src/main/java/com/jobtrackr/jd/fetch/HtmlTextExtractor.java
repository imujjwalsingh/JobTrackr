package com.jobtrackr.jd.fetch;

import java.util.Arrays;
import java.util.stream.Collectors;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/** Turns a job page's HTML into plain text, keeping line structure (headings, list items) for extraction. */
public final class HtmlTextExtractor {

    private static final String BLOCKS = "p, div, section, article, h1, h2, h3, h4, h5, h6, tr, ul, ol, dd, dt";

    private HtmlTextExtractor() {
    }

    public static String toText(String html) {
        Document doc = Jsoup.parse(html);
        doc.select("script, style, noscript, nav, footer, header, svg, form, iframe, button").remove();
        Element body = doc.body();
        body.select("br").after("\n");
        body.select("li").before("\n- ");
        body.select(BLOCKS).before("\n").after("\n");
        String text = body.wholeText();
        return Arrays.stream(text.split("\\R"))
                .map(line -> line.replace(' ', ' ').replaceAll("[ \\t]+", " ").strip())
                .filter(line -> !line.isEmpty() && !line.equals("-"))
                .collect(Collectors.joining("\n"));
    }
}
