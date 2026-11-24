package com.jobtrackr.resume.latex;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LatexTextTest {

    @Test
    void stripsFormattingButKeepsText() {
        assertThat(LatexText.toPlain("Built \\textbf{REST APIs} in \\emph{Java} \\vspace{-2pt}"))
                .isEqualTo("Built REST APIs in Java");
    }

    @Test
    void unescapesSpecialCharactersAndDashes() {
        assertThat(LatexText.toPlain("raised coverage from 45\\% to 80\\% \\& cut costs -- fast"))
                .isEqualTo("raised coverage from 45% to 80% & cut costs \u2013 fast");
    }

    @Test
    void keepsLinkTextNotUrl() {
        assertThat(LatexText.toPlain("\\href{https://github.com/x}{github.com/x} $|$ me"))
                .isEqualTo("github.com/x | me");
    }

    @Test
    void ignoresComments() {
        assertThat(LatexText.toPlain("Visible text % hidden comment\nnext line")).isEqualTo("Visible text next line");
    }

    @Test
    void skillLineWithCategory() {
        assertThat(LatexText.toPlain("\\textbf{Languages}{: Java, SQL}")).isEqualTo("Languages: Java, SQL");
    }

    @Test
    void escapeProducesSafeLatex() {
        assertThat(LatexText.escape("Cut p99 by 30% & saved $5k on C# #1_job {x}"))
                .isEqualTo("Cut p99 by 30\\% \\& saved \\$5k on C\\# \\#1\\_job \\{x\\}");
    }

    @Test
    void escapeRoundTripsThroughToPlain() {
        String original = "Reduced latency by 40% & cost by $2k (team_lead)";
        assertThat(LatexText.toPlain(LatexText.escape(original))).isEqualTo(original);
    }
}
