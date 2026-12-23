package com.campusloop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import java.util.UUID;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import com.campusloop.user.Role;
import com.campusloop.user.User;
import com.campusloop.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

/** 사진 업로드 테스트. 사진은 DB에 저장되고, 큰 사진은 줄어든다. */
@SpringBootTest(properties = {
        "app.seed=false",
        "spring.datasource.url=jdbc:h2:mem:image-test;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class ImageTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    ObjectMapper objectMapper;
    @Autowired
    UserRepository userRepository;

    String token;

    @BeforeEach
    void setUp() throws Exception {
        User user = userRepository.save(new User(UUID.randomUUID() + "@campusloop.test", "학생", Role.STUDENT));
        String response = mockMvc.perform(post("/api/auth/demo-login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":" + user.getId() + "}")).andReturn().getResponse().getContentAsString();
        token = objectMapper.readTree(response).get("token").asText();
    }

    /** 원본은 왼쪽 위만 빨갛다. 회전 정보(1~8)대로 돌렸을 때 빨간 부분이 있어야 할 위치를 확인한다. */
    @ParameterizedTest(name = "회전 정보 {0}")
    @CsvSource({
            "1, 1280, 960, left, top", "2, 1280, 960, right, top",
            "3, 1280, 960, right, bottom", "4, 1280, 960, left, bottom",
            "5, 960, 1280, left, top", "6, 960, 1280, right, top",
            "7, 960, 1280, right, bottom", "8, 960, 1280, left, bottom"})
    @DisplayName("폰 사진은 1280px로 줄이고, 세워 찍은 사진은 바로 세운다")
    void shrinkAndRotate(int orientation, int width, int height, String side, String edge) throws Exception {
        byte[] photo = withOrientation(jpeg(4000, 3000), orientation);
        MockHttpServletResponse saved = view(upload("내 사진.jpg", "image/jpeg", photo));

        assertThat(saved.getContentType()).isEqualTo("image/jpeg");
        byte[] data = saved.getContentAsByteArray();
        assertThat(data.length).isLessThan(photo.length);
        assertThat(new String(data, StandardCharsets.ISO_8859_1)).doesNotContain("Exif");

        BufferedImage result = ImageIO.read(new ByteArrayInputStream(data));
        assertThat(result.getWidth()).isEqualTo(width);
        assertThat(result.getHeight()).isEqualTo(height);
        for (String x : new String[] {"left", "right"}) {
            for (String y : new String[] {"top", "bottom"}) {
                Color color = new Color(result.getRGB(x.equals("left") ? 50 : width - 50, y.equals("top") ? 50 : height - 50));
                boolean red = color.getRed() > 200 && color.getBlue() < 60;
                assertThat(red).as("%s %s: %s", x, y, color).isEqualTo(x.equals(side) && y.equals(edge));
            }
        }
    }

    @Test
    @DisplayName("작은 사진은 키우지 않고, PNG의 투명한 부분은 흰색이 된다")
    void smallPng() throws Exception {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(300, 200, BufferedImage.TYPE_INT_ARGB), "png", png);

        String url = upload("a.png", "image/png", png.toByteArray());
        assertThat(url).startsWith("/uploads/").endsWith(".jpg");
        BufferedImage result = ImageIO.read(new ByteArrayInputStream(view(url).getContentAsByteArray()));
        assertThat(result.getWidth()).isEqualTo(300);
        assertThat(result.getHeight()).isEqualTo(200);
        assertThat(new Color(result.getRGB(150, 100))).isEqualTo(Color.WHITE);
    }

    @Test
    @DisplayName("자바가 읽지 못하는 WEBP는 큰 파일이어도 원본 그대로 저장한다")
    void webp() throws Exception {
        byte[] webp = new byte[9 * 1024 * 1024];
        new Random(1).nextBytes(webp);

        MockHttpServletResponse saved = view(upload("a.webp", "image/webp", webp));
        assertThat(saved.getContentType()).isEqualTo("image/webp");
        assertThat(saved.getContentAsByteArray()).isEqualTo(webp);
        assertThat(saved.getHeader("Cache-Control")).contains("max-age=31536000", "public", "immutable");
    }

    @Test
    @DisplayName("지원하지 않는 파일은 400, 없는 사진은 404, 로그인하지 않으면 401")
    void errors() throws Exception {
        MockMultipartFile heic = new MockMultipartFile("file", "a.heic", "image/heic", new byte[] {1});
        assertThat(mockMvc.perform(multipart("/api/images").file(heic).header("Authorization", "Bearer " + token))
                .andReturn().getResponse().getStatus()).isEqualTo(400);
        assertThat(mockMvc.perform(multipart("/api/images").file(heic)).andReturn().getResponse().getStatus()).isEqualTo(401);
        assertThat(mockMvc.perform(get("/uploads/none.jpg")).andReturn().getResponse().getStatus()).isEqualTo(404);
    }

    private String upload(String fileName, String contentType, byte[] data) throws Exception {
        MockHttpServletResponse response = mockMvc.perform(multipart("/api/images")
                .file(new MockMultipartFile("file", fileName, contentType, data))
                .header("Authorization", "Bearer " + token)).andReturn().getResponse();
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(201);
        return objectMapper.readTree(response.getContentAsString()).get("imageUrl").asText();
    }

    private MockHttpServletResponse view(String url) throws Exception {
        MockHttpServletResponse response = mockMvc.perform(get(url)).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(200);
        return response;
    }

    private static byte[] jpeg(int width, int height) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(Color.BLUE);
        g.fillRect(0, 0, width, height);
        g.setColor(Color.RED);
        g.fillRect(0, 0, width / 2, height / 2);
        g.dispose();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", bytes);
        return bytes.toByteArray();
    }

    /** JPG 맨 앞(2바이트 뒤)에 폰이 적는 것과 같은 회전 정보를 끼워 넣는다. */
    private static byte[] withOrientation(byte[] jpeg, int orientation) {
        ByteBuffer exif = ByteBuffer.allocate(36);
        exif.putShort((short) 0xFFE1).putShort((short) 34);                     // APP1, 길이
        exif.put("Exif\0\0".getBytes(StandardCharsets.US_ASCII));
        exif.put("MM".getBytes(StandardCharsets.US_ASCII)).putShort((short) 42).putInt(8);
        exif.putShort((short) 1);                                               // 항목 1개
        exif.putShort((short) 0x0112).putShort((short) 3).putInt(1);            // 회전 정보, 정수, 1개
        exif.putShort((short) orientation).putShort((short) 0).putInt(0);
        return ByteBuffer.allocate(jpeg.length + 36)
                .put(jpeg, 0, 2).put(exif.array()).put(jpeg, 2, jpeg.length - 2).array();
    }
}
