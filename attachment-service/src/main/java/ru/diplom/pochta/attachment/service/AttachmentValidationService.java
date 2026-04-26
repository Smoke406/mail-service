package ru.diplom.pochta.attachment.service;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class AttachmentValidationService {

    private final Set<String> blockedExtensions;
    private final int maxFilenameLength;

    public AttachmentValidationService(
            @Value("${app.attachments.blocked-extensions:exe,bat,cmd,com,msi,js,vbs,ps1,sh,scr,pif,jar}")
            String blockedExtensionsRaw,
            @Value("${app.attachments.max-filename-length:180}") int maxFilenameLength
    ) {
        this.blockedExtensions = Arrays.stream(blockedExtensionsRaw.split(","))
                .map(item -> item.trim().toLowerCase(Locale.ROOT))
                .filter(item -> !item.isBlank())
                .collect(Collectors.toSet());
        this.maxFilenameLength = Math.max(32, maxFilenameLength);
    }

    public void validate(String owner, MultipartFile file) {
        if (owner == null || owner.isBlank()) {
            throw new IllegalArgumentException("Attachment owner is required");
        }
        if (!owner.matches("^[a-zA-Z0-9._%+\\-@]+$")) {
            throw new IllegalArgumentException("Attachment owner contains unsupported characters");
        }
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Attachment file is empty");
        }
        String originalFilename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().trim();
        if (originalFilename.isBlank()) {
            throw new IllegalArgumentException("Attachment filename is required");
        }
        if (originalFilename.length() > maxFilenameLength) {
            throw new IllegalArgumentException("Attachment filename is too long");
        }
        if (originalFilename.contains("..") || originalFilename.contains("/") || originalFilename.contains("\\")) {
            throw new IllegalArgumentException("Attachment filename is unsafe");
        }
        int dot = originalFilename.lastIndexOf('.');
        if (dot > -1 && dot < originalFilename.length() - 1) {
            String ext = originalFilename.substring(dot + 1).toLowerCase(Locale.ROOT);
            if (blockedExtensions.contains(ext)) {
                throw new IllegalArgumentException("Attachment type ." + ext + " is blocked");
            }
        }
    }
}
