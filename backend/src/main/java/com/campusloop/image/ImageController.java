package com.campusloop.image;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.campusloop.auth.Login;
import com.campusloop.auth.LoginUser;
import com.campusloop.common.BusinessException;
import com.campusloop.common.ErrorCode;

/** 사진을 저장하고 주소를 돌려준다. 이 주소를 물품 등록 요청의 imageUrl에 넣는다. */
@RestController
public class ImageController {

    private static final Map<String, String> EXTENSIONS = Map.of(
            "image/jpeg", ".jpg",
            "image/png", ".png",
            "image/webp", ".webp");

    private final Path uploadDir;

    public ImageController(@Value("${app.upload-dir}") String uploadDir) {
        this.uploadDir = Path.of(uploadDir).toAbsolutePath().normalize();
    }

    public record ImageResponse(String imageUrl) {
    }

    @PostMapping(path = "/api/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ImageResponse upload(@Login LoginUser login, @RequestParam("file") MultipartFile file) throws IOException {
        String contentType = file.getContentType() == null ? "" : file.getContentType();
        String extension = EXTENSIONS.get(contentType);
        if (file.isEmpty() || extension == null) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "JPG, PNG, WEBP 사진만 올릴 수 있습니다.");
        }
        // 원본 파일명은 쓰지 않는다. 한글·중복·경로 조작 문제를 한 번에 막는다.
        String fileName = UUID.randomUUID() + extension;
        file.transferTo(uploadDir.resolve(fileName));
        return new ImageResponse("/uploads/" + fileName);
    }
}
