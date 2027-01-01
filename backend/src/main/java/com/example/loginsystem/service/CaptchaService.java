package com.example.loginsystem.service;

import com.example.loginsystem.api.AppException;
import com.example.loginsystem.api.ErrorCode;
import com.example.loginsystem.config.AppProperties;
import com.example.loginsystem.state.SecurityStateStore;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;

@Service
public class CaptchaService {
    private static final String ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789";
    private static final int WIDTH = 120;
    private static final int HEIGHT = 40;

    private final SecurityStateStore stateStore;
    private final AppProperties properties;
    private final SecureRandom random = new SecureRandom();

    public CaptchaService(SecurityStateStore stateStore, AppProperties properties) {
        this.stateStore = stateStore;
        this.properties = properties;
    }

    public CaptchaResult create() {
        StringBuilder code = new StringBuilder(4);
        for (int i = 0; i < 4; i++) {
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        String captchaId = UUID.randomUUID().toString();
        stateStore.put(key(captchaId), code.toString(), Duration.ofSeconds(properties.captchaTtl()));
        return new CaptchaResult(captchaId, imageData(code.toString()), properties.captchaTtl());
    }

    public void verify(String captchaId, String submittedCode) {
        String expected = stateStore.consume(key(captchaId));
        if (expected == null) {
            throw new AppException(ErrorCode.CAPTCHA_EXPIRED);
        }
        if (!expected.equalsIgnoreCase(submittedCode)) {
            throw new AppException(ErrorCode.CAPTCHA_INVALID);
        }
    }

    private String imageData(String code) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setColor(new Color(247, 249, 252));
            graphics.fillRect(0, 0, WIDTH, HEIGHT);
            for (int i = 0; i < 7; i++) {
                graphics.setColor(new Color(120 + random.nextInt(100), 120 + random.nextInt(100), 120 + random.nextInt(100)));
                graphics.drawLine(random.nextInt(WIDTH), random.nextInt(HEIGHT), random.nextInt(WIDTH), random.nextInt(HEIGHT));
            }
            graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 28));
            for (int i = 0; i < code.length(); i++) {
                AffineTransform original = graphics.getTransform();
                graphics.rotate((random.nextInt(21) - 10) * Math.PI / 180.0, 22 + i * 25, 22);
                graphics.setColor(new Color(25 + random.nextInt(90), 25 + random.nextInt(90), 25 + random.nextInt(90)));
                graphics.drawString(String.valueOf(code.charAt(i)).toUpperCase(Locale.ROOT), 13 + i * 25, 29);
                graphics.setTransform(original);
            }
            for (int i = 0; i < 45; i++) {
                graphics.setColor(new Color(130 + random.nextInt(100), 130 + random.nextInt(100), 130 + random.nextInt(100)));
                graphics.fillOval(random.nextInt(WIDTH), random.nextInt(HEIGHT), 1, 1);
            }
        } finally {
            graphics.dispose();
        }
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", output);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(output.toByteArray());
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to create captcha image", exception);
        }
    }

    private static String key(String captchaId) {
        return "captcha:" + captchaId;
    }

    public record CaptchaResult(String captchaId, String image, long expiresIn) {}
}
