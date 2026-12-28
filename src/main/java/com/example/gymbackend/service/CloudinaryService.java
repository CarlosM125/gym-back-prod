package com.example.gymbackend.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

@Slf4j
@Service
public class CloudinaryService {

    private final Cloudinary cloudinary;

    public CloudinaryService(@Value("${cloudinary.url:}") String cloudinaryUrl) {
        if (cloudinaryUrl != null && !cloudinaryUrl.isBlank()) {
            this.cloudinary = new Cloudinary(cloudinaryUrl.trim());
        } else {
            log.warn("CLOUDINARY_URL no está configurado. La subida y eliminación remota de imágenes estará deshabilitada hasta configurar la variable de entorno.");
            this.cloudinary = null;
        }
    }

    public boolean isConfigured() {
        return this.cloudinary != null;
    }

    public String uploadImage(MultipartFile file) throws IOException {
        if (this.cloudinary == null) {
            throw new IllegalStateException("Servicio de almacenamiento de imágenes no configurado (falta CLOUDINARY_URL).");
        }
        @SuppressWarnings("rawtypes")
        Map uploadResult = cloudinary.uploader().upload(file.getBytes(), ObjectUtils.asMap(
                "transformation", "w_800,c_limit,q_auto"
        ));
        return uploadResult.get("secure_url").toString();
    }

    public void deleteImage(String imageUrl) {
        if (this.cloudinary == null || imageUrl == null || imageUrl.isBlank()) {
            return;
        }
        try {
            String publicId = extractPublicId(imageUrl);
            if (publicId == null || publicId.isBlank()) {
                log.warn("No se pudo extraer el publicId de la URL de Cloudinary.");
                return;
            }
            cloudinary.uploader().destroy(publicId, ObjectUtils.emptyMap());
        } catch (Exception e) {
            log.error("Failed to delete Cloudinary image: {}", e.getMessage());
        }
    }

    static String extractPublicId(String imageUrl) {
        if (imageUrl == null || imageUrl.isBlank()) {
            return null;
        }
        String cleanUrl = imageUrl.split("\\?")[0];
        int uploadIdx = cleanUrl.indexOf("/upload/");
        if (uploadIdx >= 0) {
            String afterUpload = cleanUrl.substring(uploadIdx + "/upload/".length());
            // Strip optional version segment like v1234567890/
            if (afterUpload.matches("^v\\d+/.*")) {
                afterUpload = afterUpload.substring(afterUpload.indexOf('/') + 1);
            }
            int dotIdx = afterUpload.lastIndexOf('.');
            return dotIdx > 0 ? afterUpload.substring(0, dotIdx) : afterUpload;
        }
        String[] parts = cleanUrl.split("/");
        String lastPart = parts[parts.length - 1];
        int dotIdx = lastPart.lastIndexOf('.');
        return dotIdx > 0 ? lastPart.substring(0, dotIdx) : lastPart;
    }
}
