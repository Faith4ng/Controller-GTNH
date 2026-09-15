package com.controllergtnh.client.menu;

import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.Test;

/** Keeps the layout's mapped flags aligned with the button bits read by production source. */
public class PhysicalButtonMappingTest {

    private static final Charset UTF_8 = Charset.forName("UTF-8");
    private static final int PHYSICAL_BUTTON_ENTRY_COUNT = 30;
    private static final Pattern ENUM_ENTRY = Pattern
        .compile("([A-Z][A-Z0-9_]*)\\(TritonIds\\.(BTN_[A-Z0-9_]+),\\s*(true|false),\\s*(true|false),");
    private static final Pattern ENUM_BUTTON_REFERENCE = Pattern.compile("\\bTritonIds\\.(BTN_[A-Z0-9_]+)\\b");
    private static final Pattern BUTTON_REFERENCE = Pattern
        .compile("\\b(?:TritonProtocol|TritonIds)\\.(BTN_[A-Z0-9_]+)\\b");

    @Test
    public void mappedFlagsMatchProductionButtonReads() throws Exception {
        Path sourceRoot = Paths.get("src/main/java");
        Path physicalButtonSource = sourceRoot.resolve("com/controllergtnh/client/menu/PhysicalButton.java");
        Registration registration = readRegistration(physicalButtonSource);
        Map<String, List<String>> reads = collectReads(sourceRoot);
        List<String> errors = new ArrayList<String>();

        for (Map.Entry<String, String> entry : registration.enumByBit.entrySet()) {
            String bit = entry.getKey();
            String enumName = entry.getValue();
            boolean mapped = registration.mappedBits.contains(bit);
            boolean read = reads.containsKey(bit);
            if (mapped && !read) {
                errors.add(bit + " is mapped=true in PhysicalButton." + enumName + " but has no production BTN_* read");
            }
        }

        for (Map.Entry<String, List<String>> entry : reads.entrySet()) {
            String bit = entry.getKey();
            if (!registration.mappedBits.contains(bit)) {
                String enumName = registration.enumByBit.get(bit);
                String registered = enumName == null ? "no PhysicalButton entry"
                    : "PhysicalButton." + enumName + " is mapped=false";
                errors.add(bit + " is read at " + entry.getValue() + " but " + registered);
            }
        }

        assertTrue(join(errors), errors.isEmpty());
    }

    private static Registration readRegistration(Path source) throws IOException {
        String text = new String(Files.readAllBytes(source), UTF_8);
        Matcher matcher = ENUM_ENTRY.matcher(text);
        Matcher bitReferenceMatcher = ENUM_BUTTON_REFERENCE.matcher(text);
        Map<String, String> enumByBit = new HashMap<String, String>();
        Set<String> enumBits = new HashSet<String>();
        Set<String> mappedBits = new HashSet<String>();
        int parsedEntries = 0;
        while (bitReferenceMatcher.find()) {
            enumBits.add(bitReferenceMatcher.group(1));
        }
        while (matcher.find()) {
            parsedEntries++;
            String enumName = matcher.group(1);
            String bit = matcher.group(2);
            enumByBit.put(bit, enumName);
            if (Boolean.parseBoolean(matcher.group(4))) {
                mappedBits.add(bit);
            }
        }
        String countMessage = "PhysicalButton registration parse count does not match enum BTN_ reference count: parsed "
            + parsedEntries
            + ", enum references "
            + enumBits.size()
            + ", expected "
            + PHYSICAL_BUTTON_ENTRY_COUNT;
        assertTrue(
            countMessage,
            parsedEntries == PHYSICAL_BUTTON_ENTRY_COUNT && enumBits.size() == PHYSICAL_BUTTON_ENTRY_COUNT
                && parsedEntries == enumBits.size());
        assertTrue(
            "PhysicalButton registration contains duplicate parsed BTN_ entries",
            enumByBit.size() == parsedEntries);
        return new Registration(enumByBit, mappedBits);
    }

    private static Map<String, List<String>> collectReads(Path sourceRoot) throws IOException {
        List<Path> javaFiles = new ArrayList<Path>();
        collectJavaFiles(sourceRoot, javaFiles);
        Collections.sort(javaFiles);
        Map<String, List<String>> reads = new HashMap<String, List<String>>();
        for (Path source : javaFiles) {
            if (isDefinitionOrRegistration(source)) {
                continue;
            }
            List<String> lines = Files.readAllLines(source, UTF_8);
            for (int lineIndex = 0; lineIndex < lines.size(); lineIndex++) {
                Matcher matcher = BUTTON_REFERENCE.matcher(lines.get(lineIndex));
                while (matcher.find()) {
                    String referencedBit = matcher.group(1);
                    String bit = canonicalBit(referencedBit);
                    List<String> locations = reads.get(bit);
                    if (locations == null) {
                        locations = new ArrayList<String>();
                        reads.put(bit, locations);
                    }
                    locations.add(sourceRoot.relativize(source) + ":" + (lineIndex + 1) + " -> " + referencedBit);
                }
            }
        }
        return reads;
    }

    private static void collectJavaFiles(Path directory, List<Path> javaFiles) throws IOException {
        DirectoryStream<Path> children = Files.newDirectoryStream(directory);
        try {
            for (Path child : children) {
                if (Files.isDirectory(child)) {
                    collectJavaFiles(child, javaFiles);
                } else if (child.getFileName()
                    .toString()
                    .endsWith(".java")) {
                        javaFiles.add(child);
                    }
            }
        } finally {
            children.close();
        }
    }

    private static boolean isDefinitionOrRegistration(Path source) {
        String normalized = source.toString()
            .replace('\\', '/');
        // DevSignalBackend writes synthetic button bits for the dev backend; it does not read them.
        return normalized.endsWith("/triton/TritonIds.java") || normalized.endsWith("/triton/TritonProtocol.java")
            || normalized.endsWith("/client/menu/PhysicalButton.java")
            || normalized.endsWith("/client/DevSignalBackend.java");
    }

    private static String canonicalBit(String bit) {
        if ("BTN_RIGHT_SMALL".equals(bit)) {
            return "BTN_VIEW";
        }
        if ("BTN_LEFT_SMALL".equals(bit)) {
            return "BTN_MENU";
        }
        return bit;
    }

    private static String join(List<String> errors) {
        StringBuilder message = new StringBuilder();
        for (int i = 0; i < errors.size(); i++) {
            if (i > 0) {
                message.append('\n');
            }
            message.append(errors.get(i));
        }
        return message.toString();
    }

    private static final class Registration {

        final Map<String, String> enumByBit;
        final Set<String> mappedBits;

        Registration(Map<String, String> enumByBit, Set<String> mappedBits) {
            this.enumByBit = enumByBit;
            this.mappedBits = mappedBits;
        }
    }
}
