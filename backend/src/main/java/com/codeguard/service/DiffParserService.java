package com.codeguard.service;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses unified git diffs into added/modified lines with exact file paths and new-file line numbers.
 */
@Service
public class DiffParserService {

    private static final Pattern HUNK_HEADER_PATTERN =
            Pattern.compile("^@@ -\\d+(?:,\\d+)? \\+(\\d+)(?:,\\d+)? @@.*$");

    /**
     * Extracts added lines from a unified git diff, ignoring deleted lines and context headers.
     */
    public List<ParsedDiffLine> parseAddedLines(String rawDiff) {
        if (!StringUtils.hasText(rawDiff)) {
            return List.of();
        }

        List<ParsedDiffLine> addedLines = new ArrayList<>();
        String currentFile = null;
        int currentNewLine = 0;
        boolean inHunk = false;

        String[] lines = rawDiff.split("\\r?\\n");
        for (String line : lines) {
            if (line.startsWith("diff --git ")) {
                currentFile = null;
                inHunk = false;
                continue;
            }
            if (line.equals("+++ /dev/null")) {
                currentFile = null;
                inHunk = false;
                continue;
            }
            if (line.startsWith("+++ b/")) {
                currentFile = line.substring("+++ b/".length()).trim();
                inHunk = false;
                continue;
            }
            if (!inHunk && line.startsWith("--- ")) {
                continue;
            }

            Matcher hunkMatcher = HUNK_HEADER_PATTERN.matcher(line);
            if (hunkMatcher.matches()) {
                currentNewLine = Integer.parseInt(hunkMatcher.group(1));
                inHunk = true;
                continue;
            }

            if (!inHunk || currentFile == null) {
                continue;
            }

            if (line.startsWith("+")) {
                addedLines.add(new ParsedDiffLine(currentFile, currentNewLine, line.substring(1)));
                currentNewLine++;
            } else if (line.startsWith(" ")) {
                currentNewLine++;
            }
            // Deleted lines ("-") and "\ No newline at end of file" do not advance currentNewLine.
        }

        return addedLines;
    }

    public record ParsedDiffLine(String filePath, int lineNumber, String content) {
    }
}
