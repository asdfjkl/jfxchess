/* JFXChess - A Chess Graphical User Interface
 * Copyright (C) 2020-2026 Dominik Klein
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU General Public License
 * as published by the Free Software Foundation; either version 2
 * of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, write to the Free Software
 * Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301, USA.
 */

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Synchronizes or validates all packaging/build version strings from AppVersion.java.
// Run from repo root:
//   java build/SyncVersion.java          (update all derived files)
//   java build/SyncVersion.java --check  (verify zero drift; non-zero exit on mismatch)
public final class SyncVersion {

    private static final String POM_FILE = "pom.xml";
    private static final String APP_VERSION_REL_PATH =
            "src/main/java/org/asdfjkl/jfxchess/lib/AppVersion.java";

    private static final String FLAG_CHECK = "--check";
    private static final String FLAG_HELP = "--help";
    private static final String FLAG_HELP_SHORT = "-h";

    private static final int EXIT_ERROR = 1;

    private static final int MIN_PART = 0;
    private static final int MAX_MINOR_PATCH = 99;
    private static final int MAX_MSIX_PART = 65535;
    private static final int VERSION_CAPTURE_GROUP = 2;

    // Shared pattern for jpackage --app-version flags in shell and batch scripts.
    private static final String JPACKAGE_VERSION_REGEX =
            "(--app-version\\s+)([0-9]+\\.[0-9]+\\.[0-9]+)";

    private enum Mode {
        SYNC,
        CHECK
    }

    private enum VersionFormat {
        THREE_PART,
        FOUR_PART
    }

    private enum Presence {
        REQUIRED,
        OPTIONAL
    }

    private enum TargetResult {
        MATCHED,
        UPDATED,
        DRIFTED,
        SKIPPED
    }

    private record VersionParts(int major, int minor, int patch) {

        private String threePart() {
            return major + "." + minor + "." + patch;
        }

        private String fourPart() {
            return threePart() + ".0";
        }
    }

    private record SyncTarget(
            String relativePath,
            Pattern pattern,
            VersionFormat format,
            Presence presence) {}

    private SyncVersion() {}

    public static void main(String[] args) {
        if (args.length == 1 && (FLAG_HELP.equals(args[0]) || FLAG_HELP_SHORT.equals(args[0]))) {
            printUsage();
            return;
        }

        Mode mode = parseMode(args);
        if (mode == null) {
            printUsage();
            System.exit(EXIT_ERROR);
        }

        try {
            Path repoRoot = findRepoRoot();
            VersionParts version = readAppVersion(repoRoot);
            int driftCount = 0;
            int updatedCount = 0;

            for (SyncTarget target : buildTargets()) {
                TargetResult result = processTarget(repoRoot, target, version, mode);
                if (result == TargetResult.DRIFTED) {
                    driftCount++;
                } else if (result == TargetResult.UPDATED) {
                    updatedCount++;
                }
            }

            if (mode == Mode.CHECK && driftCount > 0) {
                System.err.println("Version drift detected in " + driftCount
                        + " file(s). Run: java build/SyncVersion.java");
                System.exit(EXIT_ERROR);
            }

            if (mode == Mode.CHECK) {
                System.out.println("All version targets match AppVersion ("
                        + version.threePart() + ").");
                return;
            }

            System.out.println("Sync complete for version " + version.threePart()
                    + " (" + updatedCount + " file(s) updated).");
        } catch (IOException | IllegalStateException e) {
            System.err.println("Error: " + e.getMessage());
            System.exit(EXIT_ERROR);
        }
    }

    private static Mode parseMode(String[] args) {
        if (args.length == 0) {
            return Mode.SYNC;
        }

        if (args.length == 1 && FLAG_CHECK.equals(args[0])) {
            return Mode.CHECK;
        }

        System.err.println("Unknown arguments.");
        return null;
    }

    private static void printUsage() {
        System.out.println("Usage:");
        System.out.println("  java build/SyncVersion.java          Sync versions from AppVersion.java");
        System.out.println("  java build/SyncVersion.java --check  Verify all targets match AppVersion.java");
    }

    // Locate repository root when run either from repo root or from build/.
    private static Path findRepoRoot() {
        Path current = Path.of("").toAbsolutePath().normalize();
        if (isRepoRoot(current)) {
            return current;
        }

        Path parent = current.getParent();
        if (parent != null && isRepoRoot(parent)) {
            return parent;
        }

        throw new IllegalStateException("Could not locate repository root containing "
                + POM_FILE + " and " + APP_VERSION_REL_PATH);
    }

    private static boolean isRepoRoot(Path candidate) {
        return Files.isRegularFile(candidate.resolve(POM_FILE))
                && Files.isRegularFile(candidate.resolve(APP_VERSION_REL_PATH));
    }

    // Parse MAJOR, MINOR, and PATCH directly from AppVersion.java source.
    private static VersionParts readAppVersion(Path repoRoot) throws IOException {
        Path sourcePath = repoRoot.resolve(APP_VERSION_REL_PATH);
        String source = Files.readString(sourcePath, StandardCharsets.UTF_8);

        int major = parseConst(source, "MAJOR");
        int minor = parseConst(source, "MINOR");
        int patch = parseConst(source, "PATCH");

        validateRange("MAJOR", major, MAX_MSIX_PART);
        validateRange("MINOR", minor, MAX_MINOR_PATCH);
        validateRange("PATCH", patch, MAX_MINOR_PATCH);

        return new VersionParts(major, minor, patch);
    }

    private static int parseConst(String source, String fieldName) {
        Pattern pattern = Pattern.compile(
                "(?m)^\\s*public\\s+static\\s+final\\s+int\\s+" + fieldName + "\\s*=\\s*(\\d+)\\s*;");
        Matcher matcher = pattern.matcher(source);
        if (!matcher.find()) {
            throw new IllegalStateException("Could not find int constant " + fieldName
                    + " in " + APP_VERSION_REL_PATH);
        }

        return Integer.parseInt(matcher.group(1));
    }

    private static void validateRange(String fieldName, int value, int maxAllowed) {
        if (value < MIN_PART || value > maxAllowed) {
            throw new IllegalStateException(fieldName + " out of range ["
                    + MIN_PART + ".." + maxAllowed + "]: " + value);
        }
    }

    // Every derived file synchronized from AppVersion.java.
    // Pattern group 2 must capture only the version token to preserve formatting and line endings.
    private static List<SyncTarget> buildTargets() {
        return List.of(
                new SyncTarget(
                        "pom.xml",
                        Pattern.compile("(<artifactId>jfxchess</artifactId>\\s*<version>)([^<]+)(</version>)"),
                        VersionFormat.THREE_PART,
                        Presence.REQUIRED),
                new SyncTarget(
                        "build/winSetup.iss",
                        Pattern.compile("(?m)^(#define\\s+MyAppVersion\\s+\")([^\"]+)(\")"),
                        VersionFormat.THREE_PART,
                        Presence.REQUIRED),
                new SyncTarget(
                        "build/build_deb.sh",
                        Pattern.compile(JPACKAGE_VERSION_REGEX),
                        VersionFormat.THREE_PART,
                        Presence.REQUIRED),
                new SyncTarget(
                        "build/build_win.bat",
                        Pattern.compile(JPACKAGE_VERSION_REGEX),
                        VersionFormat.THREE_PART,
                        Presence.REQUIRED),
                new SyncTarget(
                        "build/build_msix.bat",
                        Pattern.compile(JPACKAGE_VERSION_REGEX),
                        VersionFormat.THREE_PART,
                        Presence.REQUIRED),
                new SyncTarget(
                        "build/build_msix/AppxManifest.xml",
                        Pattern.compile("(<Identity\\b[^>]*\\bVersion=\")([^\"]+)(\")"),
                        VersionFormat.FOUR_PART,
                        Presence.OPTIONAL),
                new SyncTarget(
                        "build/build_msix/create_msix.bat",
                        Pattern.compile("(JFXChess_)([0-9]+\\.[0-9]+\\.[0-9]+\\.[0-9]+)(_x64\\.msix)"),
                        VersionFormat.FOUR_PART,
                        Presence.OPTIONAL),
                new SyncTarget(
                        "build/build_snap/snapcraft.yaml",
                        Pattern.compile("(?m)^(version:\\s*\")([^\"]+)(\")"),
                        VersionFormat.THREE_PART,
                        Presence.REQUIRED),
                new SyncTarget(
                        "README.md",
                        Pattern.compile("(?m)^(Current Version:\\s*)([0-9]+\\.[0-9]+\\.[0-9]+)"),
                        VersionFormat.THREE_PART,
                        Presence.REQUIRED)
        );
    }

    private static TargetResult processTarget(
            Path repoRoot,
            SyncTarget target,
            VersionParts version,
            Mode mode) throws IOException {

        Path filePath = repoRoot.resolve(target.relativePath());
        if (!Files.isRegularFile(filePath)) {
            if (target.presence() == Presence.OPTIONAL) {
                return TargetResult.SKIPPED;
            }

            throw new IllegalStateException("Missing version target file: " + target.relativePath());
        }

        String content = Files.readString(filePath, StandardCharsets.UTF_8);
        Matcher matcher = target.pattern().matcher(content);
        if (!matcher.find()) {
            throw new IllegalStateException("Version pattern not found in " + target.relativePath());
        }

        int start = matcher.start(VERSION_CAPTURE_GROUP);
        int end = matcher.end(VERSION_CAPTURE_GROUP);
        String current = matcher.group(VERSION_CAPTURE_GROUP);

        // Fail fast if pattern matches more than once to prevent silent partial updates.
        if (matcher.find()) {
            throw new IllegalStateException("Ambiguous version pattern in " + target.relativePath());
        }

        String expected = formatVersion(version, target.format());
        if (current.equals(expected)) {
            return TargetResult.MATCHED;
        }

        if (mode == Mode.CHECK) {
            System.err.println("DRIFT: " + target.relativePath()
                    + " (found " + current + ", expected " + expected + ")");
            return TargetResult.DRIFTED;
        }

        String updated = content.substring(0, start) + expected + content.substring(end);
        Files.writeString(filePath, updated, StandardCharsets.UTF_8);
        System.out.println("UPDATED: " + target.relativePath()
                + " (" + current + " -> " + expected + ")");
        return TargetResult.UPDATED;
    }

    private static String formatVersion(VersionParts version, VersionFormat format) {
        if (format == VersionFormat.FOUR_PART) {
            return version.fourPart();
        }

        return version.threePart();
    }
}
