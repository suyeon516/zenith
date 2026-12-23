package com.campusloop.image;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 업로드한 사진. 배포 서버의 폴더는 재시작하면 지워지므로 파일이 아니라 DB에 저장한다. */
@Entity
@Table(name = "images")
public class StoredImage {

    /** 사진 주소의 마지막 부분. 예: 3f2a….jpg */
    @Id
    @Column(length = 50)
    private String name;

    @Column(nullable = false, length = 20)
    private String contentType;

    @Column(nullable = false, length = 10 * 1024 * 1024)
    private byte[] data;

    protected StoredImage() {
    }

    public StoredImage(String name, String contentType, byte[] data) {
        this.name = name;
        this.contentType = contentType;
        this.data = data;
    }

    public String getName() {
        return name;
    }

    public String getContentType() {
        return contentType;
    }

    public byte[] getData() {
        return data;
    }
}
