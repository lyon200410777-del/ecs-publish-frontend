package dev.showcase.service;

import dev.showcase.vo.AdminViews.Upload;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

@Service
public class UploadService {
    private final Path directory;
    private final AuditService audit;

    public UploadService(@Value("${app.upload-dir}") Path directory, AuditService audit) {
        this.directory = directory;
        this.audit = audit;
    }

    @Transactional(rollbackFor = IOException.class)
    public Upload store(MultipartFile file) throws IOException {
        if (file.getSize() > 5L * 1024 * 1024) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "File exceeds 5 MiB");
        }
        byte[] data = file.getBytes();
        String extension = StringUtils.getFilenameExtension(file.getOriginalFilename());
        if (extension == null) throw ApiException.badRequest("Missing image extension");
        extension = extension.toLowerCase(Locale.ROOT);
        if (extension.equals("jpeg")) extension = "jpg";
        // 文件名和 MIME 都由客户端提供，必须同时核对图片魔数再决定落盘后缀。
        String mime = extension.equals("jpg") ? "image/jpeg" : "image/" + extension;
        if (!mime.equalsIgnoreCase(file.getContentType()) || !matches(data, extension)) {
            throw ApiException.badRequest("Invalid image type");
        }
        String name = UUID.randomUUID() + "." + extension;
        audit.record("upload.create", "upload", name, "上传图片");
        Files.createDirectories(directory);
        Files.write(directory.resolve(name), data, StandardOpenOption.CREATE_NEW);
        return new Upload("/uploads/" + name);
    }

    private boolean matches(byte[] data, String extension) {
        return switch (extension) {
            case "png" -> signature(data, 0, "89504e470d0a1a0a");
            case "jpg" -> signature(data, 0, "ffd8ff");
            case "gif" -> signature(data, 0, "474946383761") || signature(data, 0, "474946383961");
            case "webp" -> signature(data, 0, "52494646") && signature(data, 8, "57454250");
            default -> false;
        };
    }

    private boolean signature(byte[] data, int offset, String hex) {
        byte[] expected = HexFormat.of().parseHex(hex);
        int end = offset + expected.length;
        return data.length >= end && Arrays.equals(data, offset, end, expected, 0, expected.length);
    }
}
