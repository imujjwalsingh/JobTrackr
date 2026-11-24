package com.jobtrackr.resume.latex;

import com.jobtrackr.resume.domain.ChunkKind;
import com.jobtrackr.resume.domain.ResumeSection;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Splits a LaTeX resume into chunks (bullets, skills lines, entry headings, summary text).
 *
 * <p>Handles the two common styles: plain {@code itemize/\item} lists and the macro style of popular
 * one-page templates ({@code \resumeItem{...}}, {@code \resumeSubheading{..}{..}{..}{..}}). Only the body
 * after {@code \begin{document}} is parsed, so macro definitions in the preamble are ignored.
 * It is deliberately not a TeX engine: unusual custom macros simply produce fewer chunks, never wrong spans.
 */
@Component
public class LatexResumeParser {

    private static final Pattern SECTION = Pattern.compile("\\\\(?:section|cvsection|resumeSection)\\*?\\s*\\{");
    private static final Pattern RESUME_ITEM = Pattern.compile("\\\\resume(?:Sub)?Item(?![A-Za-z])");
    private static final Pattern HEADING = Pattern.compile("\\\\resume[A-Za-z]*[Hh]eading(?![A-Za-z])");
    private static final Pattern ITEM = Pattern.compile("\\\\item(?![A-Za-z])");
    private static final Pattern ITEM_END = Pattern.compile(
            "\\\\item(?![A-Za-z])|\\\\end\\s*\\{|\\\\begin\\s*\\{|\\\\resume[A-Za-z]*(?:ListEnd|ListStart|Item|[Hh]eading)(?![A-Za-z])"
                    + "|\\\\(?:section|cvsection|resumeSection)\\*?\\s*\\{");
    private static final Pattern LINE_BREAK = Pattern.compile("\\\\\\\\");
    private static final Pattern DOC_BEGIN = Pattern.compile("\\\\begin\\s*\\{document\\}");
    private static final Pattern DOC_END = Pattern.compile("\\\\end\\s*\\{document\\}");

    public List<ParsedChunk> parse(String source) {
        String masked = LatexSource.maskComments(source);
        int bodyStart = find(DOC_BEGIN, masked, 0, true);
        int bodyEnd = find(DOC_END, masked, bodyStart, false);
        if (bodyEnd < 0) {
            bodyEnd = masked.length();
        }

        TreeMap<Integer, Section> sections = findSections(masked, bodyStart, bodyEnd);
        List<ParsedChunk> chunks = new ArrayList<>();
        List<int[]> consumed = new ArrayList<>();

        parseResumeItems(source, masked, bodyStart, bodyEnd, sections, chunks, consumed);
        parseHeadings(source, masked, bodyStart, bodyEnd, sections, chunks, consumed);
        parsePlainItems(source, masked, bodyStart, bodyEnd, sections, chunks, consumed);
        parseSummaries(source, masked, sections, bodyEnd, chunks);

        chunks.removeIf(c -> c.text().length() < 3);
        chunks.sort(Comparator.comparingInt(ParsedChunk::start));
        return chunks;
    }

    private void parseResumeItems(String source, String masked, int from, int to, TreeMap<Integer, Section> sections,
            List<ParsedChunk> chunks, List<int[]> consumed) {
        Matcher m = RESUME_ITEM.matcher(masked).region(from, to);
        while (m.find()) {
            List<int[]> args = braceArguments(masked, m.end(), to, 2);
            if (args.isEmpty()) {
                continue;
            }
            int[] content = args.getLast(); // 2-arg form \resumeItem{Title}{Description}: the description is the bullet
            ResumeSection section = sectionAt(sections, m.start());
            ChunkKind kind = section == ResumeSection.SKILLS ? ChunkKind.SKILLS : ChunkKind.BULLET;
            addTrimmed(source, content[0], content[1], section, kind, chunks);
            consumed.add(new int[] {m.start(), args.getLast()[1] + 1});
        }
    }

    private void parseHeadings(String source, String masked, int from, int to, TreeMap<Integer, Section> sections,
            List<ParsedChunk> chunks, List<int[]> consumed) {
        Matcher m = HEADING.matcher(masked).region(from, to);
        while (m.find()) {
            List<int[]> args = braceArguments(masked, m.end(), to, 4);
            if (args.isEmpty()) {
                continue;
            }
            List<String> parts = new ArrayList<>();
            for (int[] arg : args) {
                String plain = LatexText.toPlain(source.substring(arg[0], arg[1]));
                if (!plain.isBlank()) {
                    parts.add(plain);
                }
            }
            int end = args.getLast()[1] + 1;
            chunks.add(new ParsedChunk(sectionAt(sections, m.start()), ChunkKind.ENTRY, String.join(" | ", parts),
                    m.start(), end));
            consumed.add(new int[] {m.start(), end});
        }
    }

    private void parsePlainItems(String source, String masked, int from, int to, TreeMap<Integer, Section> sections,
            List<ParsedChunk> chunks, List<int[]> consumed) {
        Matcher m = ITEM.matcher(masked).region(from, to);
        while (m.find()) {
            if (insideAny(consumed, m.start())) {
                continue;
            }
            int contentStart = skipOptionalArgument(masked, m.end(), to);
            Matcher end = ITEM_END.matcher(masked).region(contentStart, to);
            int contentEnd = end.find() ? end.start() : to;
            ResumeSection section = sectionAt(sections, m.start());
            if (section == ResumeSection.SKILLS) {
                splitSkillLines(source, masked, contentStart, contentEnd, chunks);
            } else {
                addTrimmed(source, contentStart, contentEnd, section, ChunkKind.BULLET, chunks);
            }
        }
    }

    /** Skills blocks are often one \item holding several "Category: a, b, c \\" lines. */
    private void splitSkillLines(String source, String masked, int from, int to, List<ParsedChunk> chunks) {
        Matcher br = LINE_BREAK.matcher(masked).region(from, to);
        int lineStart = from;
        while (br.find()) {
            addTrimmed(source, lineStart, br.start(), ResumeSection.SKILLS, ChunkKind.SKILLS, chunks);
            lineStart = br.end();
        }
        addTrimmed(source, lineStart, to, ResumeSection.SKILLS, ChunkKind.SKILLS, chunks);
    }

    /** A summary section usually has no list, just a paragraph. */
    private void parseSummaries(String source, String masked, TreeMap<Integer, Section> sections, int bodyEnd,
            List<ParsedChunk> chunks) {
        for (var entry : sections.entrySet()) {
            Section section = entry.getValue();
            if (section.type() != ResumeSection.SUMMARY) {
                continue;
            }
            Integer next = sections.higherKey(entry.getKey());
            int end = next == null ? bodyEnd : next;
            boolean alreadyChunked = chunks.stream().anyMatch(c -> c.start() >= section.contentStart() && c.start() < end);
            if (!alreadyChunked) {
                addTrimmed(source, section.contentStart(), end, ResumeSection.SUMMARY, ChunkKind.TEXT, chunks);
            }
        }
    }

    private static void addTrimmed(String source, int start, int end, ResumeSection section, ChunkKind kind,
            List<ParsedChunk> chunks) {
        while (start < end && Character.isWhitespace(source.charAt(start))) {
            start++;
        }
        while (end > start && Character.isWhitespace(source.charAt(end - 1))) {
            end--;
        }
        if (start >= end) {
            return;
        }
        String text = LatexText.toPlain(source.substring(start, end));
        if (!text.isBlank()) {
            chunks.add(new ParsedChunk(section, kind, text.length() > 2000 ? text.substring(0, 2000) : text, start, end));
        }
    }

    private static TreeMap<Integer, Section> findSections(String masked, int from, int to) {
        TreeMap<Integer, Section> sections = new TreeMap<>();
        Matcher m = SECTION.matcher(masked).region(from, to);
        while (m.find()) {
            int open = m.end() - 1;
            int close = LatexSource.matchingBrace(masked, open);
            if (close < 0) {
                continue;
            }
            String heading = LatexText.toPlain(masked.substring(open + 1, close));
            sections.put(m.start(), new Section(ResumeSection.fromHeading(heading), close + 1));
        }
        return sections;
    }

    private static ResumeSection sectionAt(TreeMap<Integer, Section> sections, int offset) {
        var entry = sections.floorEntry(offset);
        return entry == null ? ResumeSection.OTHER : entry.getValue().type();
    }

    /** Up to {@code max} consecutive {...} groups starting at {@code pos}, as [innerStart, innerEnd] pairs. */
    private static List<int[]> braceArguments(String s, int pos, int to, int max) {
        List<int[]> args = new ArrayList<>();
        int p = pos;
        while (args.size() < max) {
            while (p < to && Character.isWhitespace(s.charAt(p))) {
                p++;
            }
            if (p >= to || s.charAt(p) != '{') {
                break;
            }
            int close = LatexSource.matchingBrace(s, p);
            if (close < 0 || close >= to) {
                break;
            }
            args.add(new int[] {p + 1, close});
            p = close + 1;
        }
        return args;
    }

    private static int skipOptionalArgument(String s, int pos, int to) {
        if (pos < to && s.charAt(pos) == '[') {
            int close = s.indexOf(']', pos);
            if (close > 0 && close < to) {
                return close + 1;
            }
        }
        return pos;
    }

    private static boolean insideAny(List<int[]> ranges, int offset) {
        return ranges.stream().anyMatch(r -> offset >= r[0] && offset < r[1]);
    }

    private static int find(Pattern pattern, String s, int from, boolean returnEnd) {
        Matcher m = pattern.matcher(s);
        if (m.find(from)) {
            return returnEnd ? m.end() : m.start();
        }
        return returnEnd ? 0 : -1;
    }

    private record Section(ResumeSection type, int contentStart) {
    }
}
