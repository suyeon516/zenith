package com.campusloop.image;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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

    private final StoredImageRepository imageRepository;
    private final PhotoShrinker photoShrinker;

    public ImageController(StoredImageRepository imageRepository, PhotoShrinker photoShrinker) {
        this.imageRepository = imageRepository;
        this.photoShrinker = photoShrinker;
    }

    public record ImageResponse(String imageUrl) {
    }

    @PostMapping(path = "/api/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ImageResponse upload(@Login LoginUser login, @RequestParam("file") MultipartFile file) throws IOException {
        String contentType = file.getContentType() == null ? "" : file.getContentType();
        if (file.isEmpty() || !EXTENSIONS.containsKey(contentType)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "JPG, PNG, WEBP 사진만 올릴 수 있습니다.");
        }

        byte[] data = file.getBytes();
        try {
            data = photoShrinker.shrink(data);
            contentType = "image/jpeg";
        } catch (IOException | RuntimeException e) {
            // WEBP처럼 자바가 읽지 못하는 사진은 줄이지 않고 그대로 저장한다.
        }

        // 원본 파일명은 쓰지 않는다. 한글·중복 문제를 막고, 주소로 원래 파일명이 드러나지 않는다.
        String name = UUID.randomUUID() + EXTENSIONS.get(contentType);
        imageRepository.save(new StoredImage(name, contentType, data));
        return new ImageResponse("/uploads/" + name);
    }

    /** 사진 보기. 같은 주소의 사진은 바뀌지 않으므로 브라우저가 저장해 두고 다시 쓰게 한다. */
    @GetMapping("/uploads/{name}")
    public ResponseEntity<byte[]> view(@PathVariable("name") String name) {
        StoredImage image = imageRepository.findById(name)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "사진을 찾을 수 없습니다."));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.getContentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .header("X-Content-Type-Options", "nosniff")
                .body(image.getData());
    }
}
