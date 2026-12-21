package com.codeguard.service;

import com.codeguard.service.DiffParserService.ParsedDiffLine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DiffParserServiceTest {

    private DiffParserService diffParserService;

    @BeforeEach
    void setUp() {
        diffParserService = new DiffParserService();
    }

    @Test
    void extractsAddedLinesWithExactFilePathsAndNewLineNumbers() {
        String diff = """
                diff --git a/src/Main.java b/src/Main.java
                index 1111111..2222222 100644
                --- a/src/Main.java
                +++ b/src/Main.java
                @@ -10,5 +10,6 @@ public class Main {
                     void run() {
                -        String oldSecret = "removed";
                +        String apiKey = "AIzaSyTestKey1234567890";
                +        String query = "SELECT * FROM users WHERE id = " + userId;
                         return;
                     }
                @@ -30,2 +31,3 @@ public class Main {
                     void end() {
                +        System.out.println("done");
                     }
                """;

        List<ParsedDiffLine> lines = diffParserService.parseAddedLines(diff);

        assertThat(lines).containsExactly(
                new ParsedDiffLine("src/Main.java", 11, "        String apiKey = \"AIzaSyTestKey1234567890\";"),
                new ParsedDiffLine("src/Main.java", 12, "        String query = \"SELECT * FROM users WHERE id = \" + userId;"),
                new ParsedDiffLine("src/Main.java", 32, "        System.out.println(\"done\");")
        );
    }

    @Test
    void ignoresDeletedFilesAndDeletedLinesAcrossMultipleFiles() {
        String diff = """
                diff --git a/old/Removed.java b/old/Removed.java
                deleted file mode 100644
                --- a/old/Removed.java
                +++ /dev/null
                @@ -1,2 +0,0 @@
                -String password = "secret";
                -String key = "AIzaSyRemovedKey1234567890";
                diff --git a/src/NewFile.java b/src/NewFile.java
                new file mode 100644
                --- /dev/null
                +++ b/src/NewFile.java
                @@ -0,0 +1,2 @@
                +package com.example;
                +public class NewFile {}
                \\ No newline at end of file
                """;

        List<ParsedDiffLine> lines = diffParserService.parseAddedLines(diff);

        assertThat(lines).containsExactly(
                new ParsedDiffLine("src/NewFile.java", 1, "package com.example;"),
                new ParsedDiffLine("src/NewFile.java", 2, "public class NewFile {}")
        );
    }

    @Test
    void returnsEmptyListForBlankDiff() {
        assertThat(diffParserService.parseAddedLines(null)).isEmpty();
        assertThat(diffParserService.parseAddedLines("   ")).isEmpty();
    }
}
