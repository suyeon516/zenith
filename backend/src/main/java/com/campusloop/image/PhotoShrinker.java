package com.campusloop.image;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;

import org.springframework.stereotype.Component;

import com.drew.imaging.ImageMetadataReader;
import com.drew.imaging.ImageProcessingException;
import com.drew.metadata.MetadataException;
import com.drew.metadata.exif.ExifIFD0Directory;

/**
 * 폰으로 찍은 큰 사진을 화면에 필요한 크기의 JPG로 줄인다. DB 용량을 아끼고 목록도 빨리 뜬다.
 * 새로 저장하면서 촬영 위치(GPS) 같은 사진 속 부가 정보도 함께 지워진다.
 */
@Component
public class PhotoShrinker {

    private static final int MAX_EDGE = 1280;
    private static final float QUALITY = 0.85f;

    /**
     * @return 줄인 JPG
     * @throws IOException 자바가 읽지 못하는 사진일 때
     */
    // 큰 사진은 펼치면 수십 MB를 차지하므로, 서버 메모리가 모자라지 않게 한 번에 한 장씩 처리한다.
    public synchronized byte[] shrink(byte[] original) throws IOException {
        BufferedImage photo = read(original);
        int orientation = readOrientation(original);
        boolean sideways = orientation >= 5;    // 폰을 세워 찍은 사진은 가로세로를 바꿔야 한다

        double scale = Math.min(1.0, (double) MAX_EDGE / Math.max(photo.getWidth(), photo.getHeight()));
        int width = Math.max(1, (int) Math.round(photo.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(photo.getHeight() * scale));

        BufferedImage result = new BufferedImage(sideways ? height : width, sideways ? width : height,
                BufferedImage.TYPE_INT_RGB);
        Graphics2D g = result.createGraphics();
        g.setColor(Color.WHITE);    // PNG의 투명한 부분은 흰색으로 채운다
        g.fillRect(0, 0, result.getWidth(), result.getHeight());
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.transform(rotation(orientation, width, height));
        g.drawImage(photo, 0, 0, width, height, null);
        g.dispose();
        return writeJpeg(result);
    }

    private BufferedImage read(byte[] original) throws IOException {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(original))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IOException("읽을 수 없는 사진 형식");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                // 필요한 크기의 두 배를 넘는 사진은 점을 건너뛰며 읽어 메모리를 아낀다.
                int step = Math.max(1, Math.max(reader.getWidth(0), reader.getHeight(0)) / (MAX_EDGE * 2));
                ImageReadParam param = reader.getDefaultReadParam();
                param.setSourceSubsampling(step, step, 0, 0);
                return reader.read(0, param);
            } finally {
                reader.dispose();
            }
        }
    }

    /** 폰은 사진을 돌려서 저장하지 않고 "이만큼 돌려서 보여 달라"는 값(1~8)만 적어 둔다. 없으면 1. */
    private int readOrientation(byte[] original) {
        try {
            ExifIFD0Directory exif = ImageMetadataReader.readMetadata(new ByteArrayInputStream(original))
                    .getFirstDirectoryOfType(ExifIFD0Directory.class);
            if (exif == null || !exif.containsTag(ExifIFD0Directory.TAG_ORIENTATION)) {
                return 1;
            }
            int orientation = exif.getInt(ExifIFD0Directory.TAG_ORIENTATION);
            return orientation >= 1 && orientation <= 8 ? orientation : 1;
        } catch (ImageProcessingException | MetadataException | IOException e) {
            return 1;
        }
    }

    /** width, height는 돌리기 전 크기 */
    private AffineTransform rotation(int orientation, int width, int height) {
        return switch (orientation) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, width, 0);           // 좌우 뒤집기
            case 3 -> new AffineTransform(-1, 0, 0, -1, width, height);     // 180도
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, height);          // 상하 뒤집기
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);                // 대각선 뒤집기
            case 6 -> new AffineTransform(0, 1, -1, 0, height, 0);          // 시계 방향 90도
            case 7 -> new AffineTransform(0, -1, -1, 0, height, width);     // 반대 대각선 뒤집기
            case 8 -> new AffineTransform(0, -1, 1, 0, 0, width);           // 반시계 방향 90도
            default -> new AffineTransform();
        };
    }

    private byte[] writeJpeg(BufferedImage image) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
        try (ImageOutputStream output = ImageIO.createImageOutputStream(bytes)) {
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(QUALITY);
            writer.setOutput(output);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }
}
