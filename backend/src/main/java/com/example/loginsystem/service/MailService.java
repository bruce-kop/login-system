package com.example.loginsystem.service;

import com.example.loginsystem.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class MailService {
    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    private final AppProperties properties;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;

    public MailService(AppProperties properties, ObjectProvider<JavaMailSender> mailSenderProvider) {
        this.properties = properties;
        this.mailSenderProvider = mailSenderProvider;
    }

    public void sendPasswordResetCode(String recipient, String code) {
        if (properties.mail().devMode()) {
            log.warn("Development password reset code for {}: {}", recipient, code);
            return;
        }
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null) {
            throw new IllegalStateException("Mail sender is not configured");
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(properties.mail().from());
        message.setTo(recipient);
        message.setSubject("登录系统密码重置验证码");
        message.setText("您的密码重置验证码是：" + code + "。验证码有效期为"
                + properties.reset().codeTtl() / 60 + "分钟，请勿泄露给他人。");
        sender.send(message);
    }
}
