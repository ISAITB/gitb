/*
 * Copyright (C) 2026 European Union
 *
 * Licensed under the EUPL, Version 1.2 or - as soon they will be approved by the European Commission - subsequent
 * versions of the EUPL (the "Licence"); You may not use this work except in compliance with the Licence.
 *
 * You may obtain a copy of the Licence at:
 *
 * https://interoperable-europe.ec.europa.eu/collection/eupl/eupl-text-eupl-12
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the Licence is distributed on an
 * "AS IS" basis, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the Licence for
 * the specific language governing permissions and limitations under the Licence.
 */

package utils;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.exception.ZipException;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.AesKeyStrength;
import net.lingala.zip4j.model.enums.EncryptionMethod;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Class used to create a ZIP archive from a file.
 */
public class ZipArchiver {

    private final List<File> fileList = new ArrayList<>();
    private final Path inputFile;
    private final Path outputFile;
    private final char[] password;

    /**
     * Constructor.
     *
     * @param inputFile The input file (file or directory). In case of a directory the root folder is not added by default.
     * @param outputFile The output ZIP archive.
     */
    public ZipArchiver(Path inputFile, Path outputFile) {
        this(inputFile, outputFile, null);
    }

    public ZipArchiver(Path inputFile, Path outputFile, char[] password) {
        this.inputFile = inputFile;
        this.outputFile = outputFile;
        this.password = password;
    }

    /**
     * Traverse a directory and get all files, and add the file into fileList
     *
     * @param node file or directory
     */
    private void generateFileList(File node){
        // Add file only
        if (node.isFile()){
            fileList.add(node);
        } else if (node.isDirectory()){
            String[] subNote = node.list();
            if (subNote != null) {
                for (String filename : subNote) {
                    generateFileList(new File(node, filename));
                }
            }
        }
    }

    /**
     * Build the ZIP archive.
     */
    public void zip() {
        generateFileList(inputFile.toFile());
        try {
            Files.createDirectories(outputFile.getParent());
        } catch (IOException e) {
            throw new IllegalStateException("Unable to create ZIP output file", e);
        }
        ZipFile zipFile = new ZipFile(outputFile.toFile());
        ZipParameters zipParameters = new ZipParameters();
        if (password != null) {
            zipFile.setPassword(password);
            zipParameters.setEncryptFiles(true);
            zipParameters.setEncryptionMethod(EncryptionMethod.AES);
            zipParameters.setAesKeyStrength(AesKeyStrength.KEY_STRENGTH_256);
        }
        try {
            if (Files.isDirectory(inputFile)) {
                zipParameters.setIncludeRootFolder(false);
                zipFile.addFolder(inputFile.toFile(), zipParameters);
            } else {
                zipFile.addFile(inputFile.toFile(), zipParameters);
            }
        } catch (ZipException e) {
            throw new IllegalStateException("Error while creating ZIP archive", e);
        }
    }

    /**
     * Extract the archive into the output folder.
     * <p>
     * The archive is untrusted content: before anything is extracted, every entry is checked to be a relative path that
     * stays within the output folder (no absolute paths, drive letters or ".." segments) and not to be a symbolic link.
     * If any entry fails these checks nothing is extracted.
     *
     * @return The extracted entries (files and folders), mapped from their name in the archive to their extracted path.
     */
    public Map<String, Path> unzip() {
        Map<String, Path> extractedFiles = new HashMap<>();
        Path outputRoot = outputFile.toAbsolutePath().normalize();
        try (ZipFile zipFile = new ZipFile(inputFile.toFile(), password)) {
            List<FileHeader> headers = zipFile.getFileHeaders();
            if (headers != null) {
                // Validate all entries first.
                for (FileHeader header: headers) {
                    extractedFiles.put(header.getFileName(), resolveEntry(outputRoot, header));
                }
                for (FileHeader header: headers) {
                    zipFile.extractFile(header, outputRoot.toString());
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Unable to extract ZIP archive", e);
        }
        return extractedFiles;
    }

    private static Path resolveEntry(Path outputRoot, FileHeader header) {
        String name = header.getFileName();
        if (name == null || name.isBlank()) {
            throw new IllegalStateException("Illegal ZIP entry with no name");
        }
        String normalisedName = name.replace('\\', '/');
        if (normalisedName.startsWith("/") || normalisedName.contains(":")) {
            throw new IllegalStateException("Illegal ZIP entry [" + name + "]: absolute paths are not allowed");
        }
        for (String segment: normalisedName.split("/")) {
            if ("..".equals(segment)) {
                throw new IllegalStateException("Illegal ZIP entry [" + name + "]: parent folder references are not allowed");
            }
        }
        if (isSymbolicLink(header)) {
            throw new IllegalStateException("Illegal ZIP entry [" + name + "]: symbolic links are not allowed");
        }
        Path target = outputRoot.resolve(normalisedName).normalize();
        if (!target.startsWith(outputRoot) || target.equals(outputRoot)) {
            throw new IllegalStateException("Illegal ZIP entry [" + name + "]: the entry is outside the target folder");
        }
        return target;
    }

    private static boolean isSymbolicLink(FileHeader header) {
        // The Unix file mode is recorded in the two high-order bytes of the external attributes (little-endian).
        byte[] attributes = header.getExternalFileAttributes();
        if (attributes == null || attributes.length < 4) {
            return false;
        }
        int mode = ((attributes[3] & 0xFF) << 8) | (attributes[2] & 0xFF);
        return (mode & 0xF000) == 0xA000;
    }

}
